package com.careerradar.domain.port.out;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobSortField;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SortDirection;
import com.careerradar.domain.model.vo.WorkModel;

public record JobSearchCriteria(
        JobMarket market,
        WorkModel workModel,
        ContractType contractType,
        EnglishRequirement englishLevel,
        Integer minScore,
        String skill,
        String search,
        JobSortField sortBy,
        SortDirection sortDirection,
        int page,
        int size,
        boolean includeArchived
) {
    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public JobSearchCriteria(
            JobMarket market,
            WorkModel workModel,
            ContractType contractType,
            EnglishRequirement englishLevel,
            Integer minScore,
            String skill,
            String search,
            JobSortField sortBy,
            SortDirection sortDirection,
            int page,
            int size
    ) {
        this(market, workModel, contractType, englishLevel, minScore, skill, search, sortBy, sortDirection, page, size, false);
    }

    public JobSearchCriteria {
        if (minScore != null && (minScore < MatchScore.MIN_VALUE || minScore > MatchScore.MAX_VALUE)) {
            throw new InvalidDomainValueException(
                    "minScore must be between %d and %d, got: %d".formatted(MatchScore.MIN_VALUE, MatchScore.MAX_VALUE, minScore)
            );
        }
        if (page < 0) {
            throw new InvalidDomainValueException("page must be >= 0, got: " + page);
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new InvalidDomainValueException("size must be between 1 and " + MAX_SIZE + ", got: " + size);
        }
        skill = (skill == null || skill.isBlank()) ? null : skill.trim();
        search = (search == null || search.isBlank()) ? null : search.trim();
        sortBy = sortBy != null ? sortBy : JobSortField.TOTAL_SCORE;
        sortDirection = sortDirection != null ? sortDirection : SortDirection.DESC;
    }
}
