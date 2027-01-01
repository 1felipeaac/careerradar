package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Aggregate root representing an ingested job opportunity from a national (BR) or international source.
 */
public class JobPosting {

    private final UUID id;
    private final JobFingerprint fingerprint;
    private final String source;
    private final String externalId;
    private final String title;
    private final String company;
    private final String location;
    private final String description;
    private final String sourceUrl;
    private final JobMarket market;
    private WorkModel workModel;
    private ContractType contractType;
    private EnglishRequirement englishRequirement;
    private SeniorityLevel seniorityLevel;
    private SalaryRange salaryRange;
    private final Set<String> tags;
    private String rawSnapshotKey;
    private JobStatus status;
    private final Instant publishedAt;
    private final Instant ingestedAt;
    private Instant updatedAt;

    private JobPosting(
            UUID id,
            JobFingerprint fingerprint,
            String source,
            String externalId,
            String title,
            String company,
            String location,
            String description,
            String sourceUrl,
            JobMarket market,
            WorkModel workModel,
            ContractType contractType,
            EnglishRequirement englishRequirement,
            SeniorityLevel seniorityLevel,
            SalaryRange salaryRange,
            Set<String> tags,
            String rawSnapshotKey,
            JobStatus status,
            Instant publishedAt,
            Instant ingestedAt,
            Instant updatedAt
    ) {
        this.id = requireNonNull(id, "JobPosting id must not be null");
        this.fingerprint = requireNonNull(fingerprint, "JobPosting fingerprint must not be null");
        this.source = requireNonBlank(source, "JobPosting source must not be null or blank");
        this.externalId = normalizeOptional(externalId);
        this.title = requireNonBlank(title, "JobPosting title must not be null or blank");
        this.company = requireNonBlank(company, "JobPosting company must not be null or blank");
        this.location = normalizeOptional(location);
        this.description = requireNonBlank(description, "JobPosting description must not be null or blank");
        this.sourceUrl = requireNonBlank(sourceUrl, "JobPosting sourceUrl must not be null or blank");
        this.market = requireNonNull(market, "JobPosting market must not be null");
        this.workModel = requireNonNull(workModel, "JobPosting workModel must not be null");
        this.contractType = requireNonNull(contractType, "JobPosting contractType must not be null");
        this.englishRequirement = requireNonNull(englishRequirement, "JobPosting englishRequirement must not be null");
        this.seniorityLevel = seniorityLevel != null ? seniorityLevel : SeniorityLevel.UNSPECIFIED;
        this.salaryRange = salaryRange;
        this.tags = normalizeTags(tags);
        this.rawSnapshotKey = normalizeOptional(rawSnapshotKey);
        this.status = requireNonNull(status, "JobPosting status must not be null");
        this.publishedAt = publishedAt;
        this.ingestedAt = requireNonNull(ingestedAt, "JobPosting ingestedAt must not be null");
        this.updatedAt = requireNonNull(updatedAt, "JobPosting updatedAt must not be null");
    }

    public static JobPosting ingest(
            JobFingerprint fingerprint,
            String source,
            String externalId,
            String title,
            String company,
            String location,
            String description,
            String sourceUrl,
            JobMarket market,
            WorkModel workModel,
            ContractType contractType,
            EnglishRequirement englishRequirement,
            SeniorityLevel seniorityLevel,
            SalaryRange salaryRange,
            Set<String> tags,
            Instant publishedAt,
            Instant ingestedAt
    ) {
        Instant timestamp = ingestedAt != null ? ingestedAt : Instant.now();
        return new JobPosting(
                UUID.randomUUID(),
                fingerprint,
                source,
                externalId,
                title,
                company,
                location,
                description,
                sourceUrl,
                market,
                workModel,
                contractType,
                englishRequirement,
                seniorityLevel,
                salaryRange,
                tags,
                null,
                JobStatus.INGESTED,
                publishedAt,
                timestamp,
                timestamp
        );
    }

