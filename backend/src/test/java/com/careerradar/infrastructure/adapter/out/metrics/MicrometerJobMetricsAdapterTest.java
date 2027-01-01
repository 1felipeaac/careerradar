package com.careerradar.infrastructure.adapter.out.metrics;

import com.careerradar.domain.model.vo.JobMarket;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerJobMetricsAdapterTest {

    private PrometheusMeterRegistry registry;
    private MicrometerJobMetricsAdapter adapter;

    @BeforeEach
    void setUp() {
        registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        adapter = new MicrometerJobMetricsAdapter(registry);
    }

    @Test
    void shouldExposeCustomMetricsInPrometheusScrapeFormatWithExpectedNamesAndTags() {
        adapter.recordJobIngested("GitHub-BR", JobMarket.NATIONAL_BR);
        adapter.recordJobIngested("github-br", JobMarket.NATIONAL_BR);
        adapter.recordJobIngested("remotive", JobMarket.INTERNATIONAL);

        adapter.recordJobSkipped("github-issues-br", JobMarket.NATIONAL_BR, "closed_label");
        adapter.recordJobArchived("greenhouse", JobMarket.INTERNATIONAL, "remote_closed");

        adapter.recordJobMatched(JobMarket.NATIONAL_BR);
        adapter.recordJobMatched(JobMarket.INTERNATIONAL);

        adapter.recordAiEvaluationDuration(Duration.ofMillis(420), JobMarket.INTERNATIONAL, "success");
        adapter.recordAiEvaluationDuration(Duration.ofMillis(120), JobMarket.NATIONAL_BR, "error");

        String scrape = registry.scrape();

        assertThat(scrape)
                .contains("careerradar_jobs_ingested_total{market=\"NATIONAL_BR\",source=\"github-br\"} 2.0")
                .contains("careerradar_jobs_ingested_total{market=\"INTERNATIONAL\",source=\"remotive\"} 1.0")
                .contains("careerradar_jobs_skipped_total{market=\"NATIONAL_BR\",reason=\"closed_label\",source=\"github-issues-br\"} 1.0")
                .contains("careerradar_jobs_archived_total{market=\"INTERNATIONAL\",reason=\"remote_closed\",source=\"greenhouse\"} 1.0")
                .contains("careerradar_jobs_matched_total{market=\"NATIONAL_BR\"} 1.0")
                .contains("careerradar_jobs_matched_total{market=\"INTERNATIONAL\"} 1.0")
                .contains("careerradar_ai_eval_duration_seconds_count{market=\"INTERNATIONAL\",outcome=\"success\"} 1")
                .contains("careerradar_ai_eval_duration_seconds_sum{market=\"INTERNATIONAL\",outcome=\"success\"} 0.42")
                .contains("careerradar_ai_eval_duration_seconds_count{market=\"NATIONAL_BR\",outcome=\"error\"} 1");
    }
}
