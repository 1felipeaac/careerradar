package com.careerradar.application.usecase;

import com.careerradar.application.dto.EvaluationOutcome;
import com.careerradar.application.service.JobEvaluationPersistenceService;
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
