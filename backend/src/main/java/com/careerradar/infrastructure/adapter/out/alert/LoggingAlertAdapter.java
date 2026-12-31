package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AlertNotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development fallback AlertNotificationPort that logs formatted high-match alerts
 * when the selected alert provider (Email, WhatsApp, Telegram) is not configured or LOG is selected.
 */
public class LoggingAlertAdapter implements AlertNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingAlertAdapter.class);

    @Override
    public void sendHighMatchAlert(JobPosting jobPosting, MatchEvaluation evaluation, CandidateProfile profile) {
        String message = HighMatchAlertMessageFormatter.format(jobPosting, evaluation);
        log.info("HIGH MATCH ALERT [fallback=logging, candidate={}]:\n{}", profile.getEmail(), message);
    }
}
