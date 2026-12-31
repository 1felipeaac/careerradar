package com.careerradar.application.usecase;

import com.careerradar.application.service.AlertStatusPersistenceService;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Idempotent use case that dispatches high-match notifications (Email, WhatsApp, Telegram, or Logging fallback)
 * and marks the MatchEvaluation as alertSent=true.
 */
@Service
public class SendHighMatchAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendHighMatchAlertUseCase.class);

    private final MatchEvaluationRepository matchEvaluationRepository;
    private final JobPostingRepository jobPostingRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final AlertNotificationPort alertNotificationPort;
    private final AlertStatusPersistenceService alertStatusPersistenceService;

    public SendHighMatchAlertUseCase(
            MatchEvaluationRepository matchEvaluationRepository,
            JobPostingRepository jobPostingRepository,
            CandidateProfileRepository candidateProfileRepository,
            AlertNotificationPort alertNotificationPort,
            AlertStatusPersistenceService alertStatusPersistenceService
    ) {
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.alertNotificationPort = alertNotificationPort;
        this.alertStatusPersistenceService = alertStatusPersistenceService;
    }

    public boolean execute(UUID matchEvaluationId, UUID jobPostingId, UUID candidateProfileId) {
        if (matchEvaluationId == null || jobPostingId == null || candidateProfileId == null) {
            throw new InvalidDomainValueException(
                    "matchEvaluationId, jobPostingId, and candidateProfileId must all be non-null"
            );
        }

        MatchEvaluation evaluation = matchEvaluationRepository.findById(matchEvaluationId)
                .orElseThrow(() -> new EntityNotFoundException("MatchEvaluation", matchEvaluationId));

        if (evaluation.isAlertSent()) {
            log.info("Alert already sent for MatchEvaluation {}; skipping duplicate notification", matchEvaluationId);
            return false;
        }

        JobPosting jobPosting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new EntityNotFoundException("JobPosting", jobPostingId));

        CandidateProfile profile = candidateProfileRepository.findById(candidateProfileId)
                .orElseThrow(() -> new EntityNotFoundException("CandidateProfile", candidateProfileId));

        alertNotificationPort.sendHighMatchAlert(jobPosting, evaluation, profile);
        alertStatusPersistenceService.markAlertSent(evaluation);

        log.info("High-match alert delivered for evaluation {} (job={}, candidate={}, score={})",
                matchEvaluationId, jobPostingId, candidateProfileId, evaluation.getTotalScore().value());
        return true;
    }
}
