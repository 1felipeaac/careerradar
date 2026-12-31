package com.careerradar.domain.service;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicJobFilterServiceTest {

    private final DeterministicJobFilterService filterService = new DeterministicJobFilterService();

    @Test
    void shouldAcceptNationalBrRemoteCltJobWithNormalizedSkillOverlap() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "TypeScript", "React", "PostgreSQL", "RabbitMQ", "Keycloak", "AWS", "Docker"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID)
        );

        JobPosting job = buildJob(
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                "Desenvolvedor(a) Java 21 / SpringBoot Pleno",
                "Remoto - Brasil",
                "Buscamos dev com experiência em Java 21, SpringBoot, Postgres, Rabbit MQ e Docker. Contratação CLT em PT-BR.",
                Set.of("clt", "pleno", "remoto", "java", "springboot")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isTrue();
        assertThat(result.rejectionReason()).isNull();
        assertThat(result.matchedSkills()).contains("java", "spring boot", "postgresql", "rabbitmq", "docker");
        assertThat(result.skillOverlapRatio()).isEqualTo(1.0);
    }

    @Test
    void shouldAcceptNationalBrHybridJobInCandidateRegion() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("TypeScript", "React", "Node", "NestJS", "PostgreSQL"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID)
        );

        JobPosting job = buildJob(
                JobMarket.NATIONAL_BR,
                WorkModel.HYBRID,
                ContractType.PJ,
                EnglishRequirement.TECHNICAL_READING,
                "Engenheiro Fullstack TypeScript / React / Nest.js",
                "Sao Paulo - SP",
                "Atuação híbrida 2x semana em São Paulo com ReactJS, Node.js, Nest.js e PostgreSQL. Regime PJ.",
                Set.of("pj", "hibrido", "typescript", "reactjs")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isTrue();
        assertThat(result.matchedSkills()).contains("typescript", "react", "node", "nestjs", "postgresql");
    }

    @Test
    void shouldRejectNationalBrOnsiteJobWhenCandidateDoesNotAcceptOnsite() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "Oracle", "Docker"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID)
        );

        JobPosting job = buildJob(
                JobMarket.NATIONAL_BR,
                WorkModel.ONSITE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                "Desenvolvedor Java Sênior Presencial",
                "São Paulo, SP",
                "Vaga 100% presencial em São Paulo com Java, Spring Boot e Oracle DB.",
                Set.of("java", "spring boot", "oracle")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isFalse();
        assertThat(result.rejectionReason()).contains("ONSITE");
    }

    @Test
    void shouldRejectNationalBrOnsiteJobOutsideCandidateConfiguredRegion() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "Oracle", "Docker"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID, WorkModel.ONSITE)
        );

        JobPosting job = buildJob(
                JobMarket.NATIONAL_BR,
                WorkModel.ONSITE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                "Desenvolvedor Java Sênior",
                "Curitiba, PR",
                "Atuação presencial em Curitiba com Java, Spring Boot, PL/SQL e Docker.",
                Set.of("java", "spring boot", "oracle")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isFalse();
        assertThat(result.rejectionReason()).contains("outside candidate configured region");
    }

    @Test
    void shouldAcceptInternationalRemoteLatamB2JobWithMatchingStack() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "PostgreSQL", "AWS", "Docker", "RabbitMQ"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(WorkModel.REMOTE)
        );

        JobPosting job = buildJob(
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                "Senior Backend Engineer (Java / AWS)",
                "Remote - LATAM",
                "We hire globally across LATAM and Brazil as B2B contractor. B2 English required. Stack: Java 21, Spring Boot, PostgreSQL, Amazon Web Services, Docker.",
                Set.of("java", "aws", "docker", "latam")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isTrue();
        assertThat(result.matchedSkills()).contains("java", "spring boot", "postgresql", "aws", "docker");
        assertThat(result.skillOverlapRatio()).isEqualTo(1.0);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "This role is US-only and requires candidates residing in the continental US.",
            "Location: Remote - US. Candidates must be authorized to work in the United States.",
            "W2 only. US citizenship required for this position.",
            "EU-only position: applicants must have right to work in the EU.",
            "Remote - Europe only. Must reside in European Union.",
            "Active security clearance (TS/SCI) is mandatory.",
            "Must hold DoD clearance to access classified environments.",
            "No visa sponsorship available for international applicants.",
            "Unable to sponsor work authorization; no LATAM contractors.",
            "Currently not hiring in Brazil or excluding LATAM timezones."
    })
    void shouldRejectInternationalJobsWithExplicitGeographicClearanceOrSponsorshipRestrictions(String restrictionText) {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "AWS", "Docker"),
                Set.of(JobMarket.INTERNATIONAL),
                Set.of(WorkModel.REMOTE)
        );

        JobPosting job = buildJob(
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                "Senior Java Engineer",
                "Remote",
                "Stack: Java, Spring Boot, AWS, Docker. " + restrictionText,
                Set.of("java", "spring boot", "aws", "docker")
        );

        PrefilterResult result = filterService.evaluate(job, profile);

        assertThat(result.passed()).isFalse();
        assertThat(result.rejectionReason()).startsWith("International job rejected:");
    }

    @Test
    void shouldRejectJobBelowPreliminarySkillOverlapCutoffWithoutCallingAi() {
        CandidateProfile profile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot", "TypeScript", "React", "PostgreSQL", "Docker"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(WorkModel.REMOTE)
        );

        JobPosting unrelatedJob = buildJob(
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.PJ,
                EnglishRequirement.NONE_PT_BR,
                "Desenvolvedor PHP / Laravel Sênior",
                "Remoto",
                "Experiência sólida em PHP, Laravel, MySQL, Ruby on Rails, Python e Django.",
                Set.of("php", "laravel", "mysql")
        );

        PrefilterResult result = filterService.evaluate(unrelatedJob, profile);

        assertThat(result.passed()).isFalse();
        assertThat(result.matchedSkills()).isEmpty();
        assertThat(result.skillOverlapRatio()).isZero();
        assertThat(result.rejectionReason()).contains("Preliminary skill overlap below cutoff");
    }

    @Test
    void shouldRejectJobWhenMarketIsNotInCandidateTargetMarkets() {
        CandidateProfile brOnlyProfile = sampleCandidate(
                "São Paulo, SP",
                Set.of("Java", "Spring Boot"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(WorkModel.REMOTE)
        );

        JobPosting intlJob = buildJob(
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                "Java Engineer",
                "Remote - LATAM",
                "Java and Spring Boot developer",
                Set.of("java", "spring boot")
        );

        PrefilterResult result = filterService.evaluate(intlJob, brOnlyProfile);

        assertThat(result.passed()).isFalse();
        assertThat(result.rejectionReason()).contains("not in candidate target markets");
    }

    private CandidateProfile sampleCandidate(
            String location,
            Set<String> skills,
            Set<JobMarket> targetMarkets,
            Set<WorkModel> acceptedWorkModels
    ) {
        return CandidateProfile.create(
                "sub-123",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Fullstack Engineer",
                SeniorityLevel.SENIOR,
                6,
                location,
                skills,
                targetMarkets,
                Set.of(ContractType.CLT, ContractType.PJ, ContractType.CONTRACTOR_B2B, ContractType.EOR),
                acceptedWorkModels,
                EnglishRequirement.B2,
                new BigDecimal("14000.00"),
                new BigDecimal("5000.00"),
                75,
                Instant.parse("2026-03-01T10:00:00Z")
        );
    }

    private JobPosting buildJob(
            JobMarket market,
            WorkModel workModel,
            ContractType contractType,
            EnglishRequirement englishRequirement,
            String title,
            String location,
            String description,
            Set<String> tags
    ) {
        return JobPosting.ingest(
                JobFingerprint.generate("test-source", "Acme", title, title + location),
                "test-source",
                "ext-1",
                title,
                "Acme Corp",
                location,
                description,
                "https://example.com/jobs/1",
                market,
                workModel,
                contractType,
                englishRequirement,
                SeniorityLevel.SENIOR,
                market == JobMarket.NATIONAL_BR
                        ? SalaryRange.of(new BigDecimal("14000"), new BigDecimal("18000"), Currency.BRL)
                        : SalaryRange.of(new BigDecimal("6000"), new BigDecimal("8000"), Currency.USD),
                tags,
                Instant.parse("2026-03-10T10:00:00Z"),
                Instant.parse("2026-03-10T12:00:00Z")
        );
    }
}
