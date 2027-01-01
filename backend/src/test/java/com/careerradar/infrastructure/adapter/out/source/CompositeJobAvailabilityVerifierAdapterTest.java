package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityStatus;
import com.careerradar.domain.service.JobListingValidityPolicy;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CompositeJobAvailabilityVerifierAdapterTest {

    private HttpServer server;
    private String baseUrl;
    private CompositeJobAvailabilityVerifierAdapter adapter;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.start();
        baseUrl = "http://localhost:" + server.getAddress().getPort();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        new IngestionProperties.GitHubBrProperties(true, baseUrl, "ghp_test", 30, List.of("backend-br/vagas")),
                        null,
                        null,
                        new IngestionProperties.GreenhouseProperties(true, baseUrl, List.of())
                ),
                new IngestionProperties.FreshnessProperties(Duration.ofDays(30), true, Duration.ofSeconds(2), Duration.ofSeconds(3)),
                null
        );
        adapter = new CompositeJobAvailabilityVerifierAdapter(
                properties,
                new ObjectMapper(),
                new JobListingValidityPolicy(Duration.ofDays(30))
        );
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldDetectClosedAndOpenGitHubIssuesViaApi() {
        registerRoute("/repos/backend-br/vagas/issues/10", 200, """
                {"state":"closed","title":"[Remoto] Java Dev","labels":[]}
                """);
        registerRoute("/repos/backend-br/vagas/issues/11", 200, """
                {"state":"open","title":"[Remoto] Java Dev","labels":[{"name":"Vaga Encerrada"}]}
                """);
        registerRoute("/repos/backend-br/vagas/issues/12", 200, """
                {"state":"open","title":"[Remoto] Java Dev","labels":[{"name":"Java"}]}
                """);
        registerRoute("/repos/backend-br/vagas/issues/13", 403, """
                {"message":"API rate limit exceeded"}
                """);

        JobAvailabilityCheckResult closedState = adapter.checkAvailability(
                "github-issues-br", "backend-br/vagas#10", "https://github.com/backend-br/vagas/issues/10"
        );
        JobAvailabilityCheckResult closedLabel = adapter.checkAvailability(
                "github-issues-br", "backend-br/vagas#11", "https://github.com/backend-br/vagas/issues/11"
        );
        JobAvailabilityCheckResult openIssue = adapter.checkAvailability(
                "github-issues-br", "backend-br/vagas#12", "https://github.com/backend-br/vagas/issues/12"
        );
        JobAvailabilityCheckResult rateLimited = adapter.checkAvailability(
                "github-issues-br", "backend-br/vagas#13", "https://github.com/backend-br/vagas/issues/13"
        );

        assertThat(closedState.status()).isEqualTo(JobAvailabilityStatus.CLOSED);
        assertThat(closedLabel.status()).isEqualTo(JobAvailabilityStatus.CLOSED);
        assertThat(openIssue.status()).isEqualTo(JobAvailabilityStatus.OPEN);
        assertThat(rateLimited.status()).isEqualTo(JobAvailabilityStatus.UNKNOWN);
    }

    @Test
    void shouldDetectClosedAndOpenGreenhouseJobsViaApi() {
        registerRoute("/v1/boards/nubank/jobs/7701", 200, "{\"id\":7701}");
        registerRoute("/v1/boards/nubank/jobs/7702", 404, "{\"error\":\"Not Found\"}");

        JobAvailabilityCheckResult openJob = adapter.checkAvailability(
                "greenhouse", "nubank:7701", "https://boards.greenhouse.io/nubank/jobs/7701"
        );
        JobAvailabilityCheckResult closedJob = adapter.checkAvailability(
                "greenhouse", "nubank:7702", "https://boards.greenhouse.io/nubank/jobs/7702"
        );

        assertThat(openJob.status()).isEqualTo(JobAvailabilityStatus.OPEN);
        assertThat(closedJob.status()).isEqualTo(JobAvailabilityStatus.CLOSED);
    }

    @Test
    void shouldDetectHttp404Soft404ClosedBannersAndFailOpenOn403ForAggregatorUrls() {
        registerRoute("/jobs/active", 200, "<html><body><h1>Senior Java Engineer</h1><p>Apply now!</p></body></html>");
        registerRoute("/jobs/gone", 410, "Gone");
        registerRoute("/jobs/soft-en", 200, "<html><body><p>Sorry, this job is no longer accepting applications.</p></body></html>");
        registerRoute("/jobs/soft-br", 200, "<html><body><div class='alert'>Esta vaga não está mais disponível.</div></body></html>");
        registerRoute("/jobs/waf", 403, "Access denied by WAF");

        assertThat(adapter.checkAvailability("remotive", "1", baseUrl + "/jobs/active").status())
                .isEqualTo(JobAvailabilityStatus.OPEN);
        assertThat(adapter.checkAvailability("adzuna", "br:2", baseUrl + "/jobs/gone").status())
                .isEqualTo(JobAvailabilityStatus.CLOSED);
        assertThat(adapter.checkAvailability("remotive", "3", baseUrl + "/jobs/soft-en").status())
                .isEqualTo(JobAvailabilityStatus.CLOSED);
        assertThat(adapter.checkAvailability("adzuna", "br:4", baseUrl + "/jobs/soft-br").status())
                .isEqualTo(JobAvailabilityStatus.CLOSED);
        assertThat(adapter.checkAvailability("adzuna", "br:5", baseUrl + "/jobs/waf").status())
                .isEqualTo(JobAvailabilityStatus.UNKNOWN);
    }

    private void registerRoute(String path, int statusCode, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
    }
}
