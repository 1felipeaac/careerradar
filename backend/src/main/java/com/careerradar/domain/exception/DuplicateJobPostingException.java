package com.careerradar.domain.exception;

import com.careerradar.domain.model.vo.JobFingerprint;

public final class DuplicateJobPostingException extends DomainException {

    public static final String ERROR_CODE = "DUPLICATE_JOB_POSTING";

    public DuplicateJobPostingException(JobFingerprint fingerprint) {
        super(ERROR_CODE, "Job posting already exists with fingerprint: " + fingerprint.value());
    }
}
