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
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JobPostingPersistenceMapperTest {

    private final JobPostingPersistenceMapper mapper = new JobPostingPersistenceMapper();

    @Test
    void shouldMapDomainToEntityAndBackLosslessly() {
        Instant now = Instant.parse("2026-03-16T12:00:00Z");
        JobFingerprint fingerprint = JobFingerprint.generate("github-issues-br", "FinTech", "Java Pleno", "42");
        JobPosting original = JobPosting.ingest(
                fingerprint,
                "github-issues-br",
                "backend-br/vagas#42",
                "Java Pleno",
                "FinTech",
                "Remoto",
                "Spring Boot + PostgreSQL",
                "https://github.com/backend-br/vagas/issues/42",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.MID,
                SalaryRange.of(new BigDecimal("10000"), new BigDecimal("14000"), Currency.BRL),
                Set.of("Java", "Spring"),
                now.minusSeconds(3600),
                now
        );
        original.attachSnapshotKey("snapshots/national_br/2026-03-16/" + fingerprint.value() + ".json", now);

        JobPostingJpaEntity entity = mapper.toEntity(original);
        JobPosting reconstituted = mapper.toDomain(entity);

        assertThat(reconstituted.getId()).isEqualTo(original.getId());
        assertThat(reconstituted.getFingerprint()).isEqualTo(fingerprint);
        assertThat(reconstituted.getMarket()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(reconstituted.getWorkModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(reconstituted.getContractType()).isEqualTo(ContractType.CLT);
        assertThat(reconstituted.getSalaryRange()).isEqualTo(original.getSalaryRange());
        assertThat(reconstituted.getTags()).containsExactlyInAnyOrder("java", "spring");
        assertThat(reconstituted.getRawSnapshotKey()).isEqualTo(original.getRawSnapshotKey());
        assertThat(reconstituted.getStatus()).isEqualTo(JobStatus.INGESTED);
    }
}
