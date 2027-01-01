package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface JobPostingRepository {

    JobPosting save(JobPosting jobPosting);

    Optional<JobPosting> findById(UUID id);

    Optional<JobPosting> findByFingerprint(JobFingerprint fingerprint);

    boolean existsByFingerprint(JobFingerprint fingerprint);

    List<JobPosting> findRecentByStatuses(Set<JobStatus> statuses, int limit);

    List<JobPosting> findActiveForReconciliation(String source, int limit);
}
