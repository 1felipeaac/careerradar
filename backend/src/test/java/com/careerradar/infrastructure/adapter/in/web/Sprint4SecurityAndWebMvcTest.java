package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.ApplicationWithJob;
import com.careerradar.application.dto.BatchEvaluationSummary;
import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.ManualEvaluationResult;
import com.careerradar.application.dto.MetricsSummary;
import com.careerradar.application.dto.ResumeUploadResult;
import com.careerradar.application.dto.SourceIngestionResult;
import com.careerradar.application.usecase.EvaluateJobMatchUseCase;
import com.careerradar.application.usecase.GetMetricsSummaryUseCase;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.application.usecase.ManageApplicationsUseCase;
import com.careerradar.application.usecase.ManageCandidateProfileUseCase;
import com.careerradar.application.usecase.QueryJobsUseCase;
import com.careerradar.application.usecase.ReconcileExpiredJobsUseCase;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobSortField;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.SortDirection;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobSearchCriteria;
import com.careerradar.domain.port.out.JobWithMatch;
import com.careerradar.domain.port.out.PageResult;
import com.careerradar.infrastructure.adapter.out.ai.AiTransientException;
import com.careerradar.infrastructure.config.SecurityConfig;
import com.careerradar.infrastructure.config.SecurityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ProfileController.class,
        JobController.class,
        ApplicationController.class,
        MetricsController.class,
        AdminIngestionController.class
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, Sprint4SecurityAndWebMvcTest.PropertiesConfig.class})
@TestPropertySource(properties = {
        "careerradar.security.cors.allowed-origins=http://localhost:5173,https://app.careerradar.dev"
})
class Sprint4SecurityAndWebMvcTest {

    private static final Instant NOW = Instant.parse("2026-04-01T15:00:00Z");

    @TestConfiguration
    @EnableConfigurationProperties(SecurityProperties.class)
    static class PropertiesConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ManageCandidateProfileUseCase manageCandidateProfileUseCase;

    @MockitoBean
    private QueryJobsUseCase queryJobsUseCase;

    @MockitoBean
    private EvaluateJobMatchUseCase evaluateJobMatchUseCase;

    @MockitoBean
    private ManageApplicationsUseCase manageApplicationsUseCase;

    @MockitoBean
    private GetMetricsSummaryUseCase getMetricsSummaryUseCase;

    @MockitoBean
    private IngestJobsUseCase ingestJobsUseCase;

    @MockitoBean
    private ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase;

    @BeforeEach
    void setUpJwtDecoder() {
        when(jwtDecoder.decode("user-a-token")).thenReturn(buildKeycloakJwt("user-a-sub", List.of("ROLE_USER")));
        when(jwtDecoder.decode("user-b-token")).thenReturn(buildKeycloakJwt("user-b-sub", List.of("user")));
        when(jwtDecoder.decode("admin-token")).thenReturn(buildKeycloakJwt("admin-sub", List.of("ROLE_USER", "ROLE_ADMIN")));
    }

