package com.careerradar.application.usecase;

import com.careerradar.application.dto.MetricsSummary;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobQueryPort;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Computes candidate-scoped dashboard analytics: BR vs International totals,
 * match score distribution, Kanban funnel counts, and top missing skills.
 */
@Service
public class GetMetricsSummaryUseCase {

    private static final int TOP_MISSING_SKILLS_LIMIT = 10;

    private final JobQueryPort jobQueryPort;
    private final CandidateProfileRepository candidateProfileRepository;
    private final MatchEvaluationRepository matchEvaluationRepository;
    private final ApplicationTrackerRepository applicationTrackerRepository;

    public GetMetricsSummaryUseCase(
            JobQueryPort jobQueryPort,
            CandidateProfileRepository candidateProfileRepository,
            MatchEvaluationRepository matchEvaluationRepository,
            ApplicationTrackerRepository applicationTrackerRepository
    ) {
        this.jobQueryPort = jobQueryPort;
        this.candidateProfileRepository = candidateProfileRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.applicationTrackerRepository = applicationTrackerRepository;
    }

    @Transactional(readOnly = true)
    public MetricsSummary getSummary(String keycloakSub) {
        String validSub = requireKeycloakSub(keycloakSub);

        Map<JobMarket, Long> marketCounts = jobQueryPort.countJobsByMarket();
        long nationalBr = marketCounts.getOrDefault(JobMarket.NATIONAL_BR, 0L);
        long international = marketCounts.getOrDefault(JobMarket.INTERNATIONAL, 0L);
        MetricsSummary.MarketTotals marketTotals = new MetricsSummary.MarketTotals(
                nationalBr,
                international,
                nationalBr + international
        );

        Optional<CandidateProfile> profileOpt = candidateProfileRepository.findByKeycloakSub(validSub);
        List<MatchEvaluation> evaluations = profileOpt
                .map(profile -> {
                    profile.assertOwnedBy(validSub);
                    return matchEvaluationRepository.findAllByCandidateProfileId(profile.getId());
                })
                .orElse(List.of());

        List<ApplicationTracker> trackers = applicationTrackerRepository.findAllByOwnerKeycloakSub(validSub);

        List<MetricsSummary.ScoreBucket> scoreDistribution = computeScoreDistribution(evaluations);
        Map<ApplicationStatus, Long> kanbanFunnel = computeKanbanFunnel(trackers);
        List<MetricsSummary.SkillCount> topMissingSkills = computeTopMissingSkills(evaluations);

        return new MetricsSummary(marketTotals, scoreDistribution, kanbanFunnel, topMissingSkills);
    }

    private static List<MetricsSummary.ScoreBucket> computeScoreDistribution(List<MatchEvaluation> evaluations) {
        long bucket0To49 = 0;
        long bucket50To69 = 0;
        long bucket70To79 = 0;
        long bucket80To89 = 0;
        long bucket90To100 = 0;

        for (MatchEvaluation eval : evaluations) {
            int score = eval.getTotalScore().value();
            if (score < 50) {
                bucket0To49++;
            } else if (score < 70) {
                bucket50To69++;
            } else if (score < 80) {
                bucket70To79++;
            } else if (score < 90) {
                bucket80To89++;
            } else {
                bucket90To100++;
            }
        }

        return List.of(
                new MetricsSummary.ScoreBucket("0-49", bucket0To49),
                new MetricsSummary.ScoreBucket("50-69", bucket50To69),
                new MetricsSummary.ScoreBucket("70-79", bucket70To79),
                new MetricsSummary.ScoreBucket("80-89", bucket80To89),
                new MetricsSummary.ScoreBucket("90-100", bucket90To100)
        );
    }

    private static Map<ApplicationStatus, Long> computeKanbanFunnel(List<ApplicationTracker> trackers) {
        Map<ApplicationStatus, Long> funnel = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            funnel.put(status, 0L);
        }
        for (ApplicationTracker tracker : trackers) {
            funnel.merge(tracker.getStatus(), 1L, Long::sum);
        }
        return funnel;
    }

    private static List<MetricsSummary.SkillCount> computeTopMissingSkills(List<MatchEvaluation> evaluations) {
        Map<String, Long> counts = new HashMap<>();
        for (MatchEvaluation eval : evaluations) {
            for (String skill : eval.getMissingSkills()) {
                if (skill != null && !skill.isBlank()) {
                    String normalized = skill.trim().toLowerCase(Locale.ROOT);
                    counts.merge(normalized, 1L, Long::sum);
                }
            }
        }

        return counts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(TOP_MISSING_SKILLS_LIMIT)
                .map(entry -> new MetricsSummary.SkillCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static String requireKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new InvalidDomainValueException("Authenticated Keycloak subject (sub) must not be blank");
        }
        return keycloakSub.trim();
    }
}
