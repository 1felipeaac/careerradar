package com.careerradar.infrastructure.adapter.out.persistence;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.infrastructure.adapter.out.persistence.entity.ApplicationTrackerJpaEntity;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.ApplicationTrackerPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataApplicationTrackerRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaApplicationTrackerRepositoryAdapter implements ApplicationTrackerRepository {

    private final SpringDataApplicationTrackerRepository springDataRepository;
    private final ApplicationTrackerPersistenceMapper mapper;

    public JpaApplicationTrackerRepositoryAdapter(
            SpringDataApplicationTrackerRepository springDataRepository,
            ApplicationTrackerPersistenceMapper mapper
    ) {
        this.springDataRepository = springDataRepository;
        this.mapper = mapper;
    }

    @Override
    public ApplicationTracker save(ApplicationTracker tracker) {
        ApplicationTrackerJpaEntity saved = springDataRepository.saveAndFlush(mapper.toEntity(tracker));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<ApplicationTracker> findById(UUID id) {
        return springDataRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<ApplicationTracker> findByCandidateProfileIdAndJobPostingId(
            UUID candidateProfileId,
            UUID jobPostingId
    ) {
        return springDataRepository.findByCandidateProfileIdAndJobPostingId(candidateProfileId, jobPostingId)
                .map(mapper::toDomain);
    }

    @Override
    public List<ApplicationTracker> findAllByOwnerKeycloakSub(String ownerKeycloakSub) {
        return springDataRepository.findAllByOwnerKeycloakSubOrderByUpdatedAtDesc(ownerKeycloakSub)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<ApplicationTracker> findAllByOwnerKeycloakSubAndStatus(
            String ownerKeycloakSub,
            ApplicationStatus status
    ) {
        return springDataRepository.findAllByOwnerKeycloakSubAndStatusOrderByUpdatedAtDesc(ownerKeycloakSub, status.name())
                .stream()
                .map(mapper::toDomain)
                .toList();
    }
}
