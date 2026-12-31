package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;

public interface AlertNotificationPort {

    void sendHighMatchAlert(JobPosting jobPosting, MatchEvaluation evaluation, CandidateProfile profile);
}
