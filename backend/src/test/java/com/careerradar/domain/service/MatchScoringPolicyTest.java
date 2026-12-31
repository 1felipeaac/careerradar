package com.careerradar.domain.service;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchScoringPolicyTest {

    private final MatchScoringPolicy policy = new MatchScoringPolicy();

    @Test
    void shouldCalculateNationalBrWeightedScore50Stack30Seniority20RegimeSalary() {
        // 80*0.50 + 70*0.30 + 90*0.20 = 40 + 21 + 18 = 79
        MatchScore total = policy.calculateTotalScore(
                JobMarket.NATIONAL_BR,
                MatchScore.of(80),
                MatchScore.of(70),
                MatchScore.of(90),
                null
        );

        assertThat(total.value()).isEqualTo(79);
        assertThat(total.isHighMatch()).isTrue();
    }

    @Test
    void shouldIgnoreEnglishScoreWeightForNationalBrCltPtBrScenario() {
        // 90*0.50 + 85*0.30 + 75*0.20 = 45 + 25.5 + 15 = 85.5 -> HALF_UP = 86
        MatchScore withNullEnglish = policy.calculateTotalScore(
                JobMarket.NATIONAL_BR,
                MatchScore.of(90),
                MatchScore.of(85),
                MatchScore.of(75),
                null
        );
        MatchScore withLowEnglish = policy.calculateTotalScore(
                JobMarket.NATIONAL_BR,
                MatchScore.of(90),
                MatchScore.of(85),
                MatchScore.of(75),
                MatchScore.of(10)
        );

        assertThat(withNullEnglish.value()).isEqualTo(86);
        assertThat(withLowEnglish.value()).isEqualTo(86);
    }

    @Test
    void shouldCalculateInternationalWeightedScore45Stack25Seniority20Eligibility10English() {
        // LATAM B2 candidate matching B2 role:
        // 88*0.45 + 80*0.25 + 85*0.20 + 95*0.10 = 39.6 + 20.0 + 17.0 + 9.5 = 86.1 -> 86
        MatchScore total = policy.calculateTotalScore(
                JobMarket.INTERNATIONAL,
                MatchScore.of(88),
                MatchScore.of(80),
                MatchScore.of(85),
                MatchScore.of(95)
        );

        assertThat(total.value()).isEqualTo(86);
    }

    @Test
    void shouldRoundHalfUpDeterministicallyForInternationalMarket() {
        // 75*0.45 + 75*0.25 + 70*0.20 + 60*0.10 = 33.75 + 18.75 + 14.0 + 6.0 = 72.5 -> 73
        MatchScore total = policy.calculateTotalScore(
                JobMarket.INTERNATIONAL,
                MatchScore.of(75),
                MatchScore.of(75),
                MatchScore.of(70),
                MatchScore.of(60)
        );

        assertThat(total.value()).isEqualTo(73);
        assertThat(total.isHighMatch(75)).isFalse();
    }

    @Test
    void shouldRequireEnglishViabilityScoreForInternationalMarket() {
        assertThatThrownBy(() -> policy.calculateTotalScore(
                JobMarket.INTERNATIONAL,
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(80),
                null
        ))
                .isInstanceOf(InvalidDomainValueException.class)
                .hasMessageContaining("englishViabilityScore");
    }

    @Test
    void shouldComputeDeterministicEnglishViabilityScoreByProficiencyGap() {
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.B2, EnglishRequirement.B2).value())
                .isEqualTo(100);
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.B2, EnglishRequirement.C1_FLUENT).value())
                .isEqualTo(100);
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.C1_FLUENT, EnglishRequirement.B2).value())
                .isEqualTo(60);
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.C1_FLUENT, EnglishRequirement.B1).value())
                .isEqualTo(25);
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.C1_FLUENT, EnglishRequirement.NONE_PT_BR).value())
                .isEqualTo(0);
        assertThat(policy.calculateEnglishViabilityScore(EnglishRequirement.NONE_PT_BR, EnglishRequirement.NONE_PT_BR).value())
                .isEqualTo(100);
    }
}
