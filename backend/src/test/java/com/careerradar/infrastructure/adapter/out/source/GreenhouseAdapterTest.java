package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GreenhouseAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldFetchConfiguredBrAndGlobalBoardsAndHandleMissingBoardGracefully() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        null,
                        null,
                        null,
                        new IngestionProperties.GreenhouseProperties(
                                true,
                                "https://boards-api.greenhouse.io",
                                List.of(
                                        new IngestionProperties.GreenhouseBoard("nubank", "Nubank", JobMarket.NATIONAL_BR),
                                        new IngestionProperties.GreenhouseBoard("missingco", "MissingCo", JobMarket.INTERNATIONAL),
                                        new IngestionProperties.GreenhouseBoard("stripe", "Stripe", JobMarket.INTERNATIONAL)
                                )
                        )
                )
        );

        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/nubank/jobs?content=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": 7701,
                              "title": "Senior Software Engineer - Clojure / Java",
                              "updated_at": "2026-03-16T10:15:00-03:00",
                              "absolute_url": "https://boards.greenhouse.io/nubank/jobs/7701",
                              "location": { "name": "São Paulo - Híbrido" },
                              "content": "&lt;p&gt;Modelo híbrido em São Paulo. Contratação CLT.&lt;/p&gt;",
                              "departments": [{ "name": "Engineering" }],
                              "offices": [{ "name": "São Paulo" }]
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/missingco/jobs?content=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/stripe/jobs?content=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": 8802,
                              "title": "Staff Backend Engineer (TypeScript / Java)",
                              "updated_at": "2026-03-16T18:00:00Z",
                              "absolute_url": "https://boards.greenhouse.io/stripe/jobs/8802",
                              "location": { "name": "Remote - LATAM" },
                              "content": "&lt;div&gt;Work remotely from LATAM with fluent English (C1).&lt;/div&gt;",
                              "departments": [{ "name": "Core Infrastructure" }],
                              "offices": [{ "name": "Remote" }]
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        GreenhouseAdapter adapter = new GreenhouseAdapter(builder, properties, objectMapper);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(adapter.sourceName()).isEqualTo("greenhouse");
        assertThat(adapter.supportedMarket()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(jobs).hasSize(2);

        RawJobListing nubankJob = jobs.get(0);
        assertThat(nubankJob.externalId()).isEqualTo("nubank:7701");
        assertThat(nubankJob.company()).isEqualTo("Nubank");
        assertThat(nubankJob.market()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(nubankJob.workModel()).isEqualTo(WorkModel.HYBRID);
        assertThat(nubankJob.seniorityLevel()).isEqualTo(SeniorityLevel.SENIOR);
        assertThat(nubankJob.description()).isEqualTo("Modelo híbrido em São Paulo. Contratação CLT.");

        RawJobListing stripeJob = jobs.get(1);
        assertThat(stripeJob.externalId()).isEqualTo("stripe:8802");
        assertThat(stripeJob.company()).isEqualTo("Stripe");
        assertThat(stripeJob.market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(stripeJob.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(stripeJob.seniorityLevel()).isEqualTo(SeniorityLevel.STAFF);
        assertThat(stripeJob.tags()).contains("java", "typescript", "core infrastructure");
    }
}
