package com.careerradar.application.usecase;

import com.careerradar.application.dto.ApplicationWithJob;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case managing the candidate's Kanban application pipeline with strict Keycloak 'sub' ownership enforcement.
 */
@Service
public class ManageApplicationsUseCase {

    private final ApplicationTrackerRepository applicationTrackerRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final JobPostingRepository jobPostingRepository;
    private final MatchEvaluationRepository matchEvaluationRepository;
    private final Clock clock;

    public ManageApplicationsUseCase(
            ApplicationTrackerRepository applicationTrackerRepository,
            CandidateProfileRepository candidateProfileRepository,
            JobPostingRepository jobPostingRepository,
            MatchEvaluationRepository matchEvaluationRepository,
            Clock clock
    ) {
        this.applicationTrackerRepository = applicationTrackerRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.clock = clock;
    }

    @Transactional
    public ApplicationWithJob createApplication(
            String keycloakSub,
            UUID jobPostingId,
            ApplicationStatus initialStatus,
            String notes
    ) {
        String validSub = requireKeycloakSub(keycloakSub);
        if (jobPostingId == null) {
            throw new InvalidDomainValueException("jobPostingId must not be null");
        }

        CandidateProfile profile = candidateProfileRepository.findByKeycloakSub(validSub)
                .orElseThrow(() -> new EntityNotFoundException("CandidateProfile", validSub));
        profile.assertOwnedBy(validSub);

        JobPosting jobPosting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new EntityNotFoundException("JobPosting", jobPostingId));

        Optional<ApplicationTracker> existing = applicationTrackerRepository
                .findByCandidateProfileIdAndJobPostingId(profile.getId(), jobPostingId);
        if (existing.isPresent()) {
            throw new InvalidStateTransitionException(
                    "ApplicationTracker",
                    existing.get().getStatus(),
                    "ALREADY_TRACKED"
            );
        }

        Instant now = clock.instant();
        ApplicationTracker tracker = ApplicationTracker.saveForLater(
                profile.getId(),
                validSub,
                jobPostingId,
                notes,
                now
        );
        if (initialStatus != null && initialStatus != ApplicationStatus.SAVED) {
            tracker.moveTo(initialStatus, notes, now);
        }

        ApplicationTracker saved = applicationTrackerRepository.save(tracker);
        MatchEvaluation evaluation = matchEvaluationRepository
                .findByJobPostingIdAndCandidateProfileId(jobPostingId, profile.getId())
                .orElse(null);

        return new ApplicationWithJob(saved, jobPosting, evaluation);
    }

    @Transactional(readOnly = true)
    public List<ApplicationWithJob> listApplications(String keycloakSub, ApplicationStatus statusFilter) {
        String validSub = requireKeycloakSub(keycloakSub);
        List<ApplicationTracker> trackers = statusFilter == null
                ? applicationTrackerRepository.findAllByOwnerKeycloakSub(validSub)
                : applicationTrackerRepository.findAllByOwnerKeycloakSubAndStatus(validSub, statusFilter);

        return trackers.stream()
                .map(tracker -> {
                    tracker.assertOwnedBy(validSub);
                    JobPosting job = jobPostingRepository.findById(tracker.getJobPostingId()).orElse(null);
                    MatchEvaluation eval = matchEvaluationRepository
                            .findByJobPostingIdAndCandidateProfileId(
                                    tracker.getJobPostingId(),
                                    tracker.getCandidateProfileId()
                            )
                            .orElse(null);
                    return new ApplicationWithJob(tracker, job, eval);
                })
                .toList();
    }

    @Transactional
    public ApplicationWithJob updateApplication(
            String keycloakSub,
            UUID applicationId,
            ApplicationStatus newStatus,
            String notes
    ) {
        String validSub = requireKeycloakSub(keycloakSub);
        if (applicationId == null) {
            throw new InvalidDomainValueException("applicationId must not be null");
        }
        if (newStatus == null && notes == null) {
            throw new InvalidDomainValueException("At least one of status or notes must be provided");
        }

        ApplicationTracker tracker = applicationTrackerRepository.findById(applicationId)
                .orElseThrow(() -> new EntityNotFoundException("ApplicationTracker", applicationId));

        // Strict IDOR protection: fails with UnauthorizedAccessException (403 Forbidden) if owned by another user
        tracker.assertOwnedBy(validSub);

        ApplicationStatus targetStatus = newStatus != null ? newStatus : tracker.getStatus();
        tracker.moveTo(targetStatus, notes, clock.instant());

        ApplicationTracker saved = applicationTrackerRepository.save(tracker);
        JobPosting job = jobPostingRepository.findById(saved.getJobPostingId()).orElse(null);
        MatchEvaluation eval = matchEvaluationRepository
                .findByJobPostingIdAndCandidateProfileId(saved.getJobPostingId(), saved.getCandidateProfileId())
                .orElse(null);

        return new ApplicationWithJob(saved, job, eval);
    }

    private static String requireKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new InvalidDomainValueException("Authenticated Keycloak subject (sub) must not be blank");
        }
        return keycloakSub.trim();
    }
}
