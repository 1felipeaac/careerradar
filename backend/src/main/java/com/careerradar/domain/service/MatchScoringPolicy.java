package com.careerradar.domain.service;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure domain scoring policy implementing the multi-market weighted match formula:
 * - NATIONAL_BR: 50% Stack + 30% Seniority/Domain + 20% Regime/Model/Salary.
 * - INTERNATIONAL: 45% Stack + 25% Seniority/Domain + 20% Eligibility/Salary + 10% English Viability.
 */
public class MatchScoringPolicy {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private static final BigDecimal BR_STACK_WEIGHT = BigDecimal.valueOf(50);
    private static final BigDecimal BR_SENIORITY_WEIGHT = BigDecimal.valueOf(30);
    private static final BigDecimal BR_ELIGIBILITY_WEIGHT = BigDecimal.valueOf(20);

    private static final BigDecimal INTL_STACK_WEIGHT = BigDecimal.valueOf(45);
    private static final BigDecimal INTL_SENIORITY_WEIGHT = BigDecimal.valueOf(25);
    private static final BigDecimal INTL_ELIGIBILITY_WEIGHT = BigDecimal.valueOf(20);
    private static final BigDecimal INTL_ENGLISH_WEIGHT = BigDecimal.valueOf(10);

    public MatchScore calculateTotalScore(
            JobMarket market,
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore
    ) {
        if (market == null) {
            throw new InvalidDomainValueException("JobMarket must not be null");
        }
        if (stackScore == null) {
            throw new InvalidDomainValueException("stackScore must not be null");
        }
        if (seniorityDomainScore == null) {
            throw new InvalidDomainValueException("seniorityDomainScore must not be null");
        }
        if (eligibilitySalaryScore == null) {
            throw new InvalidDomainValueException("eligibilitySalaryScore must not be null");
        }

        return switch (market) {
            case NATIONAL_BR -> calculateNationalBrScore(stackScore, seniorityDomainScore, eligibilitySalaryScore);
            case INTERNATIONAL -> calculateInternationalScore(
                    stackScore,
                    seniorityDomainScore,
                    eligibilitySalaryScore,
                    englishViabilityScore
            );
        };
    }

    /**
     * Deterministic fallback / baseline calculation of English viability score (0..100)
     * based on the proficiency gap between required and candidate English levels.
     */
    public MatchScore calculateEnglishViabilityScore(
            EnglishRequirement requiredLevel,
            EnglishRequirement candidateLevel
    ) {
        if (requiredLevel == null || requiredLevel == EnglishRequirement.NONE_PT_BR
                || requiredLevel == EnglishRequirement.UNSPECIFIED) {
            return MatchScore.of(100);
        }
        if (requiredLevel.isSatisfiedBy(candidateLevel)) {
            return MatchScore.of(100);
        }
        int candidateRank = candidateLevel != null ? candidateLevel.proficiencyRank() : 0;
        int gap = requiredLevel.proficiencyRank() - candidateRank;
        return switch (gap) {
            case 1 -> MatchScore.of(60);
            case 2 -> MatchScore.of(25);
            default -> MatchScore.of(0);
        };
    }

    private MatchScore calculateNationalBrScore(
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore
    ) {
        BigDecimal weightedSum = BigDecimal.valueOf(stackScore.value()).multiply(BR_STACK_WEIGHT)
                .add(BigDecimal.valueOf(seniorityDomainScore.value()).multiply(BR_SENIORITY_WEIGHT))
                .add(BigDecimal.valueOf(eligibilitySalaryScore.value()).multiply(BR_ELIGIBILITY_WEIGHT));

        int total = weightedSum.divide(HUNDRED, 0, RoundingMode.HALF_UP).intValueExact();
        return MatchScore.of(total);
    }

    private MatchScore calculateInternationalScore(
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore
    ) {
        if (englishViabilityScore == null) {
            throw new InvalidDomainValueException("englishViabilityScore is required for INTERNATIONAL market");
        }
        BigDecimal weightedSum = BigDecimal.valueOf(stackScore.value()).multiply(INTL_STACK_WEIGHT)
                .add(BigDecimal.valueOf(seniorityDomainScore.value()).multiply(INTL_SENIORITY_WEIGHT))
                .add(BigDecimal.valueOf(eligibilitySalaryScore.value()).multiply(INTL_ELIGIBILITY_WEIGHT))
                .add(BigDecimal.valueOf(englishViabilityScore.value()).multiply(INTL_ENGLISH_WEIGHT));

        int total = weightedSum.divide(HUNDRED, 0, RoundingMode.HALF_UP).intValueExact();
        return MatchScore.of(total);
    }
}
