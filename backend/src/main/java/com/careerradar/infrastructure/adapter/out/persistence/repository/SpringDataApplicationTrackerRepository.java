package com.careerradar.infrastructure.adapter.out.persistence.repository;

import com.careerradar.infrastructure.adapter.out.persistence.entity.ApplicationTrackerJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataApplicationTrackerRepository extends JpaRepository<ApplicationTrackerJpaEntity, UUID> {

    Optional<ApplicationTrackerJpaEntity> findByCandidateProfileIdAndJobPostingId(
            UUID candidateProfileId,
            UUID jobPostingId
    );

    List<ApplicationTrackerJpaEntity> findAllByOwnerKeycloakSubOrderByUpdatedAtDesc(String ownerKeycloakSub);

    List<ApplicationTrackerJpaEntity> findAllByOwnerKeycloakSubAndStatusOrderByUpdatedAtDesc(
            String ownerKeycloakSub,
            String status
    );

    List<ApplicationTrackerJpaEntity> findAllByOwnerKeycloakSubAndJobPostingIdIn(
            String ownerKeycloakSub,
            Collection<UUID> jobPostingIds
    );
}
