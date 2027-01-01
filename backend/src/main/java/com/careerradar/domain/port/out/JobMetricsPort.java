package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.JobMarket;

import java.time.Duration;

/**
 * Outbound telemetry port for recording domain-level job ingestion, matching,
 * and AI evaluation metrics without coupling domain or application code to Micrometer.
 */
public interface JobMetricsPort {

    JobMetricsPort NO_OP = new JobMetricsPort() {
        @Override
        public void recordJobIngested(String source, JobMarket market) {
        }

        @Override
        public void recordJobMatched(JobMarket market) {
        }

        @Override
        public void recordAiEvaluationDuration(Duration duration, JobMarket market, String outcome) {
        }
    };

    void recordJobIngested(String source, JobMarket market);

    default void recordJobSkipped(String source, JobMarket market, String reason) {
    }

    default void recordJobArchived(String source, JobMarket market, String reason) {
    }

    void recordJobMatched(JobMarket market);

    void recordAiEvaluationDuration(Duration duration, JobMarket market, String outcome);
}
