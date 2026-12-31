package com.careerradar.application.dto;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;

public record ApplicationWithJob(
        ApplicationTracker application,
        JobPosting jobPosting,
        MatchEvaluation matchEvaluation
) {
}
