package com.careerradar.infrastructure.adapter.out.persistence.mapper;

import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.infrastructure.adapter.out.persistence.entity.MatchEvaluationJpaEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

/**
 * Explicit mapper between MatchEvaluation domain aggregate and MatchEvaluationJpaEntity.
 */
@Component
public class MatchEvaluationPersistenceMapper {

    public MatchEvaluationJpaEntity toEntity(MatchEvaluation domain) {
        Integer englishScore = domain.getEnglishViabilityScore() != null
                ? domain.getEnglishViabilityScore().value()
                : null;

        return new MatchEvaluationJpaEntity(
                domain.getId(),
                domain.getJobPostingId(),
                domain.getCandidateProfileId(),
                domain.getTotalScore().value(),
                domain.getStackScore().value(),
                domain.getSeniorityDomainScore().value(),
                domain.getEligibilitySalaryScore().value(),
                englishScore,
                new ArrayList<>(domain.getMatchedSkills()),
                new ArrayList<>(domain.getMissingSkills()),
                new ArrayList<>(domain.getRedFlags()),
                new ArrayList<>(domain.getTailoringSuggestions()),
                domain.getSummary(),
                domain.getAiModelUsed(),
                domain.isAlertSent(),
                domain.getEvaluatedAt()
        );
    }

    public MatchEvaluation toDomain(MatchEvaluationJpaEntity entity) {
        MatchScore englishScore = entity.getEnglishViabilityScore() != null
                ? MatchScore.of(entity.getEnglishViabilityScore())
                : null;

        return MatchEvaluation.reconstitute(
                entity.getId(),
                entity.getJobPostingId(),
                entity.getCandidateProfileId(),
                MatchScore.of(entity.getTotalScore()),
                MatchScore.of(entity.getStackScore()),
                MatchScore.of(entity.getSeniorityDomainScore()),
                MatchScore.of(entity.getEligibilitySalaryScore()),
                englishScore,
                entity.getMatchedSkills(),
                entity.getMissingSkills(),
                entity.getRedFlags(),
                entity.getTailoringSuggestions(),
                entity.getSummary(),
                entity.getAiModelUsed(),
                entity.isAlertSent(),
                entity.getEvaluatedAt()
        );
    }
}
