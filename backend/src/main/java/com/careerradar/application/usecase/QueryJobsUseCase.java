package com.careerradar.application.usecase;

import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.JobQueryPort;
import com.careerradar.domain.port.out.JobSearchCriteria;
import com.careerradar.domain.port.out.JobWithMatch;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.domain.port.out.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Use case for querying paginated multi-market jobs and job details with candidate-scoped match breakdowns.
 */
@Service
public class QueryJobsUseCase {

    private final JobQueryPort jobQueryPort;
    private final JobPostingRepository jobPostingRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final MatchEvaluationRepository matchEvaluationRepository;
    private final ApplicationTrackerRepository applicationTrackerRepository;

    public QueryJobsUseCase(
            JobQueryPort jobQueryPort,
            JobPostingRepository jobPostingRepository,
            CandidateProfileRepository candidateProfileRepository,
            MatchEvaluationRepository matchEvaluationRepository,
            ApplicationTrackerRepository applicationTrackerRepository
    ) {
        this.jobQueryPort = jobQueryPort;
        this.jobPostingRepository = jobPostingRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.applicationTrackerRepository = applicationTrackerRepository;
    }

    @Transactional(readOnly = true)
    public PageResult<JobWithMatch> searchJobs(String keycloakSub, JobSearchCriteria criteria) {
        String validSub = requireKeycloakSub(keycloakSub);
        UUID candidateProfileId = candidateProfileRepository.findByKeycloakSub(validSub)
                .map(CandidateProfile::getId)
                .orElse(null);

        return jobQueryPort.searchJobs(candidateProfileId, validSub, criteria);
    }

    @Transactional(readOnly = true)
    public JobWithMatch getJobDetail(String keycloakSub, UUID jobPostingId) {
        String validSub = requireKeycloakSub(keycloakSub);
        if (jobPostingId == null) {
            throw new InvalidDomainValueException("jobPostingId must not be null");
        }

        JobPosting jobPosting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new EntityNotFoundException("JobPosting", jobPostingId));

        Optional<CandidateProfile> profileOpt = candidateProfileRepository.findByKeycloakSub(validSub);
        if (profileOpt.isEmpty()) {
            return new JobWithMatch(jobPosting, null, null);
        }

        CandidateProfile profile = profileOpt.get();
        profile.assertOwnedBy(validSub);

        MatchEvaluation evaluation = matchEvaluationRepository
                .findByJobPostingIdAndCandidateProfileId(jobPostingId, profile.getId())
                .orElse(null);

        ApplicationTracker tracker = applicationTrackerRepository
                .findByCandidateProfileIdAndJobPostingId(profile.getId(), jobPostingId)
                .map(found -> {
                    found.assertOwnedBy(validSub);
                    return found;
                })
                .orElse(null);

        return new JobWithMatch(jobPosting, evaluation, tracker);
    }

    private static String requireKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new InvalidDomainValueException("Authenticated Keycloak subject (sub) must not be blank");
        }
        return keycloakSub.trim();
    }
}
