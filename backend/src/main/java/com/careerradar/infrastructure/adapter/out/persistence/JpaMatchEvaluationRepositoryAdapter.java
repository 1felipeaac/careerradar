package com.careerradar.infrastructure.adapter.out.persistence;

import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.infrastructure.adapter.out.persistence.entity.MatchEvaluationJpaEntity;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.MatchEvaluationPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataMatchEvaluationRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaMatchEvaluationRepositoryAdapter implements MatchEvaluationRepository {

    private final SpringDataMatchEvaluationRepository springDataRepository;
    private final MatchEvaluationPersistenceMapper mapper;

    public JpaMatchEvaluationRepositoryAdapter(
            SpringDataMatchEvaluationRepository springDataRepository,
            MatchEvaluationPersistenceMapper mapper
    ) {
        this.springDataRepository = springDataRepository;
        this.mapper = mapper;
    }

    @Override
    public MatchEvaluation save(MatchEvaluation evaluation) {
        MatchEvaluationJpaEntity saved = springDataRepository.saveAndFlush(mapper.toEntity(evaluation));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<MatchEvaluation> findById(UUID id) {
        return springDataRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<MatchEvaluation> findByJobPostingIdAndCandidateProfileId(
            UUID jobPostingId,
            UUID candidateProfileId
    ) {
        return springDataRepository.findByJobPostingIdAndCandidateProfileId(jobPostingId, candidateProfileId)
                .map(mapper::toDomain);
    }

    @Override
    public List<MatchEvaluation> findAllByCandidateProfileId(UUID candidateProfileId) {
        return springDataRepository.findAllByCandidateProfileId(candidateProfileId)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }
}
