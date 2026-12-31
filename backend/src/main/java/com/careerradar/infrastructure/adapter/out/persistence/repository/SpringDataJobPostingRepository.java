package com.careerradar.infrastructure.adapter.out.persistence.repository;

import com.careerradar.infrastructure.adapter.out.persistence.entity.JobPostingJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataJobPostingRepository extends JpaRepository<JobPostingJpaEntity, UUID> {

    Optional<JobPostingJpaEntity> findByFingerprint(String fingerprint);

    boolean existsByFingerprint(String fingerprint);

    @Query("SELECT j.market, COUNT(j) FROM JobPostingJpaEntity j GROUP BY j.market")
    List<Object[]> countGroupedByMarket();
}
