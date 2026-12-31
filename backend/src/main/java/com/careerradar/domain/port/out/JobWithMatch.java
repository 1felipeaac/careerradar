package com.careerradar.domain.port.out;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;

public record JobWithMatch(
        JobPosting jobPosting,
        MatchEvaluation matchEvaluation,
        ApplicationTracker applicationTracker
) {
    public JobWithMatch {
        if (jobPosting == null) {
            throw new InvalidDomainValueException("JobWithMatch jobPosting must not be null");
        }
    }
}
