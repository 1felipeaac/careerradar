package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobWithMatch;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record JobDetailResponse(
        UUID id,
        String source,
        String externalId,
        String title,
        String company,
        String location,
        String description,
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
        Instant updatedAt,
        MatchEvaluationResponse matchEvaluation,
        UUID applicationId,
        ApplicationStatus applicationStatus
) {
    public static JobDetailResponse from(JobWithMatch item) {
        JobPosting job = item.jobPosting();
        ApplicationTracker tracker = item.applicationTracker();

        return new JobDetailResponse(
                job.getId(),
                job.getSource(),
                job.getExternalId(),
                job.getTitle(),
                job.getCompany(),
                job.getLocation(),
                job.getDescription(),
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
                job.getUpdatedAt(),
                MatchEvaluationResponse.from(item.matchEvaluation()),
                tracker != null ? tracker.getId() : null,
                tracker != null ? tracker.getStatus() : null
        );
    }
}
