package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobFingerprint;

import java.util.Optional;
import java.util.UUID;

public interface JobPostingRepository {

    JobPosting save(JobPosting jobPosting);

    Optional<JobPosting> findById(UUID id);

    Optional<JobPosting> findByFingerprint(JobFingerprint fingerprint);

    boolean existsByFingerprint(JobFingerprint fingerprint);
}
