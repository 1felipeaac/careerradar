package com.careerradar.application.service;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Transactional application service coordinating persistence of MatchEvaluation and JobPosting status transitions.
 * Keeps external AI HTTP calls outside open database transactions.
 */
@Service
public class JobEvaluationPersistenceService {

    private final JobPostingRepository jobPostingRepository;
    private final MatchEvaluationRepository matchEvaluationRepository;

    public JobEvaluationPersistenceService(
            JobPostingRepository jobPostingRepository,
            MatchEvaluationRepository matchEvaluationRepository
    ) {
        this.jobPostingRepository = jobPostingRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
    }

    @Transactional
    public MatchEvaluation saveEvaluationAndMarkJobEvaluated(
            JobPosting jobPosting,
            AiJobAnalysisResult aiResult,
            MatchEvaluation evaluation,
            Instant evaluatedAt
    ) {
        MatchEvaluation savedEvaluation = matchEvaluationRepository.save(evaluation);
        jobPosting.markEvaluated(
                aiResult.workModel(),
                aiResult.contractType(),
                aiResult.requiredEnglishLevel(),
                aiResult.salaryRange(),
                evaluatedAt
        );
        jobPostingRepository.save(jobPosting);
        return savedEvaluation;
    }

    @Transactional
    public JobPosting markJobRejectedByPrefilter(JobPosting jobPosting, Instant rejectedAt) {
        jobPosting.rejectByPrefilter(rejectedAt);
        return jobPostingRepository.save(jobPosting);
    }
}
