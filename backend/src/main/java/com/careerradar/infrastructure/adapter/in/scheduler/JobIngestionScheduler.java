package com.careerradar.infrastructure.adapter.in.scheduler;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.ReconciliationSummary;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.application.usecase.ReconcileExpiredJobsUseCase;
import com.careerradar.infrastructure.config.IngestionProperties;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Distributed-lock protected scheduler triggering periodic multi-market job ingestion
 * and periodic reconciliation/archival of closed or expired job postings.
 */
@Component
public class JobIngestionScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobIngestionScheduler.class);

    private final IngestJobsUseCase ingestJobsUseCase;
    private final ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase;
    private final boolean reconciliationEnabled;

    public JobIngestionScheduler(
            IngestJobsUseCase ingestJobsUseCase,
            ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase,
            IngestionProperties ingestionProperties
    ) {
        this.ingestJobsUseCase = ingestJobsUseCase;
        this.reconcileExpiredJobsUseCase = reconcileExpiredJobsUseCase;
        this.reconciliationEnabled = ingestionProperties.reconciliation().enabled();
    }

    @Scheduled(cron = "${careerradar.ingestion.scheduler.cron:0 0 */4 * * *}")
    @SchedulerLock(
            name = "job_ingestion_scheduled_run",
            lockAtLeastFor = "${careerradar.ingestion.scheduler.lock-at-least-for:PT1M}",
            lockAtMostFor = "${careerradar.ingestion.scheduler.lock-at-most-for:PT15M}"
    )
    public void runScheduledIngestion() {
        log.info("Starting scheduled multi-market job ingestion...");
        IngestionSummary summary = ingestJobsUseCase.execute();
        log.info("Completed scheduled job ingestion [correlationId={}]: ingested={}, duplicates={}, skippedClosedOrExpired={}, failed={}",
                summary.correlationId(),
                summary.totalIngested(),
                summary.totalDuplicatesSkipped(),
                summary.totalSkippedClosedOrExpired(),
                summary.totalFailed());
    }

    @Scheduled(cron = "${careerradar.ingestion.reconciliation.cron:0 30 */6 * * *}")
    @SchedulerLock(
            name = "job_expiration_reconciliation_run",
            lockAtLeastFor = "${careerradar.ingestion.reconciliation.lock-at-least-for:PT1M}",
            lockAtMostFor = "${careerradar.ingestion.reconciliation.lock-at-most-for:PT15M}"
    )
    public void runScheduledReconciliation() {
        if (!reconciliationEnabled) {
            log.debug("Scheduled job reconciliation is disabled. Skipping.");
            return;
        }
        log.info("Starting scheduled expired/closed job reconciliation...");
        ReconciliationSummary summary = reconcileExpiredJobsUseCase.execute();
        log.info("Completed scheduled job reconciliation [correlationId={}]: checked={}, archived={}, stillOpen={}, unverified={}, failed={}",
                summary.correlationId(),
                summary.totalChecked(),
                summary.totalArchived(),
                summary.stillOpen(),
                summary.unverified(),
                summary.failed());
    }
}
