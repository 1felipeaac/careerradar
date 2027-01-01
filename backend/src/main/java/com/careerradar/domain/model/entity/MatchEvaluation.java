package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.MatchScore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root storing the structured hybrid match evaluation of a JobPosting for a CandidateProfile.
 */
public class MatchEvaluation {

    private final UUID id;
    private final UUID jobPostingId;
    private final UUID candidateProfileId;
    private final MatchScore totalScore;
    private final MatchScore stackScore;
    private final MatchScore seniorityDomainScore;
    private final MatchScore eligibilitySalaryScore;
    private final MatchScore englishViabilityScore;
    private final List<String> matchedSkills;
    private final List<String> missingSkills;
    private final List<String> redFlags;
    private final List<String> tailoringSuggestions;
    private final String summary;
    private final String aiModelUsed;
    private boolean alertSent;
    private final Instant evaluatedAt;

    private MatchEvaluation(
            UUID id,
            UUID jobPostingId,
            UUID candidateProfileId,
            MatchScore totalScore,
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary,
            String aiModelUsed,
            boolean alertSent,
            Instant evaluatedAt
    ) {
        this.id = requireNonNull(id, "MatchEvaluation id must not be null");
        this.jobPostingId = requireNonNull(jobPostingId, "MatchEvaluation jobPostingId must not be null");
        this.candidateProfileId = requireNonNull(candidateProfileId, "MatchEvaluation candidateProfileId must not be null");
        this.totalScore = requireNonNull(totalScore, "MatchEvaluation totalScore must not be null");
        this.stackScore = requireNonNull(stackScore, "MatchEvaluation stackScore must not be null");
        this.seniorityDomainScore = requireNonNull(seniorityDomainScore, "MatchEvaluation seniorityDomainScore must not be null");
        this.eligibilitySalaryScore = requireNonNull(eligibilitySalaryScore, "MatchEvaluation eligibilitySalaryScore must not be null");
        this.englishViabilityScore = englishViabilityScore;
        this.matchedSkills = copyStrings(matchedSkills);
        this.missingSkills = copyStrings(missingSkills);
        this.redFlags = copyStrings(redFlags);
        this.tailoringSuggestions = copyStrings(tailoringSuggestions);
        this.summary = (summary == null || summary.isBlank()) ? null : summary.trim();
        this.aiModelUsed = requireNonBlank(aiModelUsed, "MatchEvaluation aiModelUsed must not be null or blank");
        this.alertSent = alertSent;
        this.evaluatedAt = requireNonNull(evaluatedAt, "MatchEvaluation evaluatedAt must not be null");
    }

    public static MatchEvaluation create(
            UUID jobPostingId,
            UUID candidateProfileId,
            MatchScore totalScore,
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary,
            String aiModelUsed,
            Instant evaluatedAt
    ) {
        Instant timestamp = evaluatedAt != null ? evaluatedAt : Instant.now();
        return new MatchEvaluation(
                UUID.randomUUID(),
                jobPostingId,
                candidateProfileId,
                totalScore,
                stackScore,
                seniorityDomainScore,
                eligibilitySalaryScore,
                englishViabilityScore,
                matchedSkills,
                missingSkills,
                redFlags,
                tailoringSuggestions,
                summary,
                aiModelUsed,
                false,
                timestamp
        );
    }

    public static MatchEvaluation reconstitute(
            UUID id,
            UUID jobPostingId,
            UUID candidateProfileId,
            MatchScore totalScore,
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary,
            String aiModelUsed,
            boolean alertSent,
            Instant evaluatedAt
    ) {
        return new MatchEvaluation(
                id,
                jobPostingId,
                candidateProfileId,
                totalScore,
                stackScore,
                seniorityDomainScore,
                eligibilitySalaryScore,
                englishViabilityScore,
                matchedSkills,
                missingSkills,
                redFlags,
                tailoringSuggestions,
                summary,
                aiModelUsed,
                alertSent,
                evaluatedAt
        );
    }

    public boolean isHighMatch(int threshold) {
        return totalScore.isHighMatch(threshold);
    }

    public MatchEvaluation recalculate(
            MatchScore totalScore,
            MatchScore stackScore,
            MatchScore seniorityDomainScore,
            MatchScore eligibilitySalaryScore,
            MatchScore englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary,
            String aiModelUsed,
            Instant evaluatedAt
    ) {
        Instant timestamp = evaluatedAt != null ? evaluatedAt : Instant.now();
        return new MatchEvaluation(
                this.id,
                this.jobPostingId,
                this.candidateProfileId,
                totalScore,
                stackScore,
                seniorityDomainScore,
                eligibilitySalaryScore,
                englishViabilityScore,
                matchedSkills,
                missingSkills,
                redFlags,
                tailoringSuggestions,
                summary,
                aiModelUsed,
                this.alertSent,
                timestamp
        );
    }

    public void markAlertSent() {
        this.alertSent = true;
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

    public MatchScore getTotalScore() {
        return totalScore;
    }

    public MatchScore getStackScore() {
        return stackScore;
    }

    public MatchScore getSeniorityDomainScore() {
        return seniorityDomainScore;
    }

    public MatchScore getEligibilitySalaryScore() {
        return eligibilitySalaryScore;
    }

    public MatchScore getEnglishViabilityScore() {
        return englishViabilityScore;
    }

    public List<String> getMatchedSkills() {
        return Collections.unmodifiableList(matchedSkills);
    }

    public List<String> getMissingSkills() {
        return Collections.unmodifiableList(missingSkills);
    }

    public List<String> getRedFlags() {
        return Collections.unmodifiableList(redFlags);
    }

    public List<String> getTailoringSuggestions() {
        return Collections.unmodifiableList(tailoringSuggestions);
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

    private static List<String> copyStrings(List<String> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = new ArrayList<>();
        for (String item : items) {
            if (item != null && !item.isBlank()) {
                cleaned.add(item.trim());
            }
        }
        return cleaned;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MatchEvaluation that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
