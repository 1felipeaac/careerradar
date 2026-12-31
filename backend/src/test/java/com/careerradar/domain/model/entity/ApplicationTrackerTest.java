package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.vo.ApplicationStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApplicationTrackerTest {

    @Test
    void shouldSaveTrackStatusTransitionsAndRecordAppliedAtOnce() {
        Instant t0 = Instant.parse("2026-01-10T10:00:00Z");
        Instant t1 = Instant.parse("2026-01-11T10:00:00Z");
        Instant t2 = Instant.parse("2026-01-14T15:00:00Z");

        ApplicationTracker tracker = ApplicationTracker.saveForLater(
                UUID.randomUUID(),
                "keycloak-sub-123",
                UUID.randomUUID(),
                "Interesting Java role",
                t0
        );

        assertThat(tracker.getStatus()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(tracker.getAppliedAt()).isNull();

        tracker.moveTo(ApplicationStatus.APPLIED, "Submitted tailored CV", t1);
        assertThat(tracker.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(tracker.getAppliedAt()).isEqualTo(t1);
        assertThat(tracker.getNotes()).isEqualTo("Submitted tailored CV");

        tracker.moveTo(ApplicationStatus.INTERVIEW, "Tech screen scheduled", t2);
        assertThat(tracker.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(tracker.getAppliedAt()).isEqualTo(t1);
        assertThat(tracker.getUpdatedAt()).isEqualTo(t2);
    }

    @Test
    void shouldEnforceOwnershipValidationAndRejectNullStatus() {
        ApplicationTracker tracker = ApplicationTracker.saveForLater(
                UUID.randomUUID(),
                "owner-sub",
                UUID.randomUUID(),
                null,
                Instant.now()
        );

        assertThatCode(() -> tracker.assertOwnedBy("owner-sub")).doesNotThrowAnyException();
        assertThatThrownBy(() -> tracker.assertOwnedBy("attacker-sub"))
                .isInstanceOf(UnauthorizedAccessException.class);
        assertThatThrownBy(() -> tracker.moveTo(null, "note", Instant.now()))
                .isInstanceOf(InvalidDomainValueException.class);
    }
}
