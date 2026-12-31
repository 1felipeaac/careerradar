package com.careerradar.domain.exception;

import com.careerradar.domain.model.vo.JobFingerprint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DomainExceptionHierarchyTest {

    @Test
    void shouldBeSealedWithExpectedPermittedSubclasses() {
        assertThat(DomainException.class.isSealed()).isTrue();
        assertThat(DomainException.class.getPermittedSubclasses())
                .containsExactlyInAnyOrder(
                        InvalidDomainValueException.class,
                        EntityNotFoundException.class,
                        DuplicateJobPostingException.class,
                        InvalidStateTransitionException.class,
                        UnauthorizedAccessException.class
                );
    }

    @Test
    void shouldExposeErrorCodesForEachDomainException() {
        JobFingerprint fp = JobFingerprint.generate("SRC", "Comp", "Role", "1");

        assertThat(new InvalidDomainValueException("bad").getErrorCode()).isEqualTo("INVALID_DOMAIN_VALUE");
        assertThat(new EntityNotFoundException("JobPosting", "123").getErrorCode()).isEqualTo("ENTITY_NOT_FOUND");
        assertThat(new DuplicateJobPostingException(fp).getErrorCode()).isEqualTo("DUPLICATE_JOB_POSTING");
        assertThat(new InvalidStateTransitionException("JobPosting", "ARCHIVED", "EVALUATED").getErrorCode())
                .isEqualTo("INVALID_STATE_TRANSITION");
        assertThat(new UnauthorizedAccessException("CandidateProfile").getErrorCode()).isEqualTo("UNAUTHORIZED_ACCESS");
    }
}
