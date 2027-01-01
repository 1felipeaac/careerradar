package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.MatchScore;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchEvaluationTest {

    @Test
    void shouldCreateEvaluationCheckHighMatchAndMarkAlertSent() {
        MatchEvaluation evaluation = MatchEvaluation.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                MatchScore.of(84),
                MatchScore.of(90),
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(85),
                List.of("java", "spring boot"),
                List.of("kubernetes"),
                List.of(),
                List.of("Highlight RabbitMQ DLQ experience"),
                "Strong backend fit for LATAM remote role.",
                "gemini-helium",
                Instant.parse("2026-01-10T12:00:00Z")
        );

        assertThat(evaluation.isHighMatch(75)).isTrue();
        assertThat(evaluation.isHighMatch(90)).isFalse();
        assertThat(evaluation.isAlertSent()).isFalse();
        assertThat(evaluation.getMatchedSkills()).containsExactly("java", "spring boot");
        assertThat(evaluation.getAiModelUsed()).isEqualTo("gemini-helium");

        evaluation.markAlertSent();
        assertThat(evaluation.isAlertSent()).isTrue();

        Instant recalculatedAt = Instant.parse("2026-01-12T12:00:00Z");
        MatchEvaluation recalculated = evaluation.recalculate(
                MatchScore.of(91),
                MatchScore.of(95),
                MatchScore.of(88),
                MatchScore.of(90),
                MatchScore.of(90),
                List.of("java", "spring boot", "aws"),
                List.of(),
                List.of(),
                List.of("Keep AWS highlights concise"),
                "Updated strong fit after profile refresh.",
                "gemini-helium",
                recalculatedAt
        );

        assertThat(recalculated.getId()).isEqualTo(evaluation.getId());
        assertThat(recalculated.getJobPostingId()).isEqualTo(evaluation.getJobPostingId());
        assertThat(recalculated.getCandidateProfileId()).isEqualTo(evaluation.getCandidateProfileId());
        assertThat(recalculated.isAlertSent()).isTrue();
        assertThat(recalculated.getTotalScore().value()).isEqualTo(91);
        assertThat(recalculated.getEvaluatedAt()).isEqualTo(recalculatedAt);
    }

    @Test
    void shouldRejectMissingRequiredFields() {
        assertThatThrownBy(() -> MatchEvaluation.create(
                null,
                UUID.randomUUID(),
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(80),
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                "gemini-helium",
                Instant.now()
        )).isInstanceOf(InvalidDomainValueException.class);

        assertThatThrownBy(() -> MatchEvaluation.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(80),
                MatchScore.of(80),
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                " ",
                Instant.now()
        )).isInstanceOf(InvalidDomainValueException.class);
    }
}
