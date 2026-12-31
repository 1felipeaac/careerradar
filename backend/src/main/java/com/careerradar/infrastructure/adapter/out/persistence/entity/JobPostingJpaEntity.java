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
@Table(name = "job_postings")
public class JobPostingJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "fingerprint", nullable = false, unique = true, length = 64, columnDefinition = "bpchar(64)")
    private String fingerprint;

    @Column(name = "source", nullable = false, length = 64)
    private String source;

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "company", nullable = false, length = 200)
    private String company;

    @Column(name = "location", length = 200)
    private String location;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "source_url", nullable = false, length = 1024)
    private String sourceUrl;

    @Column(name = "market", nullable = false, length = 32)
    private String market;

    @Column(name = "work_model", nullable = false, length = 32)
    private String workModel;

    @Column(name = "contract_type", nullable = false, length = 32)
    private String contractType;

    @Column(name = "english_requirement", nullable = false, length = 32)
    private String englishRequirement;

    @Column(name = "seniority_level", nullable = false, length = 32)
    private String seniorityLevel;

    @Column(name = "salary_min", precision = 12, scale = 2)
    private BigDecimal salaryMin;

    @Column(name = "salary_max", precision = 12, scale = 2)
    private BigDecimal salaryMax;

    @Column(name = "salary_currency", length = 3)
    private String salaryCurrency;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags", nullable = false, columnDefinition = "jsonb")
    private List<String> tags = new ArrayList<>();

    @Column(name = "raw_snapshot_key", length = 512)
    private String rawSnapshotKey;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected JobPostingJpaEntity() {
        // Required by JPA
    }

    public JobPostingJpaEntity(
            UUID id,
            String fingerprint,
            String source,
            String externalId,
            String title,
            String company,
            String location,
            String description,
            String sourceUrl,
            String market,
            String workModel,
            String contractType,
            String englishRequirement,
            String seniorityLevel,
            BigDecimal salaryMin,
            BigDecimal salaryMax,
            String salaryCurrency,
            List<String> tags,
            String rawSnapshotKey,
            String status,
            Instant publishedAt,
            Instant ingestedAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.fingerprint = fingerprint;
        this.source = source;
        this.externalId = externalId;
        this.title = title;
        this.company = company;
        this.location = location;
        this.description = description;
        this.sourceUrl = sourceUrl;
        this.market = market;
        this.workModel = workModel;
        this.contractType = contractType;
        this.englishRequirement = englishRequirement;
        this.seniorityLevel = seniorityLevel;
        this.salaryMin = salaryMin;
        this.salaryMax = salaryMax;
        this.salaryCurrency = salaryCurrency;
        this.tags = tags != null ? new ArrayList<>(tags) : new ArrayList<>();
        this.rawSnapshotKey = rawSnapshotKey;
        this.status = status;
        this.publishedAt = publishedAt;
        this.ingestedAt = ingestedAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getFingerprint() {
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

    public String getMarket() {
        return market;
    }

    public String getWorkModel() {
        return workModel;
    }

    public String getContractType() {
        return contractType;
    }

    public String getEnglishRequirement() {
        return englishRequirement;
    }

    public String getSeniorityLevel() {
        return seniorityLevel;
    }

    public BigDecimal getSalaryMin() {
        return salaryMin;
    }

    public BigDecimal getSalaryMax() {
        return salaryMax;
    }

    public String getSalaryCurrency() {
        return salaryCurrency;
    }

    public List<String> getTags() {
        return tags;
    }

    public String getRawSnapshotKey() {
        return rawSnapshotKey;
    }

    public String getStatus() {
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
}
