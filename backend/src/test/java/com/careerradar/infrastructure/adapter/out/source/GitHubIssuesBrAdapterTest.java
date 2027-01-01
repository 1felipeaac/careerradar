package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubIssuesBrAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-03-16T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void shouldFetchAndMapGitHubBrIssuesAndSkipPullRequests() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        new IngestionProperties.GitHubBrProperties(
                                true,
                                "https://api.github.com",
                                "ghp_test_token",
                                30,
                                List.of("backend-br/vagas", "frontendbr/vagas")
                        ),
                        null,
                        null,
                        null
                )
        );

        String backendIssuesJson = """
                [
                  {
                    "id": 1001,
                    "number": 42,
                    "title": "[Remoto] Desenvolvedor Java Spring Boot Pleno @ FinTech BR",
                    "body": "Buscamos dev Java com Spring Boot e PostgreSQL. Regime CLT. Faixa R$ 10.000 - R$ 14.000.",
                    "html_url": "https://github.com/backend-br/vagas/issues/42",
                    "created_at": "2026-03-10T14:30:00Z",
                    "user": { "login": "recruiter-br" },
                    "labels": [
                      { "name": "Remoto" },
                      { "name": "CLT" },
                      { "name": "Pleno" },
                      { "name": "Java" }
                    ]
                  },
                  {
                    "id": 1002,
                    "number": 43,
                    "state": "open",
                    "title": "Pull Request should be ignored",
                    "body": "PR body",
                    "html_url": "https://github.com/backend-br/vagas/pull/43",
                    "created_at": "2026-03-10T15:00:00Z",
                    "pull_request": { "url": "https://api.github.com/repos/backend-br/vagas/pulls/43" },
                    "labels": []
                  },
                  {
                    "id": 1003,
                    "number": 44,
                    "state": "closed",
                    "title": "Closed issue should be skipped",
                    "body": "Already closed",
                    "html_url": "https://github.com/backend-br/vagas/issues/44",
                    "created_at": "2026-03-10T16:00:00Z",
                    "labels": []
                  }
                ]
                """;

        String frontendIssuesJson = """
                [
                  {
                    "id": 2001,
                    "number": 99,
                    "title": "[Remoto] Frontend React + Node @ TechCorp",
                    "body": "Atuação com React, TypeScript e Node. Contratação PJ.",
                    "html_url": "https://github.com/frontendbr/vagas/issues/99",
                    "created_at": "2026-03-11T09:00:00Z",
                    "user": { "login": "techcorp-hr" },
                    "labels": [
                      { "name": "Remoto" },
                      { "name": "PJ" },
                      { "name": "React" },
                      { "name": "Node" }
                    ]
                  }
                ]
                """;

        server.expect(requestTo("https://api.github.com/repos/backend-br/vagas/issues?state=open&sort=created&direction=desc&per_page=30&since=2026-02-14T12:00:00Z"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer ghp_test_token"))
                .andRespond(withSuccess(backendIssuesJson, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.github.com/repos/frontendbr/vagas/issues?state=open&sort=created&direction=desc&per_page=30&since=2026-02-14T12:00:00Z"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(frontendIssuesJson, MediaType.APPLICATION_JSON));

        GitHubIssuesBrAdapter adapter = new GitHubIssuesBrAdapter(builder, properties, objectMapper, fixedClock);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(adapter.sourceName()).isEqualTo("github-issues-br");
        assertThat(adapter.supportedMarket()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(jobs).hasSize(2);

        RawJobListing javaJob = jobs.get(0);
        assertThat(javaJob.externalId()).isEqualTo("backend-br/vagas#42");
        assertThat(javaJob.company()).isEqualTo("FinTech BR");
        assertThat(javaJob.market()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(javaJob.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(javaJob.contractType()).isEqualTo(ContractType.CLT);
        assertThat(javaJob.seniorityLevel()).isEqualTo(SeniorityLevel.MID);
        assertThat(javaJob.tags()).contains("remoto", "clt", "pleno", "java", "spring boot");
        assertThat(javaJob.salaryRange()).isNotNull();
        assertThat(javaJob.salaryRange().min()).isEqualByComparingTo("10000.00");
        assertThat(javaJob.salaryRange().max()).isEqualByComparingTo("14000.00");
        assertThat(javaJob.rawPayloadJson()).contains("\"number\":42");

        RawJobListing reactJob = jobs.get(1);
        assertThat(reactJob.externalId()).isEqualTo("frontendbr/vagas#99");
        assertThat(reactJob.contractType()).isEqualTo(ContractType.PJ);
        assertThat(reactJob.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(reactJob.tags()).contains("react", "node", "pj", "remoto");
    }

    @Test
    void shouldContinueFetchingOtherReposWhenOneRepositoryFails() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        IngestionProperties properties = new IngestionProperties(
                null,
                null,
                new IngestionProperties.SourcesProperties(
                        new IngestionProperties.GitHubBrProperties(
                                true,
                                "https://api.github.com",
                                "",
                                30,
                                List.of("backend-br/vagas", "soujava/vagas-java")
                        ),
                        null,
                        null,
                        null
                )
        );

        server.expect(requestTo("https://api.github.com/repos/backend-br/vagas/issues?state=open&sort=created&direction=desc&per_page=30&since=2026-02-14T12:00:00Z"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        server.expect(requestTo("https://api.github.com/repos/soujava/vagas-java/issues?state=open&sort=created&direction=desc&per_page=30&since=2026-02-14T12:00:00Z"))
                .andRespond(withSuccess("""
                        [
                          {
                            "id": 3001,
                            "number": 7,
                            "state": "open",
                            "title": "Java Senior Remoto @ SouJava Partner",
                            "body": "Java 21 + Spring Boot",
                            "html_url": "https://github.com/soujava/vagas-java/issues/7",
                            "created_at": "2026-03-12T10:00:00Z",
                            "user": { "login": "soujava" },
                            "labels": [{ "name": "Remoto" }, { "name": "Java" }]
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        GitHubIssuesBrAdapter adapter = new GitHubIssuesBrAdapter(builder, properties, objectMapper, fixedClock);
        List<RawJobListing> jobs = adapter.fetchJobs();

        server.verify();
        assertThat(jobs).hasSize(1);
        assertThat(jobs.get(0).externalId()).isEqualTo("soujava/vagas-java#7");
    }
}
