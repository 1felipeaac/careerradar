package com.careerradar.application.service;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.port.out.DocumentStoragePort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.RawJobListing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * Transactional application service that persists a single job posting idempotently
 * alongside its raw JSON snapshot in S3/MinIO.
 */
@Service
public class JobPostingIngestionService {

    private static final DateTimeFormatter SNAPSHOT_DATE_FORMATTER =
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    private final JobPostingRepository jobPostingRepository;
    private final DocumentStoragePort documentStoragePort;

    public JobPostingIngestionService(
            JobPostingRepository jobPostingRepository,
            DocumentStoragePort documentStoragePort
    ) {
        this.jobPostingRepository = jobPostingRepository;
        this.documentStoragePort = documentStoragePort;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<JobPosting> persistIfNew(
            RawJobListing listing,
            JobFingerprint fingerprint,
            Instant ingestedAt
    ) {
        if (jobPostingRepository.existsByFingerprint(fingerprint)) {
            return Optional.empty();
        }

        JobPosting jobPosting = JobPosting.ingest(
                fingerprint,
                listing.source(),
                listing.externalId(),
                listing.title(),
                listing.company(),
                listing.location(),
                listing.description(),
                listing.sourceUrl(),
                listing.market(),
                listing.workModel(),
                listing.contractType(),
                listing.englishRequirement(),
                listing.seniorityLevel(),
                listing.salaryRange(),
                listing.tags(),
                listing.publishedAt(),
                ingestedAt
        );

        if (listing.rawPayloadJson() != null && !listing.rawPayloadJson().isBlank()) {
            String snapshotKey = buildSnapshotKey(listing.market(), ingestedAt, fingerprint);
            String storedKey = documentStoragePort.store(
                    snapshotKey,
                    listing.rawPayloadJson().getBytes(StandardCharsets.UTF_8),
                    "application/json"
            );
            jobPosting.attachSnapshotKey(storedKey, ingestedAt);
        }

        JobPosting saved = jobPostingRepository.save(jobPosting);
        return Optional.of(saved);
    }

    public static String buildSnapshotKey(JobMarket market, Instant timestamp, JobFingerprint fingerprint) {
        String formattedDate = SNAPSHOT_DATE_FORMATTER.format(timestamp);
        String marketSegment = market.name().toLowerCase(Locale.ROOT);
        return "snapshots/%s/%s/%s.json".formatted(marketSegment, formattedDate, fingerprint.value());
    }
}
