package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JobFingerprintTest {

    @Test
    void shouldGenerateDeterministicSha256FingerprintNormalizedForCaseAndWhitespace() {
        JobFingerprint fp1 = JobFingerprint.generate(
                "GITHUB_ISSUES_BR",
                "Acme   Tech",
                "Senior Java   Engineer",
                "issue-123"
        );
        JobFingerprint fp2 = JobFingerprint.generate(
                "github_issues_br",
                " acme tech ",
                "senior java engineer",
                "ISSUE-123"
        );
        JobFingerprint different = JobFingerprint.generate(
                "github_issues_br",
                "acme tech",
                "senior java engineer",
                "issue-124"
        );

        assertThat(fp1).isEqualTo(fp2);
        assertThat(fp1.value()).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(fp1).isNotEqualTo(different);
    }

    @Test
    void shouldNormalizeUppercaseValidSha256Hex() {
        String upper = "A".repeat(64);
        JobFingerprint fp = JobFingerprint.of(upper);
        assertThat(fp.value()).isEqualTo("a".repeat(64));
    }

    @Test
    void shouldRejectInvalidSha256StringsAndBlankGenerationInputs() {
        assertThatThrownBy(() -> JobFingerprint.of(null))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> JobFingerprint.of("abc123"))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> JobFingerprint.of("g".repeat(64)))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> JobFingerprint.generate(" ", "Acme", "Dev", "1"))
                .isInstanceOf(InvalidDomainValueException.class);
    }
}
