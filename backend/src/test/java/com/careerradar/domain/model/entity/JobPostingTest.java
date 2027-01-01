package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JobPostingTest {

    private JobPosting sampleJob() {
        Instant now = Instant.parse("2026-01-10T10:00:00Z");
        return JobPosting.ingest(
                JobFingerprint.generate("REMOTIVE", "GlobalCorp", "Senior Java Backend", "rem-991"),
                "REMOTIVE",
                "rem-991",
                "Senior Java Backend",
                "GlobalCorp",
                "LATAM Remote",
                "Build microservices with Java 21, Spring Boot, RabbitMQ, PostgreSQL",
                "https://remotive.com/jobs/rem-991",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                SalaryRange.of(new BigDecimal("5000"), new BigDecimal("7000"), Currency.USD),
                Set.of(" Java ", "Spring Boot", " "),
                now.minusSeconds(3600),
                now
        );
    }

    @Test
    void shouldIngestJobPostingWithNormalizedTagsAndIngestedStatus() {
        JobPosting job = sampleJob();

        assertThat(job.getId()).isNotNull();
        assertThat(job.getStatus()).isEqualTo(JobStatus.INGESTED);
        assertThat(job.getTags()).containsExactlyInAnyOrder("java", "spring boot");
        assertThat(job.getSalaryRange().currency()).isEqualTo(Currency.USD);
    }

    @Test
    void shouldEnrichAndMarkJobAsEvaluatedThenArchive() {
        JobPosting job = sampleJob();
        Instant evaluatedAt = Instant.parse("2026-01-10T11:00:00Z");
        Instant archivedAt = Instant.parse("2026-01-15T11:00:00Z");

        job.attachSnapshotKey("snapshots/INTERNATIONAL/2026-01-10/" + job.getFingerprint().value() + ".json", evaluatedAt);
        job.markEvaluated(
                WorkModel.REMOTE,
                ContractType.EOR,
                EnglishRequirement.C1_FLUENT,
                SalaryRange.of(new BigDecimal("6000"), new BigDecimal("8000"), Currency.USD),
                evaluatedAt
        );

        assertThat(job.getStatus()).isEqualTo(JobStatus.EVALUATED);
        assertThat(job.getContractType()).isEqualTo(ContractType.EOR);
        assertThat(job.getEnglishRequirement()).isEqualTo(EnglishRequirement.C1_FLUENT);
        assertThat(job.getRawSnapshotKey()).contains("snapshots/INTERNATIONAL");

        job.archive(archivedAt);
        assertThat(job.getStatus()).isEqualTo(JobStatus.ARCHIVED);

        assertThatThrownBy(() -> job.markEvaluated(null, null, null, null, archivedAt))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> job.archive(archivedAt))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void shouldRejectPrefilterOnlyFromIngestedStatus() {
        JobPosting job = sampleJob();
        Instant now = Instant.parse("2026-01-10T10:30:00Z");

        job.rejectByPrefilter(now);
        assertThat(job.getStatus()).isEqualTo(JobStatus.REJECTED_PREFILTER);

        assertThatThrownBy(() -> job.markEvaluated(null, null, null, null, now))
                .isInstanceOf(InvalidStateTransitionException.class);

        Instant reopenedAt = now.plusSeconds(60);
        job.reopenForEvaluation(reopenedAt);
        assertThat(job.getStatus()).isEqualTo(JobStatus.INGESTED);

        job.markEvaluated(null, null, null, null, reopenedAt.plusSeconds(10));
        assertThat(job.getStatus()).isEqualTo(JobStatus.EVALUATED);

        assertThatThrownBy(() -> job.reopenForEvaluation(reopenedAt.plusSeconds(20)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void shouldRejectMissingRequiredFields() {
        Instant now = Instant.now();
        JobFingerprint fp = JobFingerprint.generate("SRC", "Comp", "Title", "1");

        assertThatThrownBy(() -> JobPosting.ingest(
                fp, "SRC", "1", "   ", "Comp", null, "Desc", "https://example.com",
                JobMarket.NATIONAL_BR, WorkModel.REMOTE, ContractType.CLT,
                EnglishRequirement.NONE_PT_BR, SeniorityLevel.MID, null, Set.of(), now, now
        )).isInstanceOf(InvalidDomainValueException.class);
    }
}
