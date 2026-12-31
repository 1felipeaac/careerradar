package com.careerradar.application.service;

import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Focused transactional helper for persisting alert delivery state without holding
 * a DB transaction open during external HTTP notification calls.
 */
@Service
public class AlertStatusPersistenceService {

    private final MatchEvaluationRepository matchEvaluationRepository;

    public AlertStatusPersistenceService(MatchEvaluationRepository matchEvaluationRepository) {
        this.matchEvaluationRepository = matchEvaluationRepository;
    }

    @Transactional
    public MatchEvaluation markAlertSent(MatchEvaluation evaluation) {
        evaluation.markAlertSent();
        return matchEvaluationRepository.save(evaluation);
    }
}
