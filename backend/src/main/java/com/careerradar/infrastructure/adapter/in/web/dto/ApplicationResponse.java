package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.ApplicationWithJob;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.WorkModel;

import java.time.Instant;
import java.util.UUID;

public record ApplicationResponse(
        UUID id,
        UUID jobPostingId,
        String jobTitle,
        String company,
        JobMarket market,
        WorkModel workModel,
        ContractType contractType,
        String sourceUrl,
        Integer totalScore,
        ApplicationStatus status,
        String notes,
        Instant appliedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static ApplicationResponse from(ApplicationWithJob item) {
        ApplicationTracker tracker = item.application();
        JobPosting job = item.jobPosting();
        MatchEvaluation eval = item.matchEvaluation();

        return new ApplicationResponse(
                tracker.getId(),
                tracker.getJobPostingId(),
                job != null ? job.getTitle() : null,
                job != null ? job.getCompany() : null,
                job != null ? job.getMarket() : null,
                job != null ? job.getWorkModel() : null,
                job != null ? job.getContractType() : null,
                job != null ? job.getSourceUrl() : null,
                eval != null ? eval.getTotalScore().value() : null,
                tracker.getStatus(),
                tracker.getNotes(),
                tracker.getAppliedAt(),
                tracker.getCreatedAt(),
                tracker.getUpdatedAt()
        );
    }
}
