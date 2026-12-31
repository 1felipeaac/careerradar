package com.careerradar.infrastructure.adapter.out.persistence.mapper;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.infrastructure.adapter.out.persistence.entity.JobPostingJpaEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Explicit mapper between JobPosting domain aggregate and JobPostingJpaEntity.
 */
@Component
public class JobPostingPersistenceMapper {

    public JobPostingJpaEntity toEntity(JobPosting domain) {
        SalaryRange salary = domain.getSalaryRange();
        BigDecimal salaryMin = salary != null ? salary.min() : null;
        BigDecimal salaryMax = salary != null ? salary.max() : null;
        String salaryCurrency = salary != null ? salary.currency().name() : null;

        List<String> tags = new ArrayList<>(domain.getTags());

        return new JobPostingJpaEntity(
                domain.getId(),
                domain.getFingerprint().value(),
                truncate(domain.getSource(), 64),
                truncate(domain.getExternalId(), 255),
                truncate(domain.getTitle(), 300),
                truncate(domain.getCompany(), 200),
                truncate(domain.getLocation(), 200),
                domain.getDescription(),
                truncate(domain.getSourceUrl(), 1024),
                domain.getMarket().name(),
                domain.getWorkModel().name(),
                domain.getContractType().name(),
                domain.getEnglishRequirement().name(),
                domain.getSeniorityLevel().name(),
                salaryMin,
                salaryMax,
                salaryCurrency,
                tags,
                truncate(domain.getRawSnapshotKey(), 512),
                domain.getStatus().name(),
                domain.getPublishedAt(),
                domain.getIngestedAt(),
                domain.getUpdatedAt()
        );
    }

    public JobPosting toDomain(JobPostingJpaEntity entity) {
        SalaryRange salaryRange = null;
        if (entity.getSalaryCurrency() != null && (entity.getSalaryMin() != null || entity.getSalaryMax() != null)) {
            salaryRange = SalaryRange.of(
                    entity.getSalaryMin(),
                    entity.getSalaryMax(),
                    Currency.fromCode(entity.getSalaryCurrency())
            );
        }

        Set<String> tags = entity.getTags() != null
                ? new LinkedHashSet<>(entity.getTags())
                : new LinkedHashSet<>();

        return JobPosting.reconstitute(
                entity.getId(),
                JobFingerprint.of(entity.getFingerprint()),
                entity.getSource(),
                entity.getExternalId(),
                entity.getTitle(),
                entity.getCompany(),
                entity.getLocation(),
                entity.getDescription(),
                entity.getSourceUrl(),
                JobMarket.valueOf(entity.getMarket()),
                WorkModel.valueOf(entity.getWorkModel()),
                ContractType.valueOf(entity.getContractType()),
                EnglishRequirement.valueOf(entity.getEnglishRequirement()),
                SeniorityLevel.valueOf(entity.getSeniorityLevel()),
                salaryRange,
                tags,
                entity.getRawSnapshotKey(),
                JobStatus.valueOf(entity.getStatus()),
                entity.getPublishedAt(),
                entity.getIngestedAt(),
                entity.getUpdatedAt()
        );
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
