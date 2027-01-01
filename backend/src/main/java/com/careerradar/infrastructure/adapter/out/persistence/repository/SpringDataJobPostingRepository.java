package com.careerradar.infrastructure.adapter.out.persistence.repository;

import com.careerradar.infrastructure.adapter.out.persistence.entity.JobPostingJpaEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataJobPostingRepository extends JpaRepository<JobPostingJpaEntity, UUID> {

    Optional<JobPostingJpaEntity> findByFingerprint(String fingerprint);

    boolean existsByFingerprint(String fingerprint);

    List<JobPostingJpaEntity> findByStatusInOrderByIngestedAtDesc(Collection<String> statuses, Pageable pageable);

    List<JobPostingJpaEntity> findByStatusNotOrderByUpdatedAtAsc(String excludedStatus, Pageable pageable);

    List<JobPostingJpaEntity> findBySourceIgnoreCaseAndStatusNotOrderByUpdatedAtAsc(
            String source,
            String excludedStatus,
            Pageable pageable
    );

    @Query("SELECT j.market, COUNT(j) FROM JobPostingJpaEntity j WHERE j.status <> 'ARCHIVED' GROUP BY j.market")
    List<Object[]> countGroupedByMarket();
}
