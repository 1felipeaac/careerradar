package com.careerradar.integration;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.DocumentStoragePort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.adapter.in.web.dto.IngestionTriggerResponse;
import com.careerradar.infrastructure.adapter.out.messaging.JobIngestedMessage;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataJobPostingRepository;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@Import(JobIngestionIntegrationTest.StubJobSourceConfig.class)
@TestPropertySource(properties = {
        "careerradar.ingestion.scheduler.cron=-",
        "careerradar.ingestion.reconciliation.cron=-",
        "careerradar.ingestion.freshness.verify-url-liveness-on-ingestion=false",
        "careerradar.matching.consumer.enabled=false",
        "careerradar.alerts.consumer.enabled=false",
        "careerradar.ingestion.sources.github-br.enabled=false",
        "careerradar.ingestion.sources.adzuna.enabled=false",
        "careerradar.ingestion.sources.remotive.enabled=false",
        "careerradar.ingestion.sources.greenhouse.enabled=false"
})
class JobIngestionIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitMq = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    @Autowired
    private IngestJobsUseCase ingestJobsUseCase;

    @Autowired
    private JobPostingRepository jobPostingRepository;

    @Autowired
    private SpringDataJobPostingRepository springDataJobPostingRepository;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private TestRestTemplate restTemplate;

    @MockitoBean
    private DocumentStoragePort documentStoragePort;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        when(jwtDecoder.decode("admin-test-token")).thenReturn(
                Jwt.withTokenValue("admin-test-token")
                        .header("alg", "RS256")
                        .subject("admin-integration-sub")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .claim("realm_access", Map.of("roles", List.of("ROLE_USER", "ROLE_ADMIN")))
                        .build()
        );
        springDataJobPostingRepository.deleteAll();
        amqpAdmin.initialize();
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_INGESTED, false);
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ, false);

        when(documentStoragePort.store(anyString(), any(byte[].class), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Simulate Redis cache miss so PostgreSQL deduplication + UNIQUE(fingerprint) fallback is exercised
        when(stringRedisTemplate.hasKey(anyString())).thenReturn(false);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void shouldPersistJobsIgnoreDuplicatesAndPublishEventsToRabbitMq() {
        // Verify RabbitMQ topology is declared
        QueueInformation mainQueueInfo = amqpAdmin.getQueueInfo(RabbitMqTopology.QUEUE_JOBS_INGESTED);
        QueueInformation dlqInfo = amqpAdmin.getQueueInfo(RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ);
        assertThat(mainQueueInfo).isNotNull();
        assertThat(dlqInfo).isNotNull();

        // 1. First ingestion run persists both jobs and publishes 2 JobIngestedEvent messages
        IngestionSummary firstRun = ingestJobsUseCase.execute("stub-test-source");

        assertThat(firstRun.totalFetched()).isEqualTo(2);
        assertThat(firstRun.totalIngested()).isEqualTo(2);
        assertThat(firstRun.totalDuplicatesSkipped()).isZero();
        assertThat(firstRun.totalFailed()).isZero();
        assertThat(springDataJobPostingRepository.count()).isEqualTo(2);

        JobFingerprint brFingerprint = JobFingerprint.generate(
                "stub-test-source", "FinTech Brasil", "Dev Java Pleno", "br-001"
        );
        JobPosting persistedBr = jobPostingRepository.findByFingerprint(brFingerprint).orElseThrow();
        assertThat(persistedBr.getMarket()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(persistedBr.getSalaryRange()).isNotNull();
        assertThat(persistedBr.getSalaryRange().min()).isEqualByComparingTo("11000.00");
        assertThat(persistedBr.getSalaryRange().currency()).isEqualTo(Currency.BRL);
        assertThat(persistedBr.getRawSnapshotKey())
                .startsWith("snapshots/national_br/")
                .endsWith("/" + brFingerprint.value() + ".json");
        assertThat(persistedBr.getTags()).contains("java", "spring boot", "clt");

        // Verify messages delivered to jobs.ingested.q
        JobIngestedMessage firstMessage = rabbitTemplate.receiveAndConvert(
                RabbitMqTopology.QUEUE_JOBS_INGESTED,
                5_000L,
                new ParameterizedTypeReference<>() {}
        );
        JobIngestedMessage secondMessage = rabbitTemplate.receiveAndConvert(
                RabbitMqTopology.QUEUE_JOBS_INGESTED,
                5_000L,
                new ParameterizedTypeReference<>() {}
        );

        assertThat(firstMessage).isNotNull();
        assertThat(secondMessage).isNotNull();
        assertThat(List.of(firstMessage.market(), secondMessage.market()))
                .containsExactlyInAnyOrder("NATIONAL_BR", "INTERNATIONAL");
        assertThat(firstMessage.correlationId()).isEqualTo(firstRun.correlationId());

        // 2. Second ingestion run must be idempotent: skip duplicates, keep 2 DB rows, publish 0 new messages
        IngestionSummary secondRun = ingestJobsUseCase.execute("stub-test-source");

        assertThat(secondRun.totalFetched()).isEqualTo(2);
        assertThat(secondRun.totalIngested()).isZero();
        assertThat(secondRun.totalDuplicatesSkipped()).isEqualTo(2);
        assertThat(springDataJobPostingRepository.count()).isEqualTo(2);

        Object unexpectedMessage = rabbitTemplate.receiveAndConvert(RabbitMqTopology.QUEUE_JOBS_INGESTED, 500L);
        assertThat(unexpectedMessage).isNull();

        // 3. Direct DB UNIQUE(fingerprint) constraint must translate to DuplicateJobPostingException
        JobPosting duplicateDirect = JobPosting.ingest(
                brFingerprint,
                "stub-test-source",
                "br-001",
                "Dev Java Pleno",
                "FinTech Brasil",
                "Remoto",
                "Duplicate direct insert test",
                "https://example.com/jobs/br-001",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.MID,
                null,
                Set.of("java"),
                Instant.now(),
                Instant.now()
        );
        assertThatThrownBy(() -> jobPostingRepository.save(duplicateDirect))
                .isInstanceOf(DuplicateJobPostingException.class);
    }

    @Test
    void shouldExposeAdminTriggerEndpointReturningSummary() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-test-token");
        ResponseEntity<IngestionTriggerResponse> response = restTemplate.postForEntity(
                "/api/v1/admin/ingestion/trigger?source=stub-test-source",
                new HttpEntity<>(headers),
                IngestionTriggerResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().totalFetched()).isEqualTo(2);
        assertThat(response.getBody().totalIngested()).isEqualTo(2);
        assertThat(response.getBody().sources()).hasSize(1);
    }

    @TestConfiguration
    static class StubJobSourceConfig {

        @Bean
        JobSourceClient stubTestSourceClient() {
            return new JobSourceClient() {
                @Override
                public String sourceName() {
                    return "stub-test-source";
                }

                @Override
                public JobMarket supportedMarket() {
                    return JobMarket.NATIONAL_BR;
                }

                @Override
                public List<RawJobListing> fetchJobs() {
                    Instant recent = Instant.now().minus(Duration.ofDays(1));
                    return List.of(
                            new RawJobListing(
                                    "stub-test-source",
                                    "br-001",
                                    "Dev Java Pleno",
                                    "FinTech Brasil",
                                    "Remoto",
                                    "Java 21, Spring Boot, PostgreSQL, RabbitMQ",
                                    "https://example.com/jobs/br-001",
                                    JobMarket.NATIONAL_BR,
                                    WorkModel.REMOTE,
                                    ContractType.CLT,
                                    EnglishRequirement.NONE_PT_BR,
                                    SeniorityLevel.MID,
                                    SalaryRange.of(new BigDecimal("11000"), new BigDecimal("15000"), Currency.BRL),
                                    Set.of("Java", "Spring Boot", "CLT"),
                                    recent,
                                    "{\"id\":\"br-001\",\"market\":\"NATIONAL_BR\"}"
                            ),
                            new RawJobListing(
                                    "stub-test-source",
                                    "intl-001",
                                    "Senior Backend Engineer",
                                    "CloudScale Global",
                                    "Remote - LATAM",
                                    "Distributed systems with Java, AWS, Docker",
                                    "https://example.com/jobs/intl-001",
                                    JobMarket.INTERNATIONAL,
                                    WorkModel.REMOTE,
                                    ContractType.CONTRACTOR_B2B,
                                    EnglishRequirement.B2,
                                    SeniorityLevel.SENIOR,
                                    SalaryRange.of(new BigDecimal("95000"), new BigDecimal("125000"), Currency.USD),
                                    Set.of("Java", "AWS", "Docker"),
                                    recent,
                                    "{\"id\":\"intl-001\",\"market\":\"INTERNATIONAL\"}"
                            )
                    );
                }
            };
        }
    }
}
