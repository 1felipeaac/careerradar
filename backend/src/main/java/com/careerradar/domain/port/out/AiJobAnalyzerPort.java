package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;

public interface AiJobAnalyzerPort {

    AiJobAnalysisResult analyze(JobPosting jobPosting, CandidateProfile candidateProfile);
}