    @Test
    void shouldReturn401ProblemDetailForUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/v1/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/jobs"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/applications"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/metrics/summary"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/ingestion/trigger"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/jobs/evaluate"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/jobs/{id}/evaluate", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturn403ProblemDetailWhenRoleUserAccessesAdminEndpoint() throws Exception {
        mockMvc.perform(post("/api/v1/admin/ingestion/trigger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        verifyNoInteractions(ingestJobsUseCase);
    }

    @Test
    void shouldAllowRoleAdminOnAdminIngestionEndpoint() throws Exception {
        IngestionSummary summary = new IngestionSummary(
                "corr-admin",
                NOW,
                NOW.plusSeconds(1),
                5, 3, 2, 0, 0,
                List.of(new SourceIngestionResult("remotive", JobMarket.INTERNATIONAL, 5, 3, 2, 0, 0, null))
        );
        when(ingestJobsUseCase.execute(null)).thenReturn(summary);

        mockMvc.perform(post("/api/v1/admin/ingestion/trigger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correlationId").value("corr-admin"))
                .andExpect(jsonPath("$.totalIngested").value(3));
    }

    @Test
    void shouldHandleCorsPreflightFromConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/jobs")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    @Test
    void shouldEnforceIdorProtectionOnApplicationPatchReturning403ProblemDetail() throws Exception {
        UUID userBApplicationId = UUID.randomUUID();
        when(manageApplicationsUseCase.updateApplication(
                eq("user-a-sub"),
                eq(userBApplicationId),
                eq(ApplicationStatus.INTERVIEW),
                eq("Trying to hijack another user's application")
        )).thenThrow(new UnauthorizedAccessException("ApplicationTracker"));

        mockMvc.perform(patch("/api/v1/applications/{id}", userBApplicationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "INTERVIEW",
                                  "notes": "Trying to hijack another user's application"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED_ACCESS"));
    }

    @Test
    void shouldReturn400ProblemDetailOnInvalidProfileDto() throws Exception {
        mockMvc.perform(put("/api/v1/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "not-an-email",
                                  "seniorityLevel": "SENIOR",
                                  "yearsOfExperience": -2,
                                  "skills": ["java"],
                                  "targetMarkets": [],
                                  "acceptedContracts": ["CLT"],
                                  "acceptedWorkModels": ["REMOTE"],
                                  "currentEnglishLevel": "B2",
                                  "minSalaryBrl": -100.00,
                                  "matchAlertThreshold": 150
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors", hasItem(containsString("fullName"))))
                .andExpect(jsonPath("$.errors", hasItem(containsString("email"))))
                .andExpect(jsonPath("$.errors", hasItem(containsString("targetMarkets"))))
                .andExpect(jsonPath("$.errors", hasItem(containsString("minSalaryBrl"))));

        verifyNoInteractions(manageCandidateProfileUseCase);
    }

    @Test
    void shouldReturn400ProblemDetailWhenApplicationCreateMissingJobId() throws Exception {
        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "notes": "Missing jobPostingId"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors", hasItem(containsString("jobPostingId"))));
    }

    @Test
    void shouldRejectNonPdfResumeUploadWith400ProblemDetail() throws Exception {
        byte[] fakePdfBytes = "Not a real PDF file".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile nonPdfFile = new MockMultipartFile(
                "file",
                "malicious.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                fakePdfBytes
        );

        when(manageCandidateProfileUseCase.uploadResume(eq("user-a-sub"), eq("malicious.pdf"), eq(fakePdfBytes)))
                .thenThrow(new InvalidDomainValueException(
                        "Invalid file format: file must be a valid PDF starting with %PDF- magic bytes"
                ));

        mockMvc.perform(multipart("/api/v1/profile/resume")
                        .file(nonPdfFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DOMAIN_VALUE"))
                .andExpect(jsonPath("$.detail", containsString("%PDF-")));
    }

    @Test
    void shouldRejectOversizedResumeAbove5MbWith400ProblemDetail() throws Exception {
        byte[] oversized = new byte[(int) ManageCandidateProfileUseCase.MAX_RESUME_SIZE_BYTES + 10];
        oversized[0] = '%';
        oversized[1] = 'P';
        oversized[2] = 'D';
        oversized[3] = 'F';
        oversized[4] = '-';

        MockMultipartFile largePdf = new MockMultipartFile(
                "file",
                "oversized.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                oversized
        );

        mockMvc.perform(multipart("/api/v1/profile/resume")
                        .file(largePdf)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail", containsString("5MB")));

        verifyNoInteractions(manageCandidateProfileUseCase);
    }

    @Test
    void shouldAcceptValidPdfResumeUpload() throws Exception {
        byte[] validPdf = "%PDF-1.7\n%valid".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "cv-felipe.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                validPdf
        );

        when(manageCandidateProfileUseCase.uploadResume(eq("user-a-sub"), eq("cv-felipe.pdf"), eq(validPdf)))
                .thenReturn(new ResumeUploadResult(
                        "resumes/123/resume-1.pdf",
                        "cv-felipe.pdf",
                        validPdf.length,
                        MediaType.APPLICATION_PDF_VALUE,
                        NOW
                ));

        mockMvc.perform(multipart("/api/v1/profile/resume")
                        .file(pdfFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeS3Key").value("resumes/123/resume-1.pdf"))
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(validPdf.length));
    }

    @Test
    void shouldForwardJobSearchFiltersAndSortingScopedToJwtSub() throws Exception {
        JobPosting job = sampleJob();
        MatchEvaluation evaluation = MatchEvaluation.create(
                job.getId(), UUID.randomUUID(),
                MatchScore.of(89), MatchScore.of(90), MatchScore.of(85), MatchScore.of(88), MatchScore.of(95),
                List.of("java", "spring boot"), List.of("kubernetes"), List.of(), List.of("Highlight AWS"),
                "Strong fit", "gemini-helium", NOW
        );
        PageResult<JobWithMatch> page = PageResult.of(List.of(new JobWithMatch(job, evaluation, null)), 0, 10, 1);
        when(queryJobsUseCase.searchJobs(eq("user-b-sub"), any(JobSearchCriteria.class))).thenReturn(page);

        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-b-token")
                        .param("market", "INTERNATIONAL")
                        .param("workModel", "REMOTE")
                        .param("contractType", "CONTRACTOR_B2B")
                        .param("englishLevel", "B2")
                        .param("minScore", "80")
                        .param("skill", "java")
                        .param("search", "CloudScale")
                        .param("sort", "publishedAt,desc")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Senior Java Engineer"))
                .andExpect(jsonPath("$.content[0].totalScore").value(89))
                .andExpect(jsonPath("$.content[0].salaryRange.currency").value("USD"));

        ArgumentCaptor<JobSearchCriteria> captor = ArgumentCaptor.forClass(JobSearchCriteria.class);
        verify(queryJobsUseCase).searchJobs(eq("user-b-sub"), captor.capture());
        JobSearchCriteria captured = captor.getValue();
        assertThat(captured.market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(captured.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(captured.contractType()).isEqualTo(ContractType.CONTRACTOR_B2B);
        assertThat(captured.englishLevel()).isEqualTo(EnglishRequirement.B2);
        assertThat(captured.minScore()).isEqualTo(80);
        assertThat(captured.skill()).isEqualTo("java");
        assertThat(captured.search()).isEqualTo("CloudScale");
        assertThat(captured.sortBy()).isEqualTo(JobSortField.PUBLISHED_AT);
        assertThat(captured.sortDirection()).isEqualTo(SortDirection.DESC);
    }

    @Test
    void shouldReturn400ProblemDetailOnInvalidSortField() throws Exception {
        mockMvc.perform(get("/api/v1/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .param("sort", "unknownColumn,desc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DOMAIN_VALUE"));
    }

    @Test
    void shouldReturnJobDetailWithCompleteMatchEvaluationBreakdown() throws Exception {
        JobPosting job = sampleJob();
        MatchEvaluation evaluation = MatchEvaluation.create(
                job.getId(), UUID.randomUUID(),
                MatchScore.of(89), MatchScore.of(90), MatchScore.of(85), MatchScore.of(88), MatchScore.of(95),
                List.of("java", "spring boot"), List.of("kubernetes"), List.of("No equity details"),
                List.of("Emphasize distributed systems"), "Strong LATAM match", "gemini-helium", NOW
        );
        when(queryJobsUseCase.getJobDetail("user-a-sub", job.getId()))
                .thenReturn(new JobWithMatch(job, evaluation, null));

        mockMvc.perform(get("/api/v1/jobs/{id}", job.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(job.getId().toString()))
                .andExpect(jsonPath("$.matchEvaluation.totalScore").value(89))
                .andExpect(jsonPath("$.matchEvaluation.stackScore").value(90))
                .andExpect(jsonPath("$.matchEvaluation.englishViabilityScore").value(95))
                .andExpect(jsonPath("$.matchEvaluation.tailoringSuggestions[0]").value("Emphasize distributed systems"));
    }

    @Test
    void shouldManuallyEvaluateSingleJobScopedToAuthenticatedJwtSub() throws Exception {
        JobPosting job = sampleJob();
        MatchEvaluation evaluation = MatchEvaluation.create(
                job.getId(), UUID.randomUUID(),
                MatchScore.of(91), MatchScore.of(92), MatchScore.of(88), MatchScore.of(90), MatchScore.of(95),
                List.of("java", "spring boot"), List.of(), List.of(), List.of("Highlight AWS"),
                "Manual recalculation fit", "gemini-helium", NOW
        );
        ManualEvaluationResult result = new ManualEvaluationResult(
                job.getId(),
                JobStatus.EVALUATED,
                ManualEvaluationResult.Outcome.EVALUATED,
                null,
                true,
                evaluation
        );
        when(evaluateJobMatchUseCase.evaluateForCandidate("user-a-sub", job.getId(), true, true))
                .thenReturn(result);

        mockMvc.perform(post("/api/v1/jobs/{id}/evaluate", job.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .param("force", "true")
                        .param("bypassPrefilter", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobPostingId").value(job.getId().toString()))
                .andExpect(jsonPath("$.jobStatus").value("EVALUATED"))
                .andExpect(jsonPath("$.outcome").value("EVALUATED"))
                .andExpect(jsonPath("$.highMatchPublished").value(true))
                .andExpect(jsonPath("$.matchEvaluation.totalScore").value(91));
    }

    @Test
    void shouldManuallyEvaluateJobsBatchScopedToAuthenticatedJwtSub() throws Exception {
        BatchEvaluationSummary summary = new BatchEvaluationSummary("corr-batch-1", 10, 6, 2, 2, 3, 0);
        when(evaluateJobMatchUseCase.evaluateBatchForCandidate("user-b-sub", true, true, 15))
                .thenReturn(summary);

        mockMvc.perform(post("/api/v1/jobs/evaluate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-b-token")
                        .param("force", "true")
                        .param("includeRejectedPrefilter", "true")
                        .param("limit", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correlationId").value("corr-batch-1"))
                .andExpect(jsonPath("$.totalProcessed").value(10))
                .andExpect(jsonPath("$.evaluated").value(6))
                .andExpect(jsonPath("$.alreadyEvaluated").value(2))
                .andExpect(jsonPath("$.rejectedByPrefilter").value(2))
                .andExpect(jsonPath("$.highMatchesPublished").value(3))
                .andExpect(jsonPath("$.failed").value(0));
    }

    @Test
    void shouldReturn503ProblemDetailWhenAiProviderIsTemporarilyUnavailable() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(evaluateJobMatchUseCase.evaluateForCandidate("user-a-sub", jobId, true, false))
                .thenThrow(new AiTransientException("Gemini 429 rate limited"));

        mockMvc.perform(post("/api/v1/jobs/{id}/evaluate", jobId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.errorCode").value("AI_SERVICE_UNAVAILABLE"));
    }

    @Test
    void shouldReturnMetricsSummaryForAuthenticatedCandidate() throws Exception {
        MetricsSummary summary = new MetricsSummary(
                new MetricsSummary.MarketTotals(15, 9, 24),
                List.of(
                        new MetricsSummary.ScoreBucket("0-49", 2),
                        new MetricsSummary.ScoreBucket("50-69", 3),
                        new MetricsSummary.ScoreBucket("70-79", 4),
                        new MetricsSummary.ScoreBucket("80-89", 5),
                        new MetricsSummary.ScoreBucket("90-100", 1)
                ),
                Map.of(
                        ApplicationStatus.SAVED, 3L,
                        ApplicationStatus.APPLIED, 2L,
                        ApplicationStatus.INTERVIEW, 1L,
                        ApplicationStatus.OFFER, 0L,
                        ApplicationStatus.REJECTED, 1L
                ),
                List.of(new MetricsSummary.SkillCount("kubernetes", 4))
        );
        when(getMetricsSummaryUseCase.getSummary("user-a-sub")).thenReturn(summary);

        mockMvc.perform(get("/api/v1/metrics/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marketTotals.nationalBr").value(15))
                .andExpect(jsonPath("$.marketTotals.international").value(9))
                .andExpect(jsonPath("$.marketTotals.total").value(24))
                .andExpect(jsonPath("$.kanbanFunnel.INTERVIEW").value(1))
                .andExpect(jsonPath("$.topMissingSkills[0].skill").value("kubernetes"));
    }

    @Test
    void shouldCreateAndListApplicationsForAuthenticatedCandidate() throws Exception {
        JobPosting job = sampleJob();
        ApplicationTracker tracker = ApplicationTracker.saveForLater(
                UUID.randomUUID(), "user-a-sub", job.getId(), "Applying this week", NOW
        );
        when(manageApplicationsUseCase.createApplication("user-a-sub", job.getId(), ApplicationStatus.SAVED, "Applying this week"))
                .thenReturn(new ApplicationWithJob(tracker, job, null));

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobPostingId": "%s",
                                  "status": "SAVED",
                                  "notes": "Applying this week"
                                }
                                """.formatted(job.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(tracker.getId().toString()))
                .andExpect(jsonPath("$.status").value("SAVED"))
                .andExpect(jsonPath("$.company").value("CloudScale"));
    }

    @Test
    void shouldReturnAuthenticatedUserProfile() throws Exception {
        CandidateProfile profile = CandidateProfile.create(
                "user-a-sub", "Felipe Silva", "felipe@careerradar.dev", "Senior Java Engineer",
                SeniorityLevel.SENIOR, 6, "São Paulo", Set.of("java", "spring boot"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B2,
                new BigDecimal("14000.00"), new BigDecimal("6000.00"), 75, NOW
        );
        when(manageCandidateProfileUseCase.getProfile("user-a-sub")).thenReturn(profile);

        mockMvc.perform(get("/api/v1/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-a-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Felipe Silva"))
                .andExpect(jsonPath("$.minSalaryBrl").value(14000.00))
                .andExpect(jsonPath("$.minSalaryUsd").value(6000.00))
                .andExpect(jsonPath("$.currentEnglishLevel").value("B2"));
    }

    private static Jwt buildKeycloakJwt(String subject, List<String> roles) {
        return Jwt.withTokenValue("mock-jwt-" + subject)
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(NOW)
                .expiresAt(NOW.plusSeconds(3600))
                .claim("realm_access", Map.of("roles", roles))
                .build();
    }

    private static JobPosting sampleJob() {
        return JobPosting.ingest(
                JobFingerprint.generate("remotive", "CloudScale", "Senior Java Engineer", "intl-1"),
                "remotive", "intl-1", "Senior Java Engineer", "CloudScale", "Remote - LATAM",
                "Distributed systems with Java 21 and AWS.", "https://example.com/jobs/intl-1",
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2, SeniorityLevel.SENIOR,
                SalaryRange.of(new BigDecimal("6500"), new BigDecimal("8500"), Currency.USD),
                Set.of("java", "spring boot", "aws"), NOW, NOW
        );
    }
}
