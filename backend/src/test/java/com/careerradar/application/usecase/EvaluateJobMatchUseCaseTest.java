package com.careerradar.application.usecase;

import com.careerradar.application.dto.BatchEvaluationSummary;
import com.careerradar.application.dto.EvaluationOutcome;
import com.careerradar.application.dto.ManualEvaluationResult;
import com.careerradar.application.service.JobEvaluationPersistenceService;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.event.HighMatchFoundEvent;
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
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.domain.service.DeterministicJobFilterService;
import com.careerradar.domain.service.MatchScoringPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvaluateJobMatchUseCaseTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-03-20T14:00:00Z");

    @Mock
    private JobPostingRepository jobPostingRepository;

    @Mock
    private CandidateProfileRepository candidateProfileRepository;

    @Mock
    private MatchEvaluationRepository matchEvaluationRepository;

    @Mock
    private AiJobAnalyzerPort aiJobAnalyzerPort;

    @Mock
    private JobEventPublisher jobEventPublisher;

    @Mock
    private JobMetricsPort jobMetricsPort;

    private EvaluateJobMatchUseCase useCase;

    @BeforeEach
    void setUp() {
        JobEvaluationPersistenceService persistenceService = new JobEvaluationPersistenceService(
                jobPostingRepository,
                matchEvaluationRepository
        );
        useCase = new EvaluateJobMatchUseCase(
                jobPostingRepository,
                candidateProfileRepository,
                matchEvaluationRepository,
                new DeterministicJobFilterService(),
                new MatchScoringPolicy(),
                aiJobAnalyzerPort,
                persistenceService,
                jobEventPublisher,
                jobMetricsPort,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldRejectJobAtStage1WithoutCallingAiWhenPrefilterFails() {
        CandidateProfile profile = sampleCandidate();
        JobPosting usOnlyJob = JobPosting.ingest(
                JobFingerprint.generate("remotive", "USCorp", "Senior Java Engineer", "us-only-1"),
                "remotive",
                "us-only-1",
                "Senior Java Engineer",
                "USCorp",
                "Remote - US",
                "US-only role. Must reside in the United States. Stack: Java, Spring Boot, AWS.",
                "https://example.com/jobs/us-only-1",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot", "aws"),
                FIXED_NOW,
                FIXED_NOW
        );

        when(jobPostingRepository.findById(usOnlyJob.getId())).thenReturn(Optional.of(usOnlyJob));
        when(candidateProfileRepository.findAll()).thenReturn(List.of(profile));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(usOnlyJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        EvaluationOutcome outcome = useCase.execute(usOnlyJob.getId(), "corr-stage1");

        assertThat(outcome.finalStatus()).isEqualTo(JobStatus.REJECTED_PREFILTER);
        assertThat(outcome.profilesEvaluated()).isZero();
        assertThat(outcome.profilesRejectedByPrefilter()).isEqualTo(1);
        assertThat(outcome.highMatchesPublished()).isZero();
        assertThat(usOnlyJob.getStatus()).isEqualTo(JobStatus.REJECTED_PREFILTER);

        verifyNoInteractions(aiJobAnalyzerPort);
        verifyNoInteractions(jobEventPublisher);
        verify(matchEvaluationRepository, never()).save(any());
    }

    @Test
    void shouldEvaluateHighMatchJobAndPublishHighMatchFoundEvent() {
        CandidateProfile profile = sampleCandidate();
        JobPosting brJob = JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech BR", "Dev Java Spring Boot", "br-100"),
                "github-br",
                "br-100",
                "Dev Java Spring Boot Sênior",
                "FinTech BR",
                "Remoto - Brasil",
                "Java 21, Spring Boot, PostgreSQL, RabbitMQ, Docker, AWS. CLT.",
                "https://example.com/jobs/br-100",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot", "postgresql", "rabbitmq"),
                FIXED_NOW,
                FIXED_NOW
        );

        AiJobAnalysisResult aiResult = new AiJobAnalysisResult(
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.TECHNICAL_READING,
                SalaryRange.of(new BigDecimal("15000"), new BigDecimal("19000"), Currency.BRL),
                MatchScore.of(90),
                MatchScore.of(80),
                MatchScore.of(85),
                null,
                List.of("java", "spring boot", "postgresql", "rabbitmq"),
                List.of("kubernetes"),
                List.of(),
                List.of("Destacar projetos Java 21 + RabbitMQ no resumo"),
                "Alta aderência ao perfil.",
                "gemini-helium"
        );

        when(jobPostingRepository.findById(brJob.getId())).thenReturn(Optional.of(brJob));
        when(candidateProfileRepository.findAll()).thenReturn(List.of(profile));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(brJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(aiJobAnalyzerPort.analyze(brJob, profile)).thenReturn(aiResult);
        when(matchEvaluationRepository.save(any(MatchEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        EvaluationOutcome outcome = useCase.execute(brJob.getId(), "corr-br-high");

        // 90*0.50 + 80*0.30 + 85*0.20 = 45 + 24 + 17 = 86 (>= 75)
        assertThat(outcome.finalStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(outcome.profilesEvaluated()).isEqualTo(1);
        assertThat(outcome.highMatchesPublished()).isEqualTo(1);
        assertThat(brJob.getStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(brJob.getSalaryRange().currency()).isEqualTo(Currency.BRL);

        ArgumentCaptor<HighMatchFoundEvent> eventCaptor = ArgumentCaptor.forClass(HighMatchFoundEvent.class);
        verify(jobEventPublisher).publishHighMatchFound(eventCaptor.capture());
        verify(jobMetricsPort).recordAiEvaluationDuration(any(Duration.class), eq(JobMarket.NATIONAL_BR), eq("success"));
        verify(jobMetricsPort).recordJobMatched(JobMarket.NATIONAL_BR);
        assertThat(eventCaptor.getValue().totalScore().value()).isEqualTo(86);
        assertThat(eventCaptor.getValue().correlationId()).isEqualTo("corr-br-high");
        assertThat(eventCaptor.getValue().market()).isEqualTo(JobMarket.NATIONAL_BR);
    }

    @Test
    void shouldNotPublishHighMatchEventWhenTotalScoreIsBelowThreshold() {
        CandidateProfile profile = sampleCandidate();
        JobPosting intlJob = JobPosting.ingest(
                JobFingerprint.generate("greenhouse", "GlobalCo", "Backend Engineer", "intl-60"),
                "greenhouse",
                "intl-60",
                "Backend Engineer",
                "GlobalCo",
                "Remote - LATAM",
                "Java, Spring Boot, AWS, Docker. C1 fluent English required.",
                "https://example.com/jobs/intl-60",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.C1_FLUENT,
                SeniorityLevel.STAFF,
                null,
                Set.of("java", "spring boot", "aws"),
                FIXED_NOW,
                FIXED_NOW
        );

        AiJobAnalysisResult aiResult = new AiJobAnalysisResult(
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.C1_FLUENT,
                SalaryRange.of(new BigDecimal("5000"), new BigDecimal("6000"), Currency.USD),
                MatchScore.of(70),
                MatchScore.of(65),
                MatchScore.of(70),
                null, // Forces deterministic fallback: candidate B2 vs C1_FLUENT -> 60
                List.of("java", "spring boot"),
                List.of("kubernetes", "terraform"),
                List.of("Requires C1 fluent English"),
                List.of("Emphasize international leadership experience"),
                "Moderate fit.",
                "gemini-helium"
        );

        when(jobPostingRepository.findById(intlJob.getId())).thenReturn(Optional.of(intlJob));
        when(candidateProfileRepository.findAll()).thenReturn(List.of(profile));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(intlJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(aiJobAnalyzerPort.analyze(intlJob, profile)).thenReturn(aiResult);
        when(matchEvaluationRepository.save(any(MatchEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        EvaluationOutcome outcome = useCase.execute(intlJob.getId(), "corr-intl-low");

        // 70*0.45 + 65*0.25 + 70*0.20 + 60*0.10 = 31.5 + 16.25 + 14 + 6 = 67.75 -> 68 (< 75)
        assertThat(outcome.finalStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(outcome.profilesEvaluated()).isEqualTo(1);
        assertThat(outcome.highMatchesPublished()).isZero();
        verify(jobEventPublisher, never()).publishHighMatchFound(any());
        verify(jobMetricsPort).recordAiEvaluationDuration(any(Duration.class), eq(JobMarket.INTERNATIONAL), eq("success"));
        verify(jobMetricsPort, never()).recordJobMatched(any());
    }

    @Test
    void shouldManuallyRecalculateExistingEvaluationWhenForceIsTruePreservingIdAndAlertFlag() {
        CandidateProfile profile = sampleCandidate();
        JobPosting brJob = sampleBrJob("br-manual-1");
        MatchEvaluation existing = MatchEvaluation.create(
                brJob.getId(), profile.getId(),
                MatchScore.of(78), MatchScore.of(80), MatchScore.of(75), MatchScore.of(75), null,
                List.of("java"), List.of("rabbitmq"), List.of(), List.of("Old suggestion"),
                "Old summary", "gemini-helium", FIXED_NOW.minusSeconds(3600)
        );
        existing.markAlertSent();

        AiJobAnalysisResult aiResult = sampleBrAiResult(92, 86, 88);

        when(candidateProfileRepository.findByKeycloakSub("sub-usecase")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(brJob.getId())).thenReturn(Optional.of(brJob));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(brJob.getId(), profile.getId()))
                .thenReturn(Optional.of(existing));
        when(aiJobAnalyzerPort.analyze(brJob, profile)).thenReturn(aiResult);
        when(matchEvaluationRepository.save(any(MatchEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        ManualEvaluationResult result = useCase.evaluateForCandidate("sub-usecase", brJob.getId(), true, false);

        assertThat(result.outcome()).isEqualTo(ManualEvaluationResult.Outcome.EVALUATED);
        assertThat(result.highMatchPublished()).isFalse(); // alertSent was already true
        assertThat(result.evaluation().getId()).isEqualTo(existing.getId());
        assertThat(result.evaluation().isAlertSent()).isTrue();
        // 92*0.50 + 86*0.30 + 88*0.20 = 46 + 25.8 + 17.6 = 89.4 -> 89
        assertThat(result.evaluation().getTotalScore().value()).isEqualTo(89);
        verify(jobEventPublisher, never()).publishHighMatchFound(any());
    }

    @Test
    void shouldReturnAlreadyEvaluatedWhenManualForceIsFalse() {
        CandidateProfile profile = sampleCandidate();
        JobPosting brJob = sampleBrJob("br-manual-2");
        MatchEvaluation existing = MatchEvaluation.create(
                brJob.getId(), profile.getId(),
                MatchScore.of(82), MatchScore.of(85), MatchScore.of(80), MatchScore.of(78), null,
                List.of("java"), List.of(), List.of(), List.of(),
                "Existing summary", "gemini-helium", FIXED_NOW.minusSeconds(1200)
        );

        when(candidateProfileRepository.findByKeycloakSub("sub-usecase")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(brJob.getId())).thenReturn(Optional.of(brJob));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(brJob.getId(), profile.getId()))
                .thenReturn(Optional.of(existing));

        ManualEvaluationResult result = useCase.evaluateForCandidate("sub-usecase", brJob.getId(), false, false);

        assertThat(result.outcome()).isEqualTo(ManualEvaluationResult.Outcome.ALREADY_EVALUATED);
        assertThat(result.evaluation()).isSameAs(existing);
        verifyNoInteractions(aiJobAnalyzerPort);
    }

    @Test
    void shouldReopenRejectedPrefilterJobWhenBypassPrefilterIsTrue() {
        CandidateProfile profile = sampleCandidate();
        JobPosting usOnlyJob = JobPosting.ingest(
                JobFingerprint.generate("remotive", "USCorp", "Senior Java Engineer", "us-manual-bypass"),
                "remotive", "us-manual-bypass", "Senior Java Engineer", "USCorp", "Remote - US",
                "US-only role. Must reside in the United States. Stack: Java, Spring Boot, AWS.",
                "https://example.com/jobs/us-manual-bypass",
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2, SeniorityLevel.SENIOR, null,
                Set.of("java", "spring boot", "aws"), FIXED_NOW, FIXED_NOW
        );
        usOnlyJob.rejectByPrefilter(FIXED_NOW);

        AiJobAnalysisResult aiResult = new AiJobAnalysisResult(
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2, null,
                MatchScore.of(85), MatchScore.of(80), MatchScore.of(40), MatchScore.of(90),
                List.of("java", "spring boot"), List.of(), List.of("US-only restriction"),
                List.of("Confirm LATAM eligibility"), "Low eligibility due to US restriction.", "gemini-helium"
        );

        when(candidateProfileRepository.findByKeycloakSub("sub-usecase")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(usOnlyJob.getId())).thenReturn(Optional.of(usOnlyJob));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(usOnlyJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(aiJobAnalyzerPort.analyze(usOnlyJob, profile)).thenReturn(aiResult);
        when(matchEvaluationRepository.save(any(MatchEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        ManualEvaluationResult result = useCase.evaluateForCandidate("sub-usecase", usOnlyJob.getId(), true, true);

        assertThat(result.outcome()).isEqualTo(ManualEvaluationResult.Outcome.EVALUATED);
        assertThat(result.jobStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(usOnlyJob.getStatus()).isEqualTo(JobStatus.EVALUATED);
    }

    @Test
    void shouldRejectManualEvaluationOfArchivedJob() {
        CandidateProfile profile = sampleCandidate();
        JobPosting archivedJob = sampleBrJob("br-archived-1");
        archivedJob.archive(FIXED_NOW);

        when(candidateProfileRepository.findByKeycloakSub("sub-usecase")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(archivedJob.getId())).thenReturn(Optional.of(archivedJob));

        assertThatThrownBy(() -> useCase.evaluateForCandidate("sub-usecase", archivedJob.getId(), true, false))
                .isInstanceOf(InvalidStateTransitionException.class);
        verifyNoInteractions(aiJobAnalyzerPort);
    }

    @Test
    void shouldEvaluateBatchAndIsolatePerJobFailures() {
        CandidateProfile profile = sampleCandidate();
        JobPosting newBrJob = sampleBrJob("br-batch-1");
        JobPosting alreadyEvaluatedJob = sampleBrJob("br-batch-2");
        JobPosting failingJob = sampleBrJob("br-batch-3");
        MatchEvaluation existing = MatchEvaluation.create(
                alreadyEvaluatedJob.getId(), profile.getId(),
                MatchScore.of(80), MatchScore.of(80), MatchScore.of(80), MatchScore.of(80), null,
                List.of("java"), List.of(), List.of(), List.of(),
                "Existing", "gemini-helium", FIXED_NOW
        );

        when(candidateProfileRepository.findByKeycloakSub("sub-usecase")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findRecentByStatuses(Set.of(JobStatus.INGESTED, JobStatus.EVALUATED), 10))
                .thenReturn(List.of(newBrJob, alreadyEvaluatedJob, failingJob));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(newBrJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(alreadyEvaluatedJob.getId(), profile.getId()))
                .thenReturn(Optional.of(existing));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(failingJob.getId(), profile.getId()))
                .thenReturn(Optional.empty());
        when(aiJobAnalyzerPort.analyze(newBrJob, profile)).thenReturn(sampleBrAiResult(90, 80, 85));
        when(aiJobAnalyzerPort.analyze(failingJob, profile)).thenThrow(new RuntimeException("Simulated Gemini timeout"));
        when(matchEvaluationRepository.save(any(MatchEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        BatchEvaluationSummary summary = useCase.evaluateBatchForCandidate("sub-usecase", false, false, 10);

        assertThat(summary.totalProcessed()).isEqualTo(3);
        assertThat(summary.evaluated()).isEqualTo(1);
        assertThat(summary.alreadyEvaluated()).isEqualTo(1);
        assertThat(summary.rejectedByPrefilter()).isZero();
        assertThat(summary.highMatchesPublished()).isEqualTo(1);
        assertThat(summary.failed()).isEqualTo(1);
    }

    @Test
    void shouldRejectBatchLimitOutOfBounds() {
        assertThatThrownBy(() -> useCase.evaluateBatchForCandidate("sub-usecase", false, false, 0))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> useCase.evaluateBatchForCandidate("sub-usecase", false, false, 101))
                .isInstanceOf(InvalidDomainValueException.class);
    }

    private JobPosting sampleBrJob(String externalId) {
        return JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech BR", "Dev Java Spring Boot", externalId),
                "github-br",
                externalId,
                "Dev Java Spring Boot Sênior",
                "FinTech BR",
                "Remoto - Brasil",
                "Java 21, Spring Boot, PostgreSQL, RabbitMQ, Docker, AWS. CLT.",
                "https://example.com/jobs/" + externalId,
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot", "postgresql", "rabbitmq"),
                FIXED_NOW,
                FIXED_NOW
        );
    }

    private AiJobAnalysisResult sampleBrAiResult(int stack, int seniority, int eligibility) {
        return new AiJobAnalysisResult(
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.TECHNICAL_READING,
                SalaryRange.of(new BigDecimal("15000"), new BigDecimal("19000"), Currency.BRL),
                MatchScore.of(stack),
                MatchScore.of(seniority),
                MatchScore.of(eligibility),
                null,
                List.of("java", "spring boot", "postgresql", "rabbitmq"),
                List.of("kubernetes"),
                List.of(),
                List.of("Destacar projetos Java 21 + RabbitMQ no resumo"),
                "Alta aderência ao perfil.",
                "gemini-helium"
        );
    }

    private CandidateProfile sampleCandidate() {
        return CandidateProfile.create(
                "sub-usecase",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java Engineer",
                SeniorityLevel.SENIOR,
                6,
                "São Paulo, SP",
                Set.of("java", "spring boot", "postgresql", "rabbitmq", "aws", "docker"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.PJ, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID),
                EnglishRequirement.B2,
                new BigDecimal("14000.00"),
                new BigDecimal("5500.00"),
                75,
                FIXED_NOW
        );
    }
}
