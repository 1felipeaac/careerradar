package com.careerradar.infrastructure.adapter.out.persistence.repository;

import com.careerradar.infrastructure.adapter.out.persistence.entity.CandidateProfileJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SpringDataCandidateProfileRepository extends JpaRepository<CandidateProfileJpaEntity, UUID> {

    Optional<CandidateProfileJpaEntity> findByKeycloakSub(String keycloakSub);
}
