package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record CandidateProfileResponse(
        UUID id,
        String fullName,
        String email,
        String headline,
        SeniorityLevel seniorityLevel,
        int yearsOfExperience,
        String location,
        Set<String> skills,
        Set<JobMarket> targetMarkets,
        Set<ContractType> acceptedContracts,
        Set<WorkModel> acceptedWorkModels,
        EnglishRequirement currentEnglishLevel,
        BigDecimal minSalaryBrl,
        BigDecimal minSalaryUsd,
        int matchAlertThreshold,
        String resumeS3Key,
        boolean hasResume,
        Instant createdAt,
        Instant updatedAt
) {
    public static CandidateProfileResponse from(CandidateProfile profile) {
        return new CandidateProfileResponse(
                profile.getId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getHeadline(),
                profile.getSeniorityLevel(),
                profile.getYearsOfExperience(),
                profile.getLocation(),
                profile.getSkills(),
                profile.getTargetMarkets(),
                profile.getAcceptedContracts(),
                profile.getAcceptedWorkModels(),
                profile.getCurrentEnglishLevel(),
                profile.getMinSalaryBrl(),
                profile.getMinSalaryUsd(),
                profile.getMatchAlertThreshold(),
                profile.getResumeS3Key(),
                profile.getResumeS3Key() != null && !profile.getResumeS3Key().isBlank(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
