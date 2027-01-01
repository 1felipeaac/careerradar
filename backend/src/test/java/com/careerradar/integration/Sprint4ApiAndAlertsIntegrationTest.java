package com.careerradar.integration;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.event.HighMatchFoundEvent;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.DocumentStoragePort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataApplicationTrackerRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataCandidateProfileRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataJobPostingRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataMatchEvaluationRepository;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@AutoConfigureObservability
@Testcontainers
@TestPropertySource(properties = {
        "management.health.redis.enabled=false",
        "careerradar.ingestion.scheduler.cron=-",
        "careerradar.ingestion.reconciliation.cron=-",
        "careerradar.matching.consumer.enabled=false",
        "careerradar.alerts.consumer.enabled=true",
        "careerradar.alerts.consumer.retry.max-attempts=2",
        "careerradar.alerts.consumer.retry.initial-interval-ms=50",
        "careerradar.ingestion.sources.github-br.enabled=false",
        "careerradar.ingestion.sources.adzuna.enabled=false",
        "careerradar.ingestion.sources.remotive.enabled=false",
        "careerradar.ingestion.sources.greenhouse.enabled=false"
})
class Sprint4ApiAndAlertsIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitMq = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private JobPostingRepository jobPostingRepository;

    @Autowired
    private MatchEvaluationRepository matchEvaluationRepository;

    @Autowired
    private JobEventPublisher jobEventPublisher;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private SpringDataApplicationTrackerRepository applicationTrackerJpaRepo;

    @Autowired
    private SpringDataMatchEvaluationRepository matchEvaluationJpaRepo;

    @Autowired
    private SpringDataJobPostingRepository jobPostingJpaRepo;

    @Autowired
    private SpringDataCandidateProfileRepository candidateProfileJpaRepo;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private DocumentStoragePort documentStoragePort;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private AlertNotificationPort alertNotificationPort;

    @BeforeEach
    void setUp() {
        reset(alertNotificationPort, documentStoragePort);
        applicationTrackerJpaRepo.deleteAll();
        matchEvaluationJpaRepo.deleteAll();
        jobPostingJpaRepo.deleteAll();
        candidateProfileJpaRepo.deleteAll();

        amqpAdmin.initialize();
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_MATCHED, false);
        amqpAdmin.purgeQueue(RabbitMqTopology.QUEUE_JOBS_MATCHED_DLQ, false);

        when(jwtDecoder.decode("user-a-jwt")).thenReturn(buildJwt("sub-user-a", List.of("ROLE_USER")));
        when(jwtDecoder.decode("user-b-jwt")).thenReturn(buildJwt("sub-user-b", List.of("ROLE_USER")));
        when(jwtDecoder.decode("admin-jwt")).thenReturn(buildJwt("sub-admin", List.of("ROLE_USER", "ROLE_ADMIN")));

        when(documentStoragePort.store(anyString(), any(byte[].class), anyString()))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void shouldExposePublicSwaggerUiOpenApiAndHealthWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/profile")))
                .andExpect(content().string(containsString("/api/v1/profile/resume")))
                .andExpect(content().string(containsString("/api/v1/jobs")))
                .andExpect(content().string(containsString("/api/v1/jobs/{id}")))
                .andExpect(content().string(containsString("/api/v1/applications")))
                .andExpect(content().string(containsString("/api/v1/applications/{id}")))
                .andExpect(content().string(containsString("/api/v1/metrics/summary")))
                .andExpect(content().string(containsString("/api/v1/admin/ingestion/trigger")));

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/swagger-ui/index.html")));

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"));

        mockMvc.perform(get("/actuator/prometheus")
                        .header("X-Correlation-Id", "corr-prom-scrape-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-prom-scrape-1"))
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
    }

    @Test
    void shouldRunEndToEndProfileJobsKanbanIdorMetricsAndResumeUploadFlow() throws Exception {
        // 1. User A upserts profile via PUT /api/v1/profile
        String profilePayload = """
                {
                  "fullName": "Felipe Silva",
                  "email": "felipe@careerradar.dev",
                  "headline": "Senior Java & React Engineer",
                  "seniorityLevel": "SENIOR",
                  "yearsOfExperience": 7,
                  "location": "São Paulo, SP",
                  "skills": ["java", "spring boot", "postgresql", "aws"],
                  "targetMarkets": ["NATIONAL_BR", "INTERNATIONAL"],
                  "acceptedContracts": ["CLT", "PJ", "CONTRACTOR_B2B"],
                  "acceptedWorkModels": ["REMOTE", "HYBRID"],
                  "currentEnglishLevel": "B2",
                  "minSalaryBrl": 14000.00,
                  "minSalaryUsd": 6000.00,
                  "matchAlertThreshold": 75
                }
                """;
        MvcResult putResult = mockMvc.perform(put("/api/v1/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profilePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Felipe Silva"))
                .andReturn();
        UUID userAProfileId = UUID.fromString(
                objectMapper.readTree(putResult.getResponse().getContentAsString()).get("id").asText()
        );

        // 2. Upload non-PDF fails with 400 ProblemDetail; valid PDF succeeds
        MockMultipartFile nonPdf = new MockMultipartFile(
                "file", "fake.pdf", MediaType.APPLICATION_PDF_VALUE, "NOT A PDF".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/profile/resume")
                        .file(nonPdf)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DOMAIN_VALUE"));

        byte[] validPdf = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile validPdfFile = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, validPdf
        );
        mockMvc.perform(multipart("/api/v1/profile/resume")
                        .file(validPdfFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeS3Key", startsWith("resumes/" + userAProfileId)));

        // 3. Seed BR & International jobs + MatchEvaluations for User A
        Instant t1 = Instant.parse("2026-03-20T10:00:00Z");
        Instant t2 = Instant.parse("2026-03-25T10:00:00Z");
        JobPosting brJob = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech BR", "Dev Java Senior", "br-1"),
                "github-br", "br-1", "Dev Java Senior", "FinTech BR", "Remoto - Brasil",
                "Java 21, Spring Boot, PostgreSQL", "https://example.com/br-1",
                JobMarket.NATIONAL_BR, WorkModel.REMOTE, ContractType.CLT, EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR, SalaryRange.of(new BigDecimal("15000"), new BigDecimal("19000"), Currency.BRL),
                Set.of("java", "spring boot", "clt"), t1, t1
        ));
        JobPosting intlJob = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("remotive", "CloudScale Global", "Staff Backend Engineer", "intl-1"),
                "remotive", "intl-1", "Staff Backend Engineer", "CloudScale Global", "Remote - LATAM",
                "Java, Spring Boot, AWS, Kubernetes", "https://example.com/intl-1",
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B, EnglishRequirement.B2,
                SeniorityLevel.STAFF, SalaryRange.of(new BigDecimal("7000"), new BigDecimal("9500"), Currency.USD),
                Set.of("java", "aws", "kubernetes"), t2, t2
        ));

        matchEvaluationRepository.save(MatchEvaluation.create(
                brJob.getId(), userAProfileId,
                MatchScore.of(78), MatchScore.of(80), MatchScore.of(75), MatchScore.of(78), null,
                List.of("java", "spring boot"), List.of("kafka"), List.of(), List.of("Destacar Java 21"),
                "Bom fit BR", "gemini-helium", t1
        ));
        matchEvaluationRepository.save(MatchEvaluation.create(
                intlJob.getId(), userAProfileId,
                MatchScore.of(92), MatchScore.of(94), MatchScore.of(90), MatchScore.of(90), MatchScore.of(95),
                List.of("java", "aws"), List.of("kubernetes", "kafka"), List.of(), List.of("Highlight AWS scale"),
                "Excellent global fit", "gemini-helium", t2
        ));

        // 4. Query /api/v1/jobs with filters & sorting
        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt")
                        .param("market", "INTERNATIONAL")
                        .param("minScore", "85")
                        .param("skill", "aws")
                        .param("sort", "totalScore,desc")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(intlJob.getId().toString()))
                .andExpect(jsonPath("$.content[0].totalScore").value(92));

        // User B querying with minScore=85 sees 0 jobs (User A's match evaluation is NOT leaked!)
        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-b-jwt")
                        .param("minScore", "85"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 5. Job detail breakdown
        mockMvc.perform(get("/api/v1/jobs/{id}", intlJob.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchEvaluation.totalScore").value(92))
                .andExpect(jsonPath("$.matchEvaluation.englishViabilityScore").value(95));

        // 6. User A creates application, moves it, and User B gets 403 Forbidden (IDOR) trying to PATCH it
        MvcResult createAppResult = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobPostingId": "%s",
                                  "notes": "Saved for weekend review"
                                }
                                """.formatted(intlJob.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdApp = objectMapper.readTree(createAppResult.getResponse().getContentAsString());
        UUID appId = UUID.fromString(createdApp.get("id").asText());

        mockMvc.perform(patch("/api/v1/applications/{id}", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "APPLIED",
                                  "notes": "Submitted tailored EN resume"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedAt").isNotEmpty());

        mockMvc.perform(patch("/api/v1/applications/{id}", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-b-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "REJECTED"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED_ACCESS"));

        // 7. Metrics summary returns accurate counts for User A
        mockMvc.perform(get("/api/v1/metrics/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marketTotals.nationalBr").value(1))
                .andExpect(jsonPath("$.marketTotals.international").value(1))
                .andExpect(jsonPath("$.kanbanFunnel.APPLIED").value(1))
                .andExpect(jsonPath("$.topMissingSkills[0].skill").value("kafka"))
                .andExpect(jsonPath("$.topMissingSkills[0].count").value(2));

        // 8. Archiving a closed/expired job hides it from default /api/v1/jobs and active marketTotals,
        //    while remaining queryable with includeArchived=true
        brJob.archive(t2.plusSeconds(60));
        jobPostingRepository.save(brJob);

        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(intlJob.getId().toString()));

        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt")
                        .param("includeArchived", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/metrics/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marketTotals.nationalBr").value(0))
                .andExpect(jsonPath("$.marketTotals.international").value(1))
                .andExpect(jsonPath("$.marketTotals.total").value(1));
    }

    @Test
    void shouldConsumeHighMatchFoundQueueDeliverAlertAndMarkEvaluationAlertSent() throws Exception {
        Instant now = Instant.now();
        CandidateProfile profile = candidateProfileRepository.save(CandidateProfile.create(
                "sub-alert-test", "Felipe Silva", "felipe@careerradar.dev", "Engineer",
                SeniorityLevel.SENIOR, 6, "SP", Set.of("java"),
                Set.of(JobMarket.INTERNATIONAL), Set.of(ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B2,
                null, new BigDecimal("6000.00"), 75, now
        ));
        JobPosting job = jobPostingRepository.save(JobPosting.ingest(
                JobFingerprint.generate("remotive", "AlertCo", "Principal Java Dev", "alert-1"),
                "remotive", "alert-1", "Principal Java Dev", "AlertCo", "Remote",
                "Java 21 distributed systems", "https://example.com/alert-1",
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2, SeniorityLevel.PRINCIPAL,
                SalaryRange.of(new BigDecimal("8000"), new BigDecimal("10000"), Currency.USD),
                Set.of("java"), now, now
        ));
        MatchEvaluation evaluation = matchEvaluationRepository.save(MatchEvaluation.create(
                job.getId(), profile.getId(),
                MatchScore.of(93), MatchScore.of(95), MatchScore.of(90), MatchScore.of(92), MatchScore.of(95),
                List.of("java"), List.of(), List.of(), List.of(), "Top match", "gemini-helium", now
        ));

        jobEventPublisher.publishHighMatchFound(new HighMatchFoundEvent(
                evaluation.getId(),
                job.getId(),
                profile.getId(),
                JobMarket.INTERNATIONAL,
                MatchScore.of(93),
                now,
                "corr-alert-e2e"
        ));

        awaitCondition(Duration.ofSeconds(10), () ->
                matchEvaluationRepository.findById(evaluation.getId())
                        .map(MatchEvaluation::isAlertSent)
                        .orElse(false)
        );

        verify(alertNotificationPort).sendHighMatchAlert(any(JobPosting.class), any(MatchEvaluation.class), any(CandidateProfile.class));
    }

    private static Jwt buildJwt(String subject, List<String> roles) {
        return Jwt.withTokenValue("token-" + subject)
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .claim("realm_access", Map.of("roles", roles))
                .build();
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
