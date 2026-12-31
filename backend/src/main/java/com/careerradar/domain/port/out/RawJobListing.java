package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;

import java.time.Instant;
import java.util.Set;

/**
 * Pure domain representation of a job listing fetched from an external public job board.
 */
public record RawJobListing(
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
        SalaryRange salaryRange,
        Set<String> tags,
        Instant publishedAt,
        String rawPayloadJson
) {
}
