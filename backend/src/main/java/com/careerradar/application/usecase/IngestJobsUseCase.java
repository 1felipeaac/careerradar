package com.careerradar.application.usecase;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.SourceIngestionResult;
import com.careerradar.application.service.JobPostingIngestionService;
import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.event.JobIngestedEvent;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.port.out.JobDeduplicationPort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Idempotent multi-market job ingestion use case.
 * Fetches jobs from configured sources, deduplicates via Redis + PostgreSQL UNIQUE(fingerprint),
 * stores raw JSON snapshots in S3/MinIO, persists new JobPostings, and publishes JobIngestedEvent.
 */
@Service
public class IngestJobsUseCase {

    private static final String MDC_CORRELATION_ID_KEY = "correlationId";
    private static final Logger log = LoggerFactory.getLogger(IngestJobsUseCase.class);

    private final List<JobSourceClient> jobSourceClients;
    private final JobDeduplicationPort deduplicationPort;
    private final JobPostingIngestionService ingestionService;
    private final JobEventPublisher jobEventPublisher;
    private final JobMetricsPort jobMetricsPort;
    private final Clock clock;

    public IngestJobsUseCase(
            List<JobSourceClient> jobSourceClients,
            JobDeduplicationPort deduplicationPort,
            JobPostingIngestionService ingestionService,
            JobEventPublisher jobEventPublisher,
            JobMetricsPort jobMetricsPort,
            Clock clock
    ) {
        this.jobSourceClients = jobSourceClients;
        this.deduplicationPort = deduplicationPort;
        this.ingestionService = ingestionService;
        this.jobEventPublisher = jobEventPublisher;
        this.jobMetricsPort = jobMetricsPort != null ? jobMetricsPort : JobMetricsPort.NO_OP;
        this.clock = clock;
    }

    public IngestionSummary execute() {
        return execute(null);
    }

    public IngestionSummary execute(String sourceFilter) {
        String previousCorrelationId = MDC.get(MDC_CORRELATION_ID_KEY);
        String correlationId = (previousCorrelationId != null && !previousCorrelationId.isBlank())
                ? previousCorrelationId
                : UUID.randomUUID().toString();
        boolean boundLocally = previousCorrelationId == null || previousCorrelationId.isBlank();
        if (boundLocally) {
            MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
        }

        try {
            Instant startedAt = clock.instant();

            List<JobSourceClient> selectedClients = selectClients(sourceFilter);
            List<SourceIngestionResult> sourceResults = new ArrayList<>();

            int totalFetched = 0;
            int totalIngested = 0;
            int totalDuplicates = 0;
            int totalFailed = 0;

            for (JobSourceClient client : selectedClients) {
                SourceIngestionResult result = ingestFromClient(client, correlationId);
                sourceResults.add(result);
                totalFetched += result.fetched();
                totalIngested += result.ingested();
                totalDuplicates += result.duplicatesSkipped();
                totalFailed += result.failed();
            }

            Instant finishedAt = clock.instant();
            log.info("Job ingestion finished [correlationId={}]: fetched={}, ingested={}, duplicates={}, failed={}",
                    correlationId, totalFetched, totalIngested, totalDuplicates, totalFailed);

            return new IngestionSummary(
                    correlationId,
                    startedAt,
                    finishedAt,
                    totalFetched,
                    totalIngested,
                    totalDuplicates,
                    totalFailed,
                    sourceResults
            );
        } finally {
            if (boundLocally) {
                MDC.remove(MDC_CORRELATION_ID_KEY);
            }
        }
    }

    private List<JobSourceClient> selectClients(String sourceFilter) {
        if (sourceFilter == null || sourceFilter.isBlank()) {
            return jobSourceClients;
        }
        String target = sourceFilter.trim();
        List<JobSourceClient> matching = jobSourceClients.stream()
                .filter(client -> client.sourceName().equalsIgnoreCase(target))
                .toList();
        if (matching.isEmpty()) {
            throw new EntityNotFoundException("JobSourceClient", target);
        }
        return matching;
    }

    private SourceIngestionResult ingestFromClient(JobSourceClient client, String correlationId) {
        String source = client.sourceName();
        int fetched = 0;
        int ingested = 0;
        int duplicates = 0;
        int failed = 0;

        List<RawJobListing> listings;
        try {
            listings = client.fetchJobs();
            if (listings == null) {
                listings = List.of();
            }
        } catch (RuntimeException ex) {
            log.error("Failed to fetch jobs from source '{}' [correlationId={}]: {}", source, correlationId, ex.getMessage(), ex);
            return new SourceIngestionResult(source, client.supportedMarket(), 0, 0, 0, 1, ex.getMessage());
        }

        fetched = listings.size();
        for (RawJobListing listing : listings) {
            try {
                boolean wasIngested = processListing(listing, correlationId);
                if (wasIngested) {
                    ingested++;
                } else {
                    duplicates++;
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("Failed to ingest job '{}' from source '{}' [correlationId={}]: {}",
                        listing != null ? listing.title() : "null", source, correlationId, ex.getMessage());
            }
        }

        return new SourceIngestionResult(source, client.supportedMarket(), fetched, ingested, duplicates, failed, null);
    }

    private boolean processListing(RawJobListing listing, String correlationId) {
        String externalKey = (listing.externalId() != null && !listing.externalId().isBlank())
                ? listing.externalId()
                : listing.sourceUrl();

        JobFingerprint fingerprint = JobFingerprint.generate(
                listing.source(),
                listing.company(),
                listing.title(),
                externalKey
        );

        if (deduplicationPort.isAlreadySeen(fingerprint)) {
            return false;
        }

        Instant now = clock.instant();
        Optional<JobPosting> savedOptional;
        try {
            savedOptional = ingestionService.persistIfNew(listing, fingerprint, now);
        } catch (DuplicateJobPostingException ex) {
            deduplicationPort.markAsSeen(fingerprint);
            return false;
        }

        if (savedOptional.isEmpty()) {
            deduplicationPort.markAsSeen(fingerprint);
            return false;
        }

        JobPosting saved = savedOptional.get();
        deduplicationPort.markAsSeen(fingerprint);

        JobIngestedEvent event = new JobIngestedEvent(
                saved.getId(),
                saved.getFingerprint(),
                saved.getMarket(),
                saved.getSource(),
                now,
                correlationId
        );
        jobEventPublisher.publishJobIngested(event);
        jobMetricsPort.recordJobIngested(saved.getSource(), saved.getMarket());
        return true;
    }
}
