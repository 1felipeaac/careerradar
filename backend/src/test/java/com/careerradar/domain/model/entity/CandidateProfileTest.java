package com.careerradar.domain.model.entity;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CandidateProfileTest {

    private CandidateProfile sampleProfile() {
        return CandidateProfile.create(
                "keycloak-sub-001",
                "Felipe Silva",
                "Felipe@Example.com",
                "Java & React Fullstack Engineer",
                SeniorityLevel.SENIOR,
                7,
                "São Paulo, SP",
                Set.of("Java", " Spring Boot ", "React"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.PJ, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID),
                EnglishRequirement.B2,
                new BigDecimal("15000"),
                new BigDecimal("4500"),
                75,
                Instant.parse("2026-01-01T10:00:00Z")
        );
    }

    @Test
    void shouldCreateValidCandidateProfileAndNormalizeValues() {
        CandidateProfile profile = sampleProfile();

        assertThat(profile.getEmail()).isEqualTo("felipe@example.com");
        assertThat(profile.getSkills()).containsExactlyInAnyOrder("java", "spring boot", "react");
        assertThat(profile.getMinSalaryBrl()).isEqualByComparingTo("15000.00");
        assertThat(profile.getMinSalaryUsd()).isEqualByComparingTo("4500.00");
        assertThat(profile.getMatchAlertThreshold()).isEqualTo(75);
    }

    @Test
    void shouldEnforceOwnershipByKeycloakSub() {
        CandidateProfile profile = sampleProfile();

        assertThatCode(() -> profile.assertOwnedBy("keycloak-sub-001")).doesNotThrowAnyException();
        assertThatThrownBy(() -> profile.assertOwnedBy("other-user-sub"))
                .isInstanceOf(UnauthorizedAccessException.class);
        assertThatThrownBy(() -> profile.assertOwnedBy(null))
                .isInstanceOf(UnauthorizedAccessException.class);
    }

    @Test
    void shouldValidateInvariantsOnCreationAndUpdate() {
        Instant now = Instant.now();

        assertThatThrownBy(() -> CandidateProfile.create(
                "sub-1", "Name", "invalid-email", null, SeniorityLevel.MID, 3, null,
                Set.of("java"), Set.of(JobMarket.NATIONAL_BR), Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B1, null, null, 75, now
        )).isInstanceOf(InvalidDomainValueException.class);

        assertThatThrownBy(() -> CandidateProfile.create(
                "sub-1", "Name", "ok@test.com", null, SeniorityLevel.MID, -1, null,
                Set.of("java"), Set.of(JobMarket.NATIONAL_BR), Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B1, null, null, 75, now
        )).isInstanceOf(InvalidDomainValueException.class);

        assertThatThrownBy(() -> CandidateProfile.create(
                "sub-1", "Name", "ok@test.com", null, SeniorityLevel.MID, 5, null,
                Set.of("java"), Set.of(), Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B1, null, null, 75, now
        )).isInstanceOf(InvalidDomainValueException.class);

        assertThatThrownBy(() -> CandidateProfile.create(
                "sub-1", "Name", "ok@test.com", null, SeniorityLevel.MID, 5, null,
                Set.of("java"), Set.of(JobMarket.NATIONAL_BR), Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B1, new BigDecimal("-500"), null, 75, now
        )).isInstanceOf(InvalidDomainValueException.class);

        assertThatThrownBy(() -> CandidateProfile.create(
                "sub-1", "Name", "ok@test.com", null, SeniorityLevel.MID, 5, null,
                Set.of("java"), Set.of(JobMarket.NATIONAL_BR), Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B1, null, null, 101, now
        )).isInstanceOf(InvalidDomainValueException.class);
    }

    @Test
    void shouldUpdateResumeMetadata() {
        CandidateProfile profile = sampleProfile();
        Instant later = Instant.parse("2026-01-02T12:00:00Z");

        profile.updateResume("resumes/keycloak-sub-001/cv.pdf", "Senior Java Developer with AWS", later);

        assertThat(profile.getResumeS3Key()).isEqualTo("resumes/keycloak-sub-001/cv.pdf");
        assertThat(profile.getResumeText()).isEqualTo("Senior Java Developer with AWS");
        assertThat(profile.getUpdatedAt()).isEqualTo(later);
    }
}
