package com.careerradar.application.usecase;

import com.careerradar.application.dto.ReconciliationSummary;
import com.careerradar.application.service.JobArchivalService;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityStatus;
import com.careerradar.domain.port.out.JobAvailabilityVerifierPort;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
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
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Periodically (and on-demand) reconciles active persisted jobs against freshness/closed-signal rules
 * and live remote availability (GitHub API, Greenhouse API, or HTTP URL liveness), archiving closed postings.
 */
@Service
public class ReconcileExpiredJobsUseCase {

    public static final int MAX_RECONCILIATION_LIMIT = 1000;
    private static final String MDC_CORRELATION_ID_KEY = "correlationId";
    private static final Logger log = LoggerFactory.getLogger(ReconcileExpiredJobsUseCase.class);

    private final JobPostingRepository jobPostingRepository;
    private final JobArchivalService jobArchivalService;
    private final JobListingValidityPolicy validityPolicy;
    private final JobAvailabilityVerifierPort availabilityVerifier;
    private final JobMetricsPort jobMetricsPort;
    private final int defaultBatchSize;
    private final boolean defaultCheckLiveUrls;
    private final Clock clock;

    @Autowired
    public ReconcileExpiredJobsUseCase(
            JobPostingRepository jobPostingRepository,
            JobArchivalService jobArchivalService,
            JobListingValidityPolicy validityPolicy,
            JobAvailabilityVerifierPort availabilityVerifier,
            JobMetricsPort jobMetricsPort,
            @Value("${careerradar.ingestion.reconciliation.batch-size:200}") int defaultBatchSize,
            @Value("${careerradar.ingestion.reconciliation.check-live-urls:true}") boolean defaultCheckLiveUrls,
            Clock clock
    ) {
        this.jobPostingRepository = jobPostingRepository;
        this.jobArchivalService = jobArchivalService;
        this.validityPolicy = validityPolicy != null ? validityPolicy : new JobListingValidityPolicy();
        this.availabilityVerifier = availabilityVerifier != null ? availabilityVerifier : JobAvailabilityVerifierPort.NO_OP;
        this.jobMetricsPort = jobMetricsPort != null ? jobMetricsPort : JobMetricsPort.NO_OP;
        this.defaultBatchSize = defaultBatchSize > 0 ? Math.min(defaultBatchSize, MAX_RECONCILIATION_LIMIT) : 200;
        this.defaultCheckLiveUrls = defaultCheckLiveUrls;
        this.clock = clock;
    }

    public ReconciliationSummary execute() {
        return execute(null, null, null);
    }

    public ReconciliationSummary execute(String sourceFilter, Boolean checkLiveUrls, Integer limit) {
        int effectiveLimit = limit != null ? limit : defaultBatchSize;
        if (effectiveLimit < 1 || effectiveLimit > MAX_RECONCILIATION_LIMIT) {
            throw new InvalidDomainValueException(
                    "Reconciliation limit must be between 1 and %d, got: %d".formatted(MAX_RECONCILIATION_LIMIT, effectiveLimit)
            );
        }
        boolean shouldCheckLive = checkLiveUrls != null ? checkLiveUrls : defaultCheckLiveUrls;
        String normalizedSource = (sourceFilter == null || sourceFilter.isBlank()) ? null : sourceFilter.trim();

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
            List<JobPosting> activeJobs = jobPostingRepository.findActiveForReconciliation(normalizedSource, effectiveLimit);

            int archivedByValidity = 0;
            int archivedByLiveCheck = 0;
            int stillOpen = 0;
            int unverified = 0;
            int failed = 0;

            for (JobPosting job : activeJobs) {
                try {
                    Instant now = clock.instant();
                    JobValidityResult validity = validityPolicy.evaluate(job, now);
                    if (!validity.valid()) {
                        if (jobArchivalService.archiveIfActive(job.getId(), now)) {
                            archivedByValidity++;
                            String reasonTag = validity.reasonCategory().name().toLowerCase(Locale.ROOT);
                            jobMetricsPort.recordJobArchived(job.getSource(), job.getMarket(), reasonTag);
                            log.info("Archived stale/closed job {} ('{}' @ {}) [correlationId={}]: {}",
                                    job.getId(), job.getTitle(), job.getCompany(), correlationId, validity.rejectionReason());
                        }
                        continue;
                    }

                    if (!shouldCheckLive) {
                        stillOpen++;
                        continue;
                    }

                    JobAvailabilityCheckResult liveResult = availabilityVerifier.checkAvailability(
                            job.getSource(),
                            job.getExternalId(),
                            job.getSourceUrl()
                    );
                    if (liveResult.isClosed()) {
                        if (jobArchivalService.archiveIfActive(job.getId(), clock.instant())) {
                            archivedByLiveCheck++;
                            jobMetricsPort.recordJobArchived(job.getSource(), job.getMarket(), "remote_closed");
                            log.info("Archived remotely closed job {} ('{}' @ {}) [correlationId={}]: {}",
                                    job.getId(), job.getTitle(), job.getCompany(), correlationId, liveResult.reason());
                        }
                    } else if (liveResult.status() == JobAvailabilityStatus.OPEN) {
                        stillOpen++;
                    } else {
                        unverified++;
                    }
                } catch (RuntimeException ex) {
                    failed++;
                    log.warn("Failed to reconcile job {} [correlationId={}]: {}",
                            job.getId(), correlationId, ex.getMessage());
                }
            }

            Instant finishedAt = clock.instant();
            log.info("Job reconciliation finished [correlationId={}]: checked={}, archivedByValidity={}, archivedByLiveCheck={}, stillOpen={}, unverified={}, failed={}",
                    correlationId, activeJobs.size(), archivedByValidity, archivedByLiveCheck, stillOpen, unverified, failed);

            return new ReconciliationSummary(
                    correlationId,
                    startedAt,
                    finishedAt,
                    activeJobs.size(),
                    archivedByValidity,
                    archivedByLiveCheck,
                    stillOpen,
                    unverified,
                    failed
            );
        } finally {
            if (boundLocally) {
                MDC.remove(MDC_CORRELATION_ID_KEY);
            }
        }
    }
}
