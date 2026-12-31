package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RemotiveAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldFetchAndMapInternationalRemoteJobsFromRemotive() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        null,
                        null,
                        new IngestionProperties.RemotiveProperties(
                                true,
                                "https://remotive.com",
                                "software-dev",
                                20
                        ),
                        null
                )
        );

        String responseJson = """
                {
                  "job-count": 1,
                  "jobs": [
                    {
                      "id": 1987654,
                      "url": "https://remotive.com/remote-jobs/software-dev/senior-java-engineer-1987654",
                      "title": "Senior Java Backend Engineer",
                      "company_name": "Acme Global",
                      "category": "Software Development",
                      "tags": ["java", "spring", "aws"],
                      "job_type": "contract",
                      "publication_date": "2026-03-15T18:45:00",
                      "candidate_required_location": "LATAM, Americas",
                      "salary": "$90,000 - $120,000",
                      "description": "<p>Build resilient <strong>Java 21</strong> microservices.</p>"
                    }
                  ]
                }
                """;

        server.expect(requestTo("https://remotive.com/api/remote-jobs?category=software-dev"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        RemotiveAdapter adapter = new RemotiveAdapter(builder, properties, objectMapper);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(adapter.sourceName()).isEqualTo("remotive");
        assertThat(adapter.supportedMarket()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(jobs).hasSize(1);

        RawJobListing job = jobs.get(0);
        assertThat(job.externalId()).isEqualTo("1987654");
        assertThat(job.company()).isEqualTo("Acme Global");
        assertThat(job.location()).isEqualTo("LATAM, Americas");
        assertThat(job.market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(job.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(job.contractType()).isEqualTo(ContractType.CONTRACTOR_B2B);
        assertThat(job.seniorityLevel()).isEqualTo(SeniorityLevel.SENIOR);
        assertThat(job.description()).isEqualTo("Build resilient Java 21 microservices.");
        assertThat(job.salaryRange()).isNotNull();
        assertThat(job.salaryRange().currency()).isEqualTo(Currency.USD);
        assertThat(job.salaryRange().min()).isEqualByComparingTo("90000.00");
        assertThat(job.salaryRange().max()).isEqualByComparingTo("120000.00");
        assertThat(job.publishedAt()).isEqualTo(Instant.parse("2026-03-15T18:45:00Z"));
        assertThat(job.tags()).contains("java", "spring", "aws");
        assertThat(job.rawPayloadJson()).contains("\"id\":1987654");
    }
}
