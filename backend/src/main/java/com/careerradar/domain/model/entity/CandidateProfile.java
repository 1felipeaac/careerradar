package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Aggregate root representing a candidate's multi-market career profile and matching preferences.
 * Ownership is strictly bound to Keycloak JWT 'sub' to prevent IDOR.
 */
public class CandidateProfile {

    private final UUID id;
    private final String keycloakSub;
    private String fullName;
    private String email;
    private String headline;
    private SeniorityLevel seniorityLevel;
    private int yearsOfExperience;
    private String location;
    private Set<String> skills;
    private Set<JobMarket> targetMarkets;
    private Set<ContractType> acceptedContracts;
    private Set<WorkModel> acceptedWorkModels;
    private EnglishRequirement currentEnglishLevel;
    private BigDecimal minSalaryBrl;
    private BigDecimal minSalaryUsd;
    private int matchAlertThreshold;
    private String resumeS3Key;
    private String resumeText;
    private final Instant createdAt;
    private Instant updatedAt;

    private CandidateProfile(
            UUID id,
            String keycloakSub,
            String fullName,
            String email,
            String headline,
            SeniorityLevel seniorityLevel,
            int yearsOfExperience,
            String location,
            Set<String> skills,
            Set<JobMarket> targetMarkets,
            Set<ContractType> acceptedContracts,
            Set<WorkModel> acceptedWorkModels,
            EnglishRequirement currentEnglishLevel,
            BigDecimal minSalaryBrl,
            BigDecimal minSalaryUsd,
            int matchAlertThreshold,
            String resumeS3Key,
            String resumeText,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = requireNonNull(id, "CandidateProfile id must not be null");
        this.keycloakSub = requireNonBlank(keycloakSub, "CandidateProfile keycloakSub must not be null or blank");
        this.fullName = requireNonBlank(fullName, "CandidateProfile fullName must not be null or blank");
        this.email = validateEmail(email);
        this.headline = normalizeOptional(headline);
        this.seniorityLevel = requireNonNull(seniorityLevel, "CandidateProfile seniorityLevel must not be null");
        this.yearsOfExperience = validateYearsOfExperience(yearsOfExperience);
        this.location = normalizeOptional(location);
        this.skills = normalizeSkills(skills);
        this.targetMarkets = copyNonEmptyEnumSet(targetMarkets, JobMarket.class, "targetMarkets");
        this.acceptedContracts = copyNonEmptyEnumSet(acceptedContracts, ContractType.class, "acceptedContracts");
        this.acceptedWorkModels = copyNonEmptyEnumSet(acceptedWorkModels, WorkModel.class, "acceptedWorkModels");
        this.currentEnglishLevel = requireNonNull(currentEnglishLevel, "CandidateProfile currentEnglishLevel must not be null");
        this.minSalaryBrl = normalizeOptionalSalary(minSalaryBrl, "minSalaryBrl");
        this.minSalaryUsd = normalizeOptionalSalary(minSalaryUsd, "minSalaryUsd");
        this.matchAlertThreshold = validateThreshold(matchAlertThreshold);
        this.resumeS3Key = normalizeOptional(resumeS3Key);
        this.resumeText = normalizeOptional(resumeText);
        this.createdAt = requireNonNull(createdAt, "CandidateProfile createdAt must not be null");
        this.updatedAt = requireNonNull(updatedAt, "CandidateProfile updatedAt must not be null");
    }

    public static CandidateProfile create(
            String keycloakSub,
            String fullName,
            String email,
            String headline,
            SeniorityLevel seniorityLevel,
            int yearsOfExperience,
            String location,
            Set<String> skills,
            Set<JobMarket> targetMarkets,
            Set<ContractType> acceptedContracts,
            Set<WorkModel> acceptedWorkModels,
            EnglishRequirement currentEnglishLevel,
            BigDecimal minSalaryBrl,
            BigDecimal minSalaryUsd,
            int matchAlertThreshold,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        return new CandidateProfile(
                UUID.randomUUID(),
                keycloakSub,
                fullName,
                email,
                headline,
                seniorityLevel,
                yearsOfExperience,
                location,
                skills,
                targetMarkets,
                acceptedContracts,
                acceptedWorkModels,
                currentEnglishLevel,
                minSalaryBrl,
                minSalaryUsd,
                matchAlertThreshold,
                null,
                null,
                timestamp,
                timestamp
        );
    }

    public static CandidateProfile reconstitute(
            UUID id,
            String keycloakSub,
            String fullName,
            String email,
            String headline,
            SeniorityLevel seniorityLevel,
            int yearsOfExperience,
            String location,
            Set<String> skills,
            Set<JobMarket> targetMarkets,
            Set<ContractType> acceptedContracts,
            Set<WorkModel> acceptedWorkModels,
            EnglishRequirement currentEnglishLevel,
            BigDecimal minSalaryBrl,
            BigDecimal minSalaryUsd,
            int matchAlertThreshold,
            String resumeS3Key,
            String resumeText,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new CandidateProfile(
                id,
                keycloakSub,
                fullName,
                email,
                headline,
                seniorityLevel,
                yearsOfExperience,
                location,
                skills,
                targetMarkets,
                acceptedContracts,
                acceptedWorkModels,
                currentEnglishLevel,
                minSalaryBrl,
                minSalaryUsd,
                matchAlertThreshold,
                resumeS3Key,
                resumeText,
                createdAt,
                updatedAt
        );
    }

