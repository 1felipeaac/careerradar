package com.careerradar.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "application_trackers")
public class ApplicationTrackerJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "candidate_profile_id", nullable = false, updatable = false)
    private UUID candidateProfileId;

    @Column(name = "owner_keycloak_sub", nullable = false, updatable = false, length = 128)
    private String ownerKeycloakSub;

    @Column(name = "job_posting_id", nullable = false, updatable = false)
    private UUID jobPostingId;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "applied_at")
    private Instant appliedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ApplicationTrackerJpaEntity() {
        // Required by JPA
    }

    public ApplicationTrackerJpaEntity(
            UUID id,
            UUID candidateProfileId,
            String ownerKeycloakSub,
            UUID jobPostingId,
            String status,
            String notes,
            Instant appliedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.candidateProfileId = candidateProfileId;
        this.ownerKeycloakSub = ownerKeycloakSub;
        this.jobPostingId = jobPostingId;
        this.status = status;
        this.notes = notes;
        this.appliedAt = appliedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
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

    public String getStatus() {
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
}
