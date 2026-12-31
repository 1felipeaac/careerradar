package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.vo.ApplicationStatus;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root tracking a candidate's application pipeline (Kanban) for a specific JobPosting.
 * Ownership is validated via Keycloak JWT 'sub' to guarantee zero IDOR.
 */
public class ApplicationTracker {

    private final UUID id;
    private final UUID candidateProfileId;
    private final String ownerKeycloakSub;
    private final UUID jobPostingId;
    private ApplicationStatus status;
    private String notes;
    private Instant appliedAt;
    private final Instant createdAt;
    private Instant updatedAt;

    private ApplicationTracker(
            UUID id,
            UUID candidateProfileId,
            String ownerKeycloakSub,
            UUID jobPostingId,
            ApplicationStatus status,
            String notes,
            Instant appliedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = requireNonNull(id, "ApplicationTracker id must not be null");
        this.candidateProfileId = requireNonNull(candidateProfileId, "ApplicationTracker candidateProfileId must not be null");
        this.ownerKeycloakSub = requireNonBlank(ownerKeycloakSub, "ApplicationTracker ownerKeycloakSub must not be null or blank");
        this.jobPostingId = requireNonNull(jobPostingId, "ApplicationTracker jobPostingId must not be null");
        this.status = requireNonNull(status, "ApplicationTracker status must not be null");
        this.notes = normalizeOptional(notes);
        this.appliedAt = appliedAt;
        this.createdAt = requireNonNull(createdAt, "ApplicationTracker createdAt must not be null");
        this.updatedAt = requireNonNull(updatedAt, "ApplicationTracker updatedAt must not be null");
    }

    public static ApplicationTracker saveForLater(
            UUID candidateProfileId,
            String ownerKeycloakSub,
            UUID jobPostingId,
            String notes,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        return new ApplicationTracker(
                UUID.randomUUID(),
                candidateProfileId,
                ownerKeycloakSub,
                jobPostingId,
                ApplicationStatus.SAVED,
                notes,
                null,
                timestamp,
                timestamp
        );
    }

    public static ApplicationTracker reconstitute(
            UUID id,
            UUID candidateProfileId,
            String ownerKeycloakSub,
            UUID jobPostingId,
            ApplicationStatus status,
            String notes,
            Instant appliedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new ApplicationTracker(
                id,
                candidateProfileId,
                ownerKeycloakSub,
                jobPostingId,
                status,
                notes,
                appliedAt,
                createdAt,
                updatedAt
        );
    }

    public void assertOwnedBy(String requesterKeycloakSub) {
        if (requesterKeycloakSub == null || !this.ownerKeycloakSub.equals(requesterKeycloakSub)) {
            throw new UnauthorizedAccessException("ApplicationTracker");
        }
    }

    public void moveTo(ApplicationStatus newStatus, String updatedNotes, Instant now) {
        ApplicationStatus targetStatus = requireNonNull(newStatus, "Target application status must not be null");
        Instant timestamp = requireNonNull(now, "Update timestamp must not be null");

        this.status = targetStatus;
        if (updatedNotes != null) {
            this.notes = normalizeOptional(updatedNotes);
        }
        if (targetStatus == ApplicationStatus.APPLIED && this.appliedAt == null) {
            this.appliedAt = timestamp;
        }
        this.updatedAt = timestamp;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCandidateProfileId() {
        return candidateProfileId;
    }

    public String getOwnerKeycloakSub() {
        return ownerKeycloakSub;
    }

    public UUID getJobPostingId() {
        return jobPostingId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private static <T> T requireNonNull(T value, String message) {
        if (value == null) {
            throw new InvalidDomainValueException(message);
        }
        return value;
    }

    private static String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidDomainValueException(message);
        }
        return value.trim();
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ApplicationTracker that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