    public static JobPosting reconstitute(
            UUID id,
            JobFingerprint fingerprint,
            String source,
            String externalId,
            String title,
            String company,
            String location,
            String description,
            String sourceUrl,
            JobMarket market,
            WorkModel workModel,
            ContractType contractType,
            EnglishRequirement englishRequirement,
            SeniorityLevel seniorityLevel,
            SalaryRange salaryRange,
            Set<String> tags,
            String rawSnapshotKey,
            JobStatus status,
            Instant publishedAt,
            Instant ingestedAt,
            Instant updatedAt
    ) {
        return new JobPosting(
                id,
                fingerprint,
                source,
                externalId,
                title,
                company,
                location,
                description,
                sourceUrl,
                market,
                workModel,
                contractType,
                englishRequirement,
                seniorityLevel,
                salaryRange,
                tags,
                rawSnapshotKey,
                status,
                publishedAt,
                ingestedAt,
                updatedAt
        );
    }

    public void attachSnapshotKey(String snapshotKey, Instant now) {
        this.rawSnapshotKey = requireNonBlank(snapshotKey, "Snapshot key must not be null or blank");
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public void rejectByPrefilter(Instant now) {
        if (this.status != JobStatus.INGESTED) {
            throw new InvalidStateTransitionException("JobPosting", this.status, JobStatus.REJECTED_PREFILTER);
        }
        this.status = JobStatus.REJECTED_PREFILTER;
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public void reopenForEvaluation(Instant now) {
        if (this.status != JobStatus.REJECTED_PREFILTER) {
            throw new InvalidStateTransitionException("JobPosting", this.status, JobStatus.INGESTED);
        }
        this.status = JobStatus.INGESTED;
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public void markEvaluated(
            WorkModel enrichedWorkModel,
            ContractType enrichedContractType,
            EnglishRequirement enrichedEnglishRequirement,
            SalaryRange enrichedSalaryRange,
            Instant now
    ) {
        if (this.status == JobStatus.ARCHIVED || this.status == JobStatus.REJECTED_PREFILTER) {
            throw new InvalidStateTransitionException("JobPosting", this.status, JobStatus.EVALUATED);
        }
        if (enrichedWorkModel != null) {
            this.workModel = enrichedWorkModel;
        }
        if (enrichedContractType != null) {
            this.contractType = enrichedContractType;
        }
        if (enrichedEnglishRequirement != null) {
            this.englishRequirement = enrichedEnglishRequirement;
        }
        if (enrichedSalaryRange != null) {
            this.salaryRange = enrichedSalaryRange;
        }
        this.status = JobStatus.EVALUATED;
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public void archive(Instant now) {
        if (this.status == JobStatus.ARCHIVED) {
            throw new InvalidStateTransitionException("JobPosting", this.status, JobStatus.ARCHIVED);
        }
        this.status = JobStatus.ARCHIVED;
        this.updatedAt = requireNonNull(now, "Update timestamp must not be null");
    }

    public UUID getId() {
        return id;
    }

    public JobFingerprint getFingerprint() {
        return fingerprint;
    }

    public String getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getTitle() {
        return title;
    }

    public String getCompany() {
        return company;
    }

    public String getLocation() {
        return location;
    }

    public String getDescription() {
        return description;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public JobMarket getMarket() {
        return market;
    }

    public WorkModel getWorkModel() {
        return workModel;
    }

    public ContractType getContractType() {
        return contractType;
    }

    public EnglishRequirement getEnglishRequirement() {
        return englishRequirement;
    }

    public SeniorityLevel getSeniorityLevel() {
        return seniorityLevel;
    }

    public SalaryRange getSalaryRange() {
        return salaryRange;
    }

    public Set<String> getTags() {
        return Collections.unmodifiableSet(tags);
    }

    public String getRawSnapshotKey() {
        return rawSnapshotKey;
    }

    public JobStatus getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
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

    private static Set<String> normalizeTags(Set<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String tag : rawTags) {
            if (tag != null && !tag.isBlank()) {
                normalized.add(tag.trim().toLowerCase(Locale.ROOT));
            }
        }
        return normalized;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof JobPosting that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
