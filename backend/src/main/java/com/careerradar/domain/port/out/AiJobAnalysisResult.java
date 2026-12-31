package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.WorkModel;

import java.util.List;

/**
 * Pure domain contract for structured AI job analysis output.
 */
public record AiJobAnalysisResult(
        JobMarket market,
        WorkModel workModel,
        ContractType contractType,
        EnglishRequirement requiredEnglishLevel,
        SalaryRange salaryRange,
        MatchScore stackScore,
        MatchScore seniorityDomainScore,
        MatchScore eligibilitySalaryScore,
        MatchScore englishViabilityScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> redFlags,
        List<String> tailoringSuggestions,
        String summary,
        String modelUsed
) {
}
