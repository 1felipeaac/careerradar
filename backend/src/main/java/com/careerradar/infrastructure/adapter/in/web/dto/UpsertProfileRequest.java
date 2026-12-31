package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.UpsertProfileCommand;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

@Schema(description = "Payload to create or update the authenticated candidate's multi-market profile")
public record UpsertProfileRequest(
        @NotBlank(message = "fullName is required")
        @Size(max = 200, message = "fullName must be at most 200 characters")
        String fullName,

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email,

        @Size(max = 255, message = "headline must be at most 255 characters")
        String headline,

        @NotNull(message = "seniorityLevel is required")
        SeniorityLevel seniorityLevel,

        @Min(value = 0, message = "yearsOfExperience must be >= 0")
        @Max(value = 70, message = "yearsOfExperience must be <= 70")
        int yearsOfExperience,

        @Size(max = 150, message = "location must be at most 150 characters")
        String location,

        @NotNull(message = "skills must not be null")
        Set<@NotBlank(message = "skill entry must not be blank") String> skills,

        @NotEmpty(message = "targetMarkets must contain at least one market")
        Set<@NotNull(message = "targetMarket must not be null") JobMarket> targetMarkets,

        @NotEmpty(message = "acceptedContracts must contain at least one contract type")
        Set<@NotNull(message = "acceptedContract must not be null") ContractType> acceptedContracts,

        @NotEmpty(message = "acceptedWorkModels must contain at least one work model")
        Set<@NotNull(message = "acceptedWorkModel must not be null") WorkModel> acceptedWorkModels,

        @NotNull(message = "currentEnglishLevel is required")
        EnglishRequirement currentEnglishLevel,

        @DecimalMin(value = "0.00", message = "minSalaryBrl must be >= 0")
        BigDecimal minSalaryBrl,

        @DecimalMin(value = "0.00", message = "minSalaryUsd must be >= 0")
        BigDecimal minSalaryUsd,

        @Min(value = 0, message = "matchAlertThreshold must be between 0 and 100")
        @Max(value = 100, message = "matchAlertThreshold must be between 0 and 100")
        Integer matchAlertThreshold
) {
    public UpsertProfileCommand toCommand() {
        return new UpsertProfileCommand(
                fullName,
                email,
                headline,
                seniorityLevel,
                yearsOfExperience,
                location,
                skills,
                targetMarkets,
                acceptedContracts,
                acceptedWorkModels,
                currentEnglishLevel,
                minSalaryBrl,
                minSalaryUsd,
                matchAlertThreshold
        );
    }
}
