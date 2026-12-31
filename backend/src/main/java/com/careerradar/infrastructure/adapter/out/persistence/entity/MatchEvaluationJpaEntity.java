package com.careerradar.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "match_evaluations")
public class MatchEvaluationJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "job_posting_id", nullable = false)
    private UUID jobPostingId;

    @Column(name = "candidate_profile_id", nullable = false)
    private UUID candidateProfileId;

    @Column(name = "total_score", nullable = false)
    private int totalScore;

    @Column(name = "stack_score", nullable = false)
    private int stackScore;

    @Column(name = "seniority_domain_score", nullable = false)
    private int seniorityDomainScore;

    @Column(name = "eligibility_salary_score", nullable = false)
    private int eligibilitySalaryScore;

    @Column(name = "english_viability_score")
    private Integer englishViabilityScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_skills", nullable = false, columnDefinition = "jsonb")
    private List<String> matchedSkills = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "missing_skills", nullable = false, columnDefinition = "jsonb")
    private List<String> missingSkills = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "red_flags", nullable = false, columnDefinition = "jsonb")
    private List<String> redFlags = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tailoring_suggestions", nullable = false, columnDefinition = "jsonb")
    private List<String> tailoringSuggestions = new ArrayList<>();

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "ai_model_used", nullable = false, length = 100)
    private String aiModelUsed;

    @Column(name = "alert_sent", nullable = false)
    private boolean alertSent;

    @Column(name = "evaluated_at", nullable = false)
    private Instant evaluatedAt;

    protected MatchEvaluationJpaEntity() {
        // Required by JPA
    }

    public MatchEvaluationJpaEntity(
            UUID id,
            UUID jobPostingId,
            UUID candidateProfileId,
            int totalScore,
            int stackScore,
            int seniorityDomainScore,
            int eligibilitySalaryScore,
            Integer englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary,
            String aiModelUsed,
            boolean alertSent,
            Instant evaluatedAt
    ) {
        this.id = id;
        this.jobPostingId = jobPostingId;
        this.candidateProfileId = candidateProfileId;
        this.totalScore = totalScore;
        this.stackScore = stackScore;
        this.seniorityDomainScore = seniorityDomainScore;
        this.eligibilitySalaryScore = eligibilitySalaryScore;
        this.englishViabilityScore = englishViabilityScore;
        this.matchedSkills = matchedSkills != null ? new ArrayList<>(matchedSkills) : new ArrayList<>();
        this.missingSkills = missingSkills != null ? new ArrayList<>(missingSkills) : new ArrayList<>();
        this.redFlags = redFlags != null ? new ArrayList<>(redFlags) : new ArrayList<>();
        this.tailoringSuggestions = tailoringSuggestions != null ? new ArrayList<>(tailoringSuggestions) : new ArrayList<>();
        this.summary = summary;
        this.aiModelUsed = aiModelUsed;
        this.alertSent = alertSent;
        this.evaluatedAt = evaluatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getJobPostingId() {
        return jobPostingId;
    }

    public UUID getCandidateProfileId() {
        return candidateProfileId;
    }

    public int getTotalScore() {
        return totalScore;
    }

    public int getStackScore() {
        return stackScore;
    }

    public int getSeniorityDomainScore() {
        return seniorityDomainScore;
    }

    public int getEligibilitySalaryScore() {
        return eligibilitySalaryScore;
    }

    public Integer getEnglishViabilityScore() {
        return englishViabilityScore;
    }

    public List<String> getMatchedSkills() {
        return matchedSkills;
    }

    public List<String> getMissingSkills() {
        return missingSkills;
    }

    public List<String> getRedFlags() {
        return redFlags;
    }

    public List<String> getTailoringSuggestions() {
        return tailoringSuggestions;
    }

    public String getSummary() {
        return summary;
    }

    public String getAiModelUsed() {
        return aiModelUsed;
    }

    public boolean isAlertSent() {
        return alertSent;
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }
}
