package com.careerradar.integration;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.event.JobIngestedEvent;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.domain.port.out.AiJobAnalyzerPort;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.DocumentStoragePort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.infrastructure.adapter.out.ai.AiTransientException;
import com.careerradar.infrastructure.adapter.out.messaging.HighMatchFoundMessage;
import com.careerradar.infrastructure.adapter.out.messaging.JobIngestedMessage;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataCandidateProfileRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataJobPostingRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataMatchEvaluationRepository;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@TestPropertySource(properties = {
        "careerradar.ingestion.scheduler.cron=-",
        "careerradar.ingestion.reconciliation.cron=-",
        "careerradar.matching.consumer.enabled=true",
        "careerradar.alerts.consumer.enabled=false",
        "careerradar.matching.consumer.retry.max-attempts=3",
        "careerradar.matching.consumer.retry.initial-interval-ms=50",
        "careerradar.matching.consumer.retry.multiplier=1.5",
        "careerradar.matching.consumer.retry.max-interval-ms=200",
        "careerradar.ingestion.sources.github-br.enabled=false",
        "careerradar.ingestion.sources.adzuna.enabled=false",
        "careerradar.ingestion.sources.remotive.enabled=false",
        "careerradar.ingestion.sources.greenhouse.enabled=false"
})
class JobMatchingWorkerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitMq = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    @Autowired
    private JobPostingRepository jobPostingRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private MatchEvaluationRepository matchEvaluationRepository;

    @Autowired
    private SpringDataMatchEvaluationRepository springDataMatchEvaluationRepository;

    @Autowired
    private SpringDataJobPostingRepository springDataJobPostingRepository;

    @Autowired
    private SpringDataCandidateProfileRepository springDataCandidateProfileRepository;

    @Autowired
    private JobEventPublisher jobEventPublisher;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @MockitoBean
    private AiJobAnalyzerPort aiJobAnalyzerPort;

    @MockitoBean
    private DocumentStoragePort documentStoragePort;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private CandidateProfile candidateProfile;

    @BeforeEach
    void setUp() {
        reset(aiJobAnalyzerPort);
        springDataMatchEvaluationRepository.deleteAll();
        springDataJobPostingRepository.deleteAll();
        springDataCandidateProfileRepository.deleteAll();

        amqpAdmin.initialize();
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_INGESTED, false);
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ, false);
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_MATCHED, false);
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_MATCHED_DLQ, false);

        candidateProfile = candidateProfileRepository.save(CandidateProfile.create(
                "keycloak-sub-worker-test",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java & TypeScript Engineer",
                SeniorityLevel.SENIOR,
                6,
                "São Paulo, SP",
                Set.of("java", "spring boot", "typescript", "react", "postgresql", "rabbitmq", "aws", "docker"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.PJ, ContractType.CONTRACTOR_B2B, ContractType.EOR),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID),
                EnglishRequirement.B2,
                new BigDecimal("14000.00"),
                new BigDecimal("5500.00"),
                75,
                Instant.now()
        ));
    }

    @Test
    void shouldConsumeJobIngestedPersistEvaluationUpdateJobStatusAndPublishHighMatchToMatchedQueue() throws Exception {
        JobPosting job = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("remotive", "CloudScale", "Senior Java AWS Engineer", "intl-high-1"),
                "remotive",
                "intl-high-1",
                "Senior Java AWS Engineer",
                "CloudScale",
                "Remote - LATAM",
                "Remote LATAM B2B contractor role. Stack: Java 21, Spring Boot, PostgreSQL, RabbitMQ, AWS, Docker. B2 English.",
                "https://example.com/jobs/intl-high-1",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot", "aws", "docker"),
                Instant.now(),
                Instant.now()
        ));

        when(aiJobAnalyzerPort.analyze(any(JobPosting.class), any(CandidateProfile.class)))
                .thenReturn(new AiJobAnalysisResult(
                        JobMarket.INTERNATIONAL,
                        WorkModel.REMOTE,
                        ContractType.CONTRACTOR_B2B,
                        EnglishRequirement.B2,
                        SalaryRange.of(new BigDecimal("6500"), new BigDecimal("8500"), Currency.USD),
                        MatchScore.of(90),
                        MatchScore.of(84),
                        MatchScore.of(85),
                        MatchScore.of(95),
                        List.of("java", "spring boot", "postgresql", "rabbitmq", "aws", "docker"),
                        List.of("kubernetes"),
                        List.of(),
                        List.of("Emphasize AWS cloud architecture and RabbitMQ resilience in English."),
                        "High international LATAM fit.",
                        "gemini-helium"
                ));

        String correlationId = "corr-int-high-match";
        jobEventPublisher.publishJobIngested(new JobIngestedEvent(
                job.getId(),
                job.getFingerprint(),
                job.getMarket(),
                job.getSource(),
                Instant.now(),
                correlationId
        ));

        awaitCondition(Duration.ofSeconds(10), () ->
                jobPostingRepository.findById(job.getId())
                        .map(saved -> saved.getStatus() == JobStatus.EVALUATED)
                        .orElse(false)
        );

        JobPosting updatedJob = jobPostingRepository.findById(job.getId()).orElseThrow();
        assertThat(updatedJob.getStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(updatedJob.getSalaryRange()).isNotNull();
        assertThat(updatedJob.getSalaryRange().min()).isEqualByComparingTo("6500.00");
        assertThat(updatedJob.getSalaryRange().currency()).isEqualTo(Currency.USD);

        Optional<MatchEvaluation> savedEvalOpt = matchEvaluationRepository
                .findByJobPostingIdAndCandidateProfileId(job.getId(), candidateProfile.getId());
        assertThat(savedEvalOpt).isPresent();
        MatchEvaluation savedEval = savedEvalOpt.get();
        // 90*0.45 + 84*0.25 + 85*0.20 + 95*0.10 = 40.5 + 21.0 + 17.0 + 9.5 = 88.0 -> 88
        assertThat(savedEval.getTotalScore().value()).isEqualTo(88);
        assertThat(savedEval.getAiModelUsed()).isEqualTo("gemini-helium");
        assertThat(savedEval.getTailoringSuggestions()).hasSize(1);

        HighMatchFoundMessage highMatchMsg = rabbitTemplate.receiveAndConvert(
                RabbitMqTopology.QUEUE_JOBS_MATCHED,
                5_000L,
                new ParameterizedTypeReference<>() {}
        );
        assertThat(highMatchMsg).isNotNull();
        assertThat(highMatchMsg.jobPostingId()).isEqualTo(job.getId());
        assertThat(highMatchMsg.candidateProfileId()).isEqualTo(candidateProfile.getId());
        assertThat(highMatchMsg.totalScore()).isEqualTo(88);
        assertThat(highMatchMsg.market()).isEqualTo("INTERNATIONAL");
        assertThat(highMatchMsg.correlationId()).isEqualTo(correlationId);

        Object dlqMsg = rabbitTemplate.receiveAndConvert(RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ, 300L);
        assertThat(dlqMsg).isNull();
    }

    @Test
    void shouldMarkUsOnlyJobRejectedPrefilterWithoutCallingAi() throws Exception {
        JobPosting usOnlyJob = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("greenhouse", "USDefense", "Java Staff Engineer", "us-only-worker"),
                "greenhouse",
                "us-only-worker",
                "Java Staff Engineer",
                "USDefense",
                "Remote - US",
                "US-only role. Active security clearance required. Java, Spring Boot, AWS, Docker.",
                "https://example.com/jobs/us-only-worker",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.UNKNOWN,
                EnglishRequirement.C1_FLUENT,
                SeniorityLevel.STAFF,
                null,
                Set.of("java", "spring boot", "aws"),
                Instant.now(),
                Instant.now()
        ));

        jobEventPublisher.publishJobIngested(new JobIngestedEvent(
                usOnlyJob.getId(),
                usOnlyJob.getFingerprint(),
                usOnlyJob.getMarket(),
                usOnlyJob.getSource(),
                Instant.now(),
                "corr-prefilter-reject"
        ));

        awaitCondition(Duration.ofSeconds(10), () ->
                jobPostingRepository.findById(usOnlyJob.getId())
                        .map(saved -> saved.getStatus() == JobStatus.REJECTED_PREFILTER)
                        .orElse(false)
        );

        assertThat(springDataMatchEvaluationRepository.count()).isZero();
        verifyNoInteractions(aiJobAnalyzerPort);

        Object matchedMsg = rabbitTemplate.receiveAndConvert(RabbitMqTopology.QUEUE_JOBS_MATCHED, 300L);
        assertThat(matchedMsg).isNull();
    }

    @Test
    void shouldRetryTransientAiErrorsAndRouteToDlqWhenRetriesExhaustedOrIrrecoverable() throws Exception {
        // 1. Irrecoverable error (non-existent jobPostingId -> EntityNotFoundException) -> straight to DLQ
        UUID missingJobId = UUID.randomUUID();
        jobEventPublisher.publishJobIngested(new JobIngestedEvent(
                missingJobId,
                JobFingerprint.generate("github-br", "Ghost", "Missing", "missing-1"),
                JobMarket.NATIONAL_BR,
                "github-br",
                Instant.now(),
                "corr-missing-job"
        ));

        JobIngestedMessage irrecoverableDlq = rabbitTemplate.receiveAndConvert(
                RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ,
                5_000L,
                new ParameterizedTypeReference<>() {}
        );
        assertThat(irrecoverableDlq).isNotNull();
        assertThat(irrecoverableDlq.jobPostingId()).isEqualTo(missingJobId);

        // 2. Persistent transient AI failure -> retries 3 times then lands in DLQ
        JobPosting failingJob = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech BR", "Dev Java Pleno", "br-transient-fail"),
                "github-br",
                "br-transient-fail",
                "Dev Java Pleno",
                "FinTech BR",
                "Remoto - Brasil",
                "Java 21, Spring Boot, PostgreSQL, RabbitMQ, Docker.",
                "https://example.com/jobs/br-transient-fail",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.MID,
                null,
                Set.of("java", "spring boot", "postgresql"),
                Instant.now(),
                Instant.now()
        ));

        AtomicInteger attempts = new AtomicInteger(0);
        when(aiJobAnalyzerPort.analyze(any(JobPosting.class), any(CandidateProfile.class)))
                .thenAnswer(inv -> {
                    attempts.incrementAndGet();
                    throw new AiTransientException("Simulated Gemini 503 outage");
                });

        jobEventPublisher.publishJobIngested(new JobIngestedEvent(
                failingJob.getId(),
                failingJob.getFingerprint(),
                failingJob.getMarket(),
                failingJob.getSource(),
                Instant.now(),
                "corr-transient-dlq"
        ));

        JobIngestedMessage exhaustedDlq = rabbitTemplate.receiveAndConvert(
                RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ,
                5_000L,
                new ParameterizedTypeReference<>() {}
        );
        assertThat(exhaustedDlq).isNotNull();
        assertThat(exhaustedDlq.jobPostingId()).isEqualTo(failingJob.getId());
        assertThat(attempts.get()).isEqualTo(3);
        verify(aiJobAnalyzerPort, org.mockito.Mockito.times(3)).analyze(any(), any());
    }

    private static void awaitCondition(Duration timeout, BooleanSupplier condition) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadlineNanos) {
            if (condition.getAsBoolean()) {
                return;
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        assertThat(condition.getAsBoolean())
                .as("Condition was not satisfied within %s", timeout)
                .isTrue();
    }
}
