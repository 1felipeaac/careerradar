package com.careerradar.application.usecase;

import com.careerradar.application.dto.MetricsSummary;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobQueryPort;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetMetricsSummaryUseCaseTest {

    @Mock
    private JobQueryPort jobQueryPort;
    @Mock
    private CandidateProfileRepository candidateProfileRepository;
    @Mock
    private MatchEvaluationRepository matchEvaluationRepository;
    @Mock
    private ApplicationTrackerRepository applicationTrackerRepository;

    private GetMetricsSummaryUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetMetricsSummaryUseCase(
                jobQueryPort,
                candidateProfileRepository,
                matchEvaluationRepository,
                applicationTrackerRepository
        );
    }

    @Test
    void shouldComputeMarketTotalsScoreBucketsKanbanFunnelAndTopMissingSkills() {
        Instant now = Instant.parse("2026-04-01T10:00:00Z");
        CandidateProfile profile = CandidateProfile.create(
                "sub-metrics",
                "Ana Costa",
                "ana@careerradar.dev",
                "Fullstack",
                SeniorityLevel.SENIOR,
                5,
                "SP",
                Set.of("java", "react"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                null,
                null,
                75,
                now
        );

        when(jobQueryPort.countJobsByMarket()).thenReturn(Map.of(
                JobMarket.NATIONAL_BR, 12L,
                JobMarket.INTERNATIONAL, 8L
        ));
        when(candidateProfileRepository.findByKeycloakSub("sub-metrics")).thenReturn(Optional.of(profile));

        MatchEvaluation eval1 = MatchEvaluation.create(
                UUID.randomUUID(), profile.getId(), MatchScore.of(92), MatchScore.of(90), MatchScore.of(95), MatchScore.of(90), MatchScore.of(95),
                List.of("java"), List.of("Kubernetes", "Kafka"), List.of(), List.of(), "Great", "gemini-helium", now
        );
        MatchEvaluation eval2 = MatchEvaluation.create(
                UUID.randomUUID(), profile.getId(), MatchScore.of(76), MatchScore.of(75), MatchScore.of(80), MatchScore.of(70), null,
                List.of("java"), List.of("kubernetes", "GraphQL"), List.of(), List.of(), "Good", "gemini-helium", now
        );
        MatchEvaluation eval3 = MatchEvaluation.create(
                UUID.randomUUID(), profile.getId(), MatchScore.of(42), MatchScore.of(40), MatchScore.of(50), MatchScore.of(40), null,
                List.of(), List.of("Go"), List.of(), List.of(), "Low", "gemini-helium", now
        );
        when(matchEvaluationRepository.findAllByCandidateProfileId(profile.getId()))
                .thenReturn(List.of(eval1, eval2, eval3));

        ApplicationTracker app1 = ApplicationTracker.saveForLater(profile.getId(), "sub-metrics", UUID.randomUUID(), null, now);
        ApplicationTracker app2 = ApplicationTracker.saveForLater(profile.getId(), "sub-metrics", UUID.randomUUID(), null, now);
        app2.moveTo(ApplicationStatus.INTERVIEW, "Tech round", now);
        when(applicationTrackerRepository.findAllByOwnerKeycloakSub("sub-metrics"))
                .thenReturn(List.of(app1, app2));

        MetricsSummary summary = useCase.getSummary("sub-metrics");

        assertThat(summary.marketTotals().nationalBr()).isEqualTo(12L);
        assertThat(summary.marketTotals().international()).isEqualTo(8L);
        assertThat(summary.marketTotals().total()).isEqualTo(20L);

        assertThat(summary.scoreDistribution()).containsExactly(
                new MetricsSummary.ScoreBucket("0-49", 1L),
                new MetricsSummary.ScoreBucket("50-69", 0L),
                new MetricsSummary.ScoreBucket("70-79", 1L),
                new MetricsSummary.ScoreBucket("80-89", 0L),
                new MetricsSummary.ScoreBucket("90-100", 1L)
        );

        assertThat(summary.kanbanFunnel())
                .containsEntry(ApplicationStatus.SAVED, 1L)
                .containsEntry(ApplicationStatus.APPLIED, 0L)
                .containsEntry(ApplicationStatus.INTERVIEW, 1L)
                .containsEntry(ApplicationStatus.OFFER, 0L)
                .containsEntry(ApplicationStatus.REJECTED, 0L);

        assertThat(summary.topMissingSkills().get(0)).isEqualTo(new MetricsSummary.SkillCount("kubernetes", 2L));
        assertThat(summary.topMissingSkills()).hasSize(4);
    }
}