    public void assertOwnedBy(String requesterKeycloakSub) {
        if (requesterKeycloakSub == null || !this.keycloakSub.equals(requesterKeycloakSub)) {
            throw new UnauthorizedAccessException("CandidateProfile");
        }
    }

    public void updatePreferences(
            String fullName,
            String headline,
            SeniorityLevel seniorityLevel,
            int yearsOfExperience,
            String location,
            Set<String> skills,
            Set<JobMarket> targetMarkets,
            Set<ContractType> acceptedContracts,
            Set<WorkModel> acceptedWorkModels,
            EnglishRequirement currentEnglishLevel,
            BigDecimal minSalaryBrl,
            BigDecimal minSalaryUsd,
            int matchAlertThreshold,
            Instant now
    ) {
        this.fullName = requireNonBlank(fullName, "CandidateProfile fullName must not be null or blank");
        this.headline = normalizeOptional(headline);
        this.seniorityLevel = requireNonNull(seniorityLevel, "CandidateProfile seniorityLevel must not be null");
        this.yearsOfExperience = validateYearsOfExperience(yearsOfExperience);
        this.location = normalizeOptional(location);
        this.skills = normalizeSkills(skills);
        this.targetMarkets = copyNonEmptyEnumSet(targetMarkets, JobMarket.class, "targetMarkets");
        this.acceptedContracts = copyNonEmptyEnumSet(acceptedContracts, ContractType.class, "acceptedContracts");
        this.acceptedWorkModels = copyNonEmptyEnumSet(acceptedWorkModels, WorkModel.class, "acceptedWorkModels");
        this.currentEnglishLevel = requireNonNull(currentEnglishLevel, "CandidateProfile currentEnglishLevel must not be null");
        this.minSalaryBrl = normalizeOptionalSalary(minSalaryBrl, "minSalaryBrl");
        this.minSalaryUsd = normalizeOptionalSalary(minSalaryUsd, "minSalaryUsd");
        this.matchAlertThreshold = validateThreshold(matchAlertThreshold);
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public void updateResume(String resumeS3Key, String resumeText, Instant now) {
        this.resumeS3Key = requireNonBlank(resumeS3Key, "Resume S3 key must not be null or blank");
        this.resumeText = normalizeOptional(resumeText);
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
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

    public SeniorityLevel getSeniorityLevel() {
        return seniorityLevel;
    }

    public int getYearsOfExperience() {
        return yearsOfExperience;
    }

    public String getLocation() {
        return location;
    }

    public Set<String> getSkills() {
        return Collections.unmodifiableSet(skills);
    }

    public Set<JobMarket> getTargetMarkets() {
        return Collections.unmodifiableSet(targetMarkets);
    }

    public Set<ContractType> getAcceptedContracts() {
        return Collections.unmodifiableSet(acceptedContracts);
    }

    public Set<WorkModel> getAcceptedWorkModels() {
        return Collections.unmodifiableSet(acceptedWorkModels);
    }

    public EnglishRequirement getCurrentEnglishLevel() {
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

    private static String validateEmail(String email) {
        String trimmed = requireNonBlank(email, "CandidateProfile email must not be null or blank");
        if (!trimmed.contains("@") || trimmed.startsWith("@") || trimmed.endsWith("@")) {
            throw new InvalidDomainValueException("CandidateProfile email is invalid: " + email);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static int validateYearsOfExperience(int years) {
        if (years < 0 || years > 70) {
            throw new InvalidDomainValueException("Years of experience must be between 0 and 70, got: " + years);
        }
        return years;
    }

    private static int validateThreshold(int threshold) {
        if (threshold < MatchScore.MIN_VALUE || threshold > MatchScore.MAX_VALUE) {
            throw new InvalidDomainValueException(
                    "matchAlertThreshold must be between 0 and 100, got: " + threshold
            );
        }
        return threshold;
    }

    private static BigDecimal normalizeOptionalSalary(BigDecimal value, String fieldName) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidDomainValueException(fieldName + " must not be negative");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static Set<String> normalizeSkills(Set<String> rawSkills) {
        if (rawSkills == null || rawSkills.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String skill : rawSkills) {
            if (skill != null && !skill.isBlank()) {
                normalized.add(skill.trim().toLowerCase(Locale.ROOT));
            }
        }
        return normalized;
    }

    private static <E extends Enum<E>> Set<E> copyNonEmptyEnumSet(Set<E> values, Class<E> enumType, String fieldName) {
        if (values == null || values.isEmpty()) {
            throw new InvalidDomainValueException(fieldName + " must contain at least one element");
        }
        EnumSet<E> copy = EnumSet.noneOf(enumType);
        for (E item : values) {
            if (item == null) {
                throw new InvalidDomainValueException(fieldName + " must not contain null elements");
            }
            copy.add(item);
        }
        return copy;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CandidateProfile that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
