package com.careerradar.application.usecase;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.SourceIngestionResult;
import com.careerradar.application.service.JobPostingIngestionService;
import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.event.JobIngestedEvent;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityVerifierPort;
import com.careerradar.domain.port.out.JobDeduplicationPort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.domain.service.JobListingValidityPolicy;
import com.careerradar.domain.service.JobValidityResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Idempotent multi-market job ingestion use case.
 * Fetches jobs from configured sources, deduplicates via Redis + PostgreSQL UNIQUE(fingerprint),
 * filters closed/expired/stale postings before persistence (including live URL verification for aggregators),
 * stores raw JSON snapshots in S3/MinIO, persists new JobPostings, and publishes JobIngestedEvent.
 */
@Service
public class IngestJobsUseCase {

    private static final String MDC_CORRELATION_ID_KEY = "correlationId";
    private static final Logger log = LoggerFactory.getLogger(IngestJobsUseCase.class);

    /**
     * Sources whose fetch endpoint directly queries an authoritative open-only live API
     * (so a redundant per-item remote check seconds after fetching is unnecessary).
     */
    private static final Set<String> AUTHORITATIVE_LIVE_SOURCES = Set.of("github-issues-br", "greenhouse");

    private final List<JobSourceClient> jobSourceClients;
    private final JobDeduplicationPort deduplicationPort;
    private final JobPostingIngestionService ingestionService;
    private final JobEventPublisher jobEventPublisher;
    private final JobMetricsPort jobMetricsPort;
    private final JobListingValidityPolicy validityPolicy;
    private final JobAvailabilityVerifierPort availabilityVerifier;
    private final boolean verifyUrlLivenessOnIngestion;
    private final Clock clock;

    @Autowired
    public IngestJobsUseCase(
            List<JobSourceClient> jobSourceClients,
            JobDeduplicationPort deduplicationPort,
            JobPostingIngestionService ingestionService,
            JobEventPublisher jobEventPublisher,
            JobMetricsPort jobMetricsPort,
            JobListingValidityPolicy validityPolicy,
            JobAvailabilityVerifierPort availabilityVerifier,
            @Value("${careerradar.ingestion.freshness.verify-url-liveness-on-ingestion:true}") boolean verifyUrlLivenessOnIngestion,
            Clock clock
    ) {
        this.jobSourceClients = jobSourceClients;
        this.deduplicationPort = deduplicationPort;
        this.ingestionService = ingestionService;
        this.jobEventPublisher = jobEventPublisher;
        this.jobMetricsPort = jobMetricsPort != null ? jobMetricsPort : JobMetricsPort.NO_OP;
        this.validityPolicy = validityPolicy != null ? validityPolicy : new JobListingValidityPolicy();
        this.availabilityVerifier = availabilityVerifier != null ? availabilityVerifier : JobAvailabilityVerifierPort.NO_OP;
        this.verifyUrlLivenessOnIngestion = verifyUrlLivenessOnIngestion;
        this.clock = clock;
    }

