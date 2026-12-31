package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchScoreTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 50, 75, 99, 100})
    void shouldAcceptScoresBetweenZeroAndHundred(int value) {
        MatchScore score = MatchScore.of(value);
        assertThat(score.value()).isEqualTo(value);
    }

    @ParameterizedTest
    @ValueSource(ints = {-100, -1, 101, 250})
    void shouldRejectScoresOutsideZeroToHundredRange(int invalidValue) {
        assertThatThrownBy(() -> MatchScore.of(invalidValue))
                .isInstanceOf(InvalidDomainValueException.class)
                .hasMessageContaining("between 0 and 100");
    }

    @Test
    void shouldCheckHighMatchAgainstDefaultAndCustomThresholds() {
        assertThat(MatchScore.of(74).isHighMatch()).isFalse();
        assertThat(MatchScore.of(75).isHighMatch()).isTrue();
        assertThat(MatchScore.of(85).isHighMatch(90)).isFalse();
        assertThat(MatchScore.of(90).isHighMatch(90)).isTrue();

        assertThatThrownBy(() -> MatchScore.of(80).isHighMatch(105))
                .isInstanceOf(InvalidDomainValueException.class);
    }
}
