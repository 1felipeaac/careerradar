package com.careerradar.domain.service;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.RawJobListing;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JobListingValidityPolicyTest {

    private static final Instant NOW = Instant.parse("2026-06-15T12:00:00Z");

    private final JobListingValidityPolicy policy = new JobListingValidityPolicy(Duration.ofDays(30));

    @Test
    void shouldAcceptFreshOpenJobListingWithoutClosedSignals() {
        RawJobListing listing = sampleListing(
                "Senior Java Backend Engineer (Closed-Loop Payments)",
                "We build high-throughput Java 21 services and close collaboration with product teams.",
                Set.of("java", "spring boot", "remoto", "clt"),
                NOW.minus(Duration.ofDays(5))
        );

        JobValidityResult result = policy.evaluate(listing, NOW);

        assertThat(result.valid()).isTrue();
        assertThat(result.reasonCategory()).isNull();
        assertThat(result.rejectionReason()).isNull();
    }

    @Test
    void shouldRejectJobWithBrazilianClosedLabel() {
        RawJobListing listing = sampleListing(
                "[Remoto] Dev Java Pleno @ FinTech",
                "Java 21 + Spring Boot",
                Set.of("java", "Vaga Encerrada"),
                NOW.minus(Duration.ofDays(2))
        );

        JobValidityResult result = policy.evaluate(listing, NOW);

        assertThat(result.valid()).isFalse();
        assertThat(result.reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_LABEL);
    }

    @Test
    void shouldRejectJobWithEnglishClosedLabel() {
        RawJobListing listing = sampleListing(
                "Staff Engineer",
                "Remote backend engineering role",
                Set.of("java", "on-hold"),
                NOW.minus(Duration.ofDays(3))
        );

        JobValidityResult result = policy.evaluate(listing, NOW);

        assertThat(result.valid()).isFalse();
        assertThat(result.reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_LABEL);
    }

    @Test
    void shouldRejectJobWithClosedTitleMarkersInPortugueseOrEnglish() {
        RawJobListing brClosed = sampleListing(
                "[ENCERRADA] Desenvolvedor Java Senior @ Empresa X",
                "Descrição normal da vaga",
                Set.of("java"),
                NOW.minus(Duration.ofDays(1))
        );
        RawJobListing enClosed = sampleListing(
                "[Filled] Senior Backend Engineer",
                "Normal description",
                Set.of("java"),
                NOW.minus(Duration.ofDays(1))
        );

        assertThat(policy.evaluate(brClosed, NOW).valid()).isFalse();
        assertThat(policy.evaluate(brClosed, NOW).reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_TEXT);

        assertThat(policy.evaluate(enClosed, NOW).valid()).isFalse();
        assertThat(policy.evaluate(enClosed, NOW).reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_TEXT);
    }

    @Test
    void shouldRejectJobWithExplicitClosedDescriptionInPortugueseOrEnglish() {
        RawJobListing brDescClosed = sampleListing(
                "Dev Java Pleno",
                "Atualização: esta vaga já foi encerrada. Obrigado a todos os candidatos.",
                Set.of("java"),
                NOW.minus(Duration.ofDays(2))
        );
        RawJobListing enDescClosed = sampleListing(
                "Senior Software Engineer",
                "Sorry, we are no longer accepting applications for this role.",
                Set.of("java"),
                NOW.minus(Duration.ofDays(2))
        );

        assertThat(policy.evaluate(brDescClosed, NOW).valid()).isFalse();
        assertThat(policy.evaluate(brDescClosed, NOW).reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_TEXT);

        assertThat(policy.evaluate(enDescClosed, NOW).valid()).isFalse();
        assertThat(policy.evaluate(enDescClosed, NOW).reasonCategory()).isEqualTo(JobValidityResult.Category.CLOSED_TEXT);
    }

    @Test
    void shouldRejectJobOlderThanMaxJobAge() {
        RawJobListing staleListing = sampleListing(
                "Senior Java Engineer",
                "Build resilient services",
                Set.of("java"),
                NOW.minus(Duration.ofDays(45))
        );

        JobValidityResult result = policy.evaluate(staleListing, NOW);

        assertThat(result.valid()).isFalse();
        assertThat(result.reasonCategory()).isEqualTo(JobValidityResult.Category.EXPIRED_AGE);
        assertThat(result.rejectionReason()).contains("45 days").contains("30 days");
    }

    @Test
    void shouldFallbackToIngestedAtWhenEvaluatingPersistedPostingWithoutPublishedAt() {
        JobPosting posting = JobPosting.ingest(
                JobFingerprint.generate("remotive", "Acme", "Java Dev", "old-1"),
                "remotive",
                "old-1",
                "Java Dev",
                "Acme",
                "Remote",
                "Java 21 microservices",
                "https://remotive.com/jobs/old-1",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java"),
                null,
                NOW.minus(Duration.ofDays(35))
        );

        JobValidityResult result = policy.evaluate(posting, NOW);

        assertThat(result.valid()).isFalse();
        assertThat(result.reasonCategory()).isEqualTo(JobValidityResult.Category.EXPIRED_AGE);
    }

    private static RawJobListing sampleListing(String title, String description, Set<String> tags, Instant publishedAt) {
        return new RawJobListing(
                "github-issues-br",
                "backend-br/vagas#123",
                title,
                "Acme",
                "Remoto",
                description,
                "https://github.com/backend-br/vagas/issues/123",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                tags,
                publishedAt,
                "{}"
        );
    }
}
