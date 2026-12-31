package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.MatchEvaluation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MatchEvaluationRepository {

    MatchEvaluation save(MatchEvaluation evaluation);

    Optional<MatchEvaluation> findById(UUID id);

    Optional<MatchEvaluation> findByJobPostingIdAndCandidateProfileId(UUID jobPostingId, UUID candidateProfileId);

    List<MatchEvaluation> findAllByCandidateProfileId(UUID candidateProfileId);
}
