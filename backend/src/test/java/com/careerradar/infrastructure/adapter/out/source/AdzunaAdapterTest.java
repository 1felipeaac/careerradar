package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdzunaAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldSkipGracefullyWithoutHttpCallsWhenCredentialsMissing() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        null,
                        new IngestionProperties.AdzunaProperties(
                                true,
                                "https://api.adzuna.com",
                                "",
                                "",
                                List.of("br", "us"),
                                "java",
                                10
                        ),
                        null,
                        null
                )
        );

        AdzunaAdapter adapter = new AdzunaAdapter(builder, properties, objectMapper);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(jobs).isEmpty();
    }

    @Test
    void shouldFetchConfiguredBrAndUsCountriesWithBigDecimalSalaries() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        null,
                        new IngestionProperties.AdzunaProperties(
                                true,
                                "https://api.adzuna.com",
                                "test-app-id",
                                "test-app-key",
                                List.of("br", "us"),
                                "java",
                                10
                        ),
                        null,
                        null
                )
        );

        server.expect(requestTo("https://api.adzuna.com/v1/api/jobs/br/search/1?app_id=test-app-id&app_key=test-app-key&results_per_page=10&what=java&max_days_old=30&sort_by=date&content-type=application/json"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "results": [
                            {
                              "id": "br-500",
                              "title": "Desenvolvedor Java Remoto",
                              "description": "Vaga CLT para backend Java com Spring Boot",
                              "redirect_url": "https://www.adzuna.com.br/details/br-500",
                              "created": "2026-03-14T12:00:00Z",
                              "salary_min": 12000.50,
                              "salary_max": 16500.75,
                              "contract_type": "permanent",
                              "company": { "display_name": "Banco Digital BR" },
                              "location": { "display_name": "São Paulo, Brasil" },
                              "category": { "label": "IT Jobs", "tag": "it-jobs" }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.adzuna.com/v1/api/jobs/us/search/1?app_id=test-app-id&app_key=test-app-key&results_per_page=10&what=java&max_days_old=30&sort_by=date&content-type=application/json"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "results": [
                            {
                              "id": "us-900",
                              "title": "Senior Backend Engineer (Remote)",
                              "description": "Contractor B2B role building distributed Java services.",
                              "redirect_url": "https://www.adzuna.com/details/us-900",
                              "created": "2026-03-14T15:00:00Z",
                              "salary_min": 130000,
                              "salary_max": 160000,
                              "contract_type": "contract",
                              "company": { "display_name": "Global Cloud Inc" },
                              "location": { "display_name": "Remote, US" },
                              "category": { "label": "IT Jobs", "tag": "it-jobs" }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        AdzunaAdapter adapter = new AdzunaAdapter(builder, properties, objectMapper);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(jobs).hasSize(2);

        RawJobListing brJob = jobs.get(0);
        assertThat(brJob.market()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(brJob.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(brJob.salaryRange()).isNotNull();
        assertThat(brJob.salaryRange().currency()).isEqualTo(Currency.BRL);
        assertThat(brJob.salaryRange().min()).isEqualByComparingTo("12000.50");
        assertThat(brJob.salaryRange().max()).isEqualByComparingTo("16500.75");

        RawJobListing usJob = jobs.get(1);
        assertThat(usJob.market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(usJob.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(usJob.salaryRange()).isNotNull();
        assertThat(usJob.salaryRange().currency()).isEqualTo(Currency.USD);
        assertThat(usJob.salaryRange().min()).isEqualByComparingTo("130000.00");
        assertThat(usJob.salaryRange().max()).isEqualByComparingTo("160000.00");
    }
}
