package com.careerradar.infrastructure.adapter.out.metrics;

import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.port.out.JobMetricsPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Micrometer adapter exposing custom CareerRadar metrics on /actuator/prometheus:
 * - careerradar_jobs_ingested_total (tags: source, market)
 * - careerradar_jobs_matched_total (tags: market)
 * - careerradar_ai_eval_duration_seconds (tags: market, outcome)
 */
@Component
public class MicrometerJobMetricsAdapter implements JobMetricsPort {

    public static final String JOBS_INGESTED_METRIC = "careerradar.jobs.ingested";
    public static final String JOBS_MATCHED_METRIC = "careerradar.jobs.matched";
    public static final String AI_EVAL_DURATION_METRIC = "careerradar.ai.eval.duration";

    private static final String TAG_SOURCE = "source";
    private static final String TAG_MARKET = "market";
    private static final String TAG_OUTCOME = "outcome";

    private final MeterRegistry meterRegistry;

    public MicrometerJobMetricsAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordJobIngested(String source, JobMarket market) {
        Counter.builder(JOBS_INGESTED_METRIC)
                .description("Total number of unique job postings ingested per source and market")
                .tag(TAG_SOURCE, normalizeTag(source))
                .tag(TAG_MARKET, normalizeMarket(market))
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordJobMatched(JobMarket market) {
        Counter.builder(JOBS_MATCHED_METRIC)
                .description("Total number of high-match job evaluations published per market")
                .tag(TAG_MARKET, normalizeMarket(market))
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordAiEvaluationDuration(Duration duration, JobMarket market, String outcome) {
        Duration safeDuration = (duration == null || duration.isNegative()) ? Duration.ZERO : duration;
        Timer.builder(AI_EVAL_DURATION_METRIC)
                .description("Duration of Gemini AI job match evaluations in seconds")
                .tag(TAG_MARKET, normalizeMarket(market))
                .tag(TAG_OUTCOME, normalizeTag(outcome))
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(safeDuration);
    }

    private static String normalizeMarket(JobMarket market) {
        return market != null ? market.name() : "UNKNOWN";
    }

    private static String normalizeTag(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