    public IngestJobsUseCase(
            List<JobSourceClient> jobSourceClients,
            JobDeduplicationPort deduplicationPort,
            JobPostingIngestionService ingestionService,
            JobEventPublisher jobEventPublisher,
            JobMetricsPort jobMetricsPort,
            Clock clock
    ) {
        this(
                jobSourceClients,
                deduplicationPort,
                ingestionService,
                jobEventPublisher,
                jobMetricsPort,
                new JobListingValidityPolicy(),
                JobAvailabilityVerifierPort.NO_OP,
                false,
                clock
        );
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
            int totalSkippedClosedOrExpired = 0;
            int totalFailed = 0;

            for (JobSourceClient client : selectedClients) {
                SourceIngestionResult result = ingestFromClient(client, correlationId);
                sourceResults.add(result);
                totalFetched += result.fetched();
                totalIngested += result.ingested();
                totalDuplicates += result.duplicatesSkipped();
                totalSkippedClosedOrExpired += result.skippedClosedOrExpired();
                totalFailed += result.failed();
            }

            Instant finishedAt = clock.instant();
            log.info("Job ingestion finished [correlationId={}]: fetched={}, ingested={}, duplicates={}, skippedClosedOrExpired={}, failed={}",
                    correlationId, totalFetched, totalIngested, totalDuplicates, totalSkippedClosedOrExpired, totalFailed);

            return new IngestionSummary(
                    correlationId,
                    startedAt,
                    finishedAt,
                    totalFetched,
                    totalIngested,
                    totalDuplicates,
                    totalSkippedClosedOrExpired,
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
        int skippedClosedOrExpired = 0;
        int failed = 0;

        List<RawJobListing> listings;
        try {
            listings = client.fetchJobs();
            if (listings == null) {
                listings = List.of();
            }
        } catch (RuntimeException ex) {
            log.error("Failed to fetch jobs from source '{}' [correlationId={}]: {}", source, correlationId, ex.getMessage(), ex);
            return new SourceIngestionResult(source, client.supportedMarket(), 0, 0, 0, 0, 1, ex.getMessage());
        }

        fetched = listings.size();
        for (RawJobListing listing : listings) {
            try {
                ListingOutcome outcome = processListing(listing, correlationId);
                switch (outcome) {
                    case INGESTED -> ingested++;
                    case DUPLICATE -> duplicates++;
                    case SKIPPED_CLOSED_OR_EXPIRED -> skippedClosedOrExpired++;
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("Failed to ingest job '{}' from source '{}' [correlationId={}]: {}",
                        listing != null ? listing.title() : "null", source, correlationId, ex.getMessage());
            }
        }

        return new SourceIngestionResult(
                source,
                client.supportedMarket(),
                fetched,
                ingested,
                duplicates,
                skippedClosedOrExpired,
                failed,
                null
        );
    }

    private ListingOutcome processListing(RawJobListing listing, String correlationId) {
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
            return ListingOutcome.DUPLICATE;
        }

        Instant now = clock.instant();
        JobValidityResult validity = validityPolicy.evaluate(listing, now);
        if (!validity.valid()) {
            deduplicationPort.markAsSeen(fingerprint);
            String reasonTag = validity.reasonCategory().name().toLowerCase(Locale.ROOT);
            jobMetricsPort.recordJobSkipped(listing.source(), listing.market(), reasonTag);
            log.info("Skipping closed/stale listing '{}' @ {} from '{}' [correlationId={}]: {}",
                    listing.title(), listing.company(), listing.source(), correlationId, validity.rejectionReason());
            return ListingOutcome.SKIPPED_CLOSED_OR_EXPIRED;
        }

        if (shouldVerifyLivenessOnIngestion(listing.source())) {
            JobAvailabilityCheckResult availability = availabilityVerifier.checkAvailability(
                    listing.source(),
                    listing.externalId(),
                    listing.sourceUrl()
            );
            if (availability.isClosed()) {
                deduplicationPort.markAsSeen(fingerprint);
                jobMetricsPort.recordJobSkipped(listing.source(), listing.market(), "remote_closed");
                log.info("Skipping unavailable listing '{}' @ {} from '{}' [correlationId={}]: {}",
                        listing.title(), listing.company(), listing.source(), correlationId, availability.reason());
                return ListingOutcome.SKIPPED_CLOSED_OR_EXPIRED;
            }
        }

        Optional<JobPosting> savedOptional;
        try {
            savedOptional = ingestionService.persistIfNew(listing, fingerprint, now);
        } catch (DuplicateJobPostingException ex) {
            deduplicationPort.markAsSeen(fingerprint);
            return ListingOutcome.DUPLICATE;
        }

        if (savedOptional.isEmpty()) {
            deduplicationPort.markAsSeen(fingerprint);
            return ListingOutcome.DUPLICATE;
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
        return ListingOutcome.INGESTED;
    }

    private boolean shouldVerifyLivenessOnIngestion(String source) {
        if (!verifyUrlLivenessOnIngestion) {
            return false;
        }
        String normalizedSource = source != null ? source.trim().toLowerCase(Locale.ROOT) : "";
        return !AUTHORITATIVE_LIVE_SOURCES.contains(normalizedSource);
    }

    private enum ListingOutcome {
        INGESTED,
        DUPLICATE,
        SKIPPED_CLOSED_OR_EXPIRED
    }
}
