package com.careerradar.application.dto;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;

import java.math.BigDecimal;
import java.util.Set;

public record UpsertProfileCommand(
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
        Integer matchAlertThreshold
) {
}
