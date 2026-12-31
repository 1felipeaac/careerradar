package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.JobFingerprint;

public interface JobDeduplicationPort {

    boolean isAlreadySeen(JobFingerprint fingerprint);

    void markAsSeen(JobFingerprint fingerprint);
}
