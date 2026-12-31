package com.careerradar.infrastructure.adapter.in.scheduler;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.usecase.IngestJobsUseCase;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Distributed-lock protected scheduler triggering periodic multi-market job ingestion.
 */
@Component
public class JobIngestionScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobIngestionScheduler.class);

    private final IngestJobsUseCase ingestJobsUseCase;

    public JobIngestionScheduler(IngestJobsUseCase ingestJobsUseCase) {
        this.ingestJobsUseCase = ingestJobsUseCase;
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
        log.info("Completed scheduled job ingestion [correlationId={}]: ingested={}, duplicates={}, failed={}",
                summary.correlationId(),
                summary.totalIngested(),
                summary.totalDuplicatesSkipped(),
                summary.totalFailed());
    }
}
