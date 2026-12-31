package com.careerradar.infrastructure.adapter.out.persistence.repository;

import com.careerradar.infrastructure.adapter.out.persistence.entity.MatchEvaluationJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataMatchEvaluationRepository extends JpaRepository<MatchEvaluationJpaEntity, UUID> {

    Optional<MatchEvaluationJpaEntity> findByJobPostingIdAndCandidateProfileId(
            UUID jobPostingId,
            UUID candidateProfileId
    );

    List<MatchEvaluationJpaEntity> findAllByCandidateProfileId(UUID candidateProfileId);

    List<MatchEvaluationJpaEntity> findAllByCandidateProfileIdAndJobPostingIdIn(
            UUID candidateProfileId,
            Collection<UUID> jobPostingIds
    );
}
