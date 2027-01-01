package com.careerradar.application.service;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.port.out.JobPostingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Transactional application service that archives a single closed/expired JobPosting in an isolated transaction.
 */
@Service
public class JobArchivalService {

    private final JobPostingRepository jobPostingRepository;

    public JobArchivalService(JobPostingRepository jobPostingRepository) {
        this.jobPostingRepository = jobPostingRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean archiveIfActive(UUID jobPostingId, Instant now) {
        Optional<JobPosting> existingOpt = jobPostingRepository.findById(jobPostingId);
        if (existingOpt.isEmpty()) {
            return false;
        }
        JobPosting jobPosting = existingOpt.get();
        if (jobPosting.getStatus() == JobStatus.ARCHIVED) {
            return false;
        }
        jobPosting.archive(now);
        jobPostingRepository.save(jobPosting);
        return true;
    }
}
