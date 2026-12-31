package com.careerradar.domain.service;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Immutable outcome of Stage 1 deterministic prefiltering.
 */
public record PrefilterResult(
        boolean passed,
        double skillOverlapRatio,
        Set<String> matchedSkills,
        Set<String> jobDetectedSkills,
        String rejectionReason
) {

    public PrefilterResult {
        matchedSkills = matchedSkills == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(matchedSkills));
        jobDetectedSkills = jobDetectedSkills == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(jobDetectedSkills));
    }

    public static PrefilterResult accepted(
            double skillOverlapRatio,
            Set<String> matchedSkills,
            Set<String> jobDetectedSkills
    ) {
        return new PrefilterResult(true, skillOverlapRatio, matchedSkills, jobDetectedSkills, null);
    }

    public static PrefilterResult rejected(
            double skillOverlapRatio,
            Set<String> matchedSkills,
            Set<String> jobDetectedSkills,
            String rejectionReason
    ) {
        return new PrefilterResult(false, skillOverlapRatio, matchedSkills, jobDetectedSkills, rejectionReason);
    }
}
