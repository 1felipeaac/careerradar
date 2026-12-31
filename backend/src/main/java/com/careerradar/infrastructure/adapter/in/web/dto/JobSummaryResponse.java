package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobWithMatch;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record JobSummaryResponse(
        UUID id,
        String source,
        String title,
        String company,
        String location,
        String sourceUrl,
        JobMarket market,
        WorkModel workModel,
        ContractType contractType,
        EnglishRequirement englishRequirement,
        SeniorityLevel seniorityLevel,
        SalaryRangeResponse salaryRange,
        Set<String> tags,
        JobStatus status,
        Instant publishedAt,
        Instant ingestedAt,
        Integer totalScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        UUID applicationId,
        ApplicationStatus applicationStatus
) {
    public static JobSummaryResponse from(JobWithMatch item) {
        JobPosting job = item.jobPosting();
        MatchEvaluation eval = item.matchEvaluation();
        ApplicationTracker tracker = item.applicationTracker();

        return new JobSummaryResponse(
                job.getId(),
                job.getSource(),
                job.getTitle(),
                job.getCompany(),
                job.getLocation(),
                job.getSourceUrl(),
                job.getMarket(),
                job.getWorkModel(),
                job.getContractType(),
                job.getEnglishRequirement(),
                job.getSeniorityLevel(),
                SalaryRangeResponse.from(job.getSalaryRange()),
                job.getTags(),
                job.getStatus(),
                job.getPublishedAt(),
                job.getIngestedAt(),
                eval != null ? eval.getTotalScore().value() : null,
                eval != null ? eval.getMatchedSkills() : List.of(),
                eval != null ? eval.getMissingSkills() : List.of(),
                tracker != null ? tracker.getId() : null,
                tracker != null ? tracker.getStatus() : null
        );
    }
}
