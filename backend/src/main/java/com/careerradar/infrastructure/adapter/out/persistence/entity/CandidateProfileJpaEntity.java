package com.careerradar.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "candidate_profiles")
public class CandidateProfileJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "keycloak_sub", nullable = false, unique = true, length = 128)
    private String keycloakSub;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "headline", length = 255)
    private String headline;

    @Column(name = "seniority_level", nullable = false, length = 32)
    private String seniorityLevel;

    @Column(name = "years_of_experience", nullable = false)
    private int yearsOfExperience;

    @Column(name = "location", length = 150)
    private String location;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skills", nullable = false, columnDefinition = "jsonb")
    private List<String> skills = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "target_markets", nullable = false, columnDefinition = "jsonb")
    private List<String> targetMarkets = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accepted_contracts", nullable = false, columnDefinition = "jsonb")
    private List<String> acceptedContracts = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accepted_work_models", nullable = false, columnDefinition = "jsonb")
    private List<String> acceptedWorkModels = new ArrayList<>();

    @Column(name = "current_english_level", nullable = false, length = 32)
    private String currentEnglishLevel;

    @Column(name = "min_salary_brl", precision = 12, scale = 2)
    private BigDecimal minSalaryBrl;

    @Column(name = "min_salary_usd", precision = 12, scale = 2)
    private BigDecimal minSalaryUsd;

    @Column(name = "match_alert_threshold", nullable = false)
    private int matchAlertThreshold;

    @Column(name = "resume_s3_key", length = 512)
    private String resumeS3Key;

    @Column(name = "resume_text", columnDefinition = "TEXT")
    private String resumeText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CandidateProfileJpaEntity() {
        // Required by JPA
    }

    public CandidateProfileJpaEntity(
            UUID id,
            String keycloakSub,
            String fullName,
            String email,
            String headline,
            String seniorityLevel,
            int yearsOfExperience,
            String location,
            List<String> skills,
            List<String> targetMarkets,
            List<String> acceptedContracts,
            List<String> acceptedWorkModels,
            String currentEnglishLevel,
            BigDecimal minSalaryBrl,
            BigDecimal minSalaryUsd,
            int matchAlertThreshold,
            String resumeS3Key,
            String resumeText,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.keycloakSub = keycloakSub;
        this.fullName = fullName;
        this.email = email;
        this.headline = headline;
        this.seniorityLevel = seniorityLevel;
        this.yearsOfExperience = yearsOfExperience;
        this.location = location;
        this.skills = skills != null ? new ArrayList<>(skills) : new ArrayList<>();
        this.targetMarkets = targetMarkets != null ? new ArrayList<>(targetMarkets) : new ArrayList<>();
        this.acceptedContracts = acceptedContracts != null ? new ArrayList<>(acceptedContracts) : new ArrayList<>();
        this.acceptedWorkModels = acceptedWorkModels != null ? new ArrayList<>(acceptedWorkModels) : new ArrayList<>();
        this.currentEnglishLevel = currentEnglishLevel;
        this.minSalaryBrl = minSalaryBrl;
        this.minSalaryUsd = minSalaryUsd;
        this.matchAlertThreshold = matchAlertThreshold;
        this.resumeS3Key = resumeS3Key;
        this.resumeText = resumeText;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getKeycloakSub() {
        return keycloakSub;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getHeadline() {
        return headline;
    }

    public String getSeniorityLevel() {
        return seniorityLevel;
    }

    public int getYearsOfExperience() {
        return yearsOfExperience;
    }

    public String getLocation() {
        return location;
    }

    public List<String> getSkills() {
        return skills;
    }

    public List<String> getTargetMarkets() {
        return targetMarkets;
    }

    public List<String> getAcceptedContracts() {
        return acceptedContracts;
    }

    public List<String> getAcceptedWorkModels() {
        return acceptedWorkModels;
    }

    public String getCurrentEnglishLevel() {
        return currentEnglishLevel;
    }

    public BigDecimal getMinSalaryBrl() {
        return minSalaryBrl;
    }

    public BigDecimal getMinSalaryUsd() {
        return minSalaryUsd;
    }

    public int getMatchAlertThreshold() {
        return matchAlertThreshold;
    }

    public String getResumeS3Key() {
        return resumeS3Key;
    }

    public String getResumeText() {
        return resumeText;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
