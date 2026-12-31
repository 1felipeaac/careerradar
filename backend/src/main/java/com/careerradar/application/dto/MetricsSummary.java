package com.careerradar.application.dto;

import com.careerradar.domain.model.vo.ApplicationStatus;

import java.util.List;
import java.util.Map;

public record MetricsSummary(
        MarketTotals marketTotals,
        List<ScoreBucket> scoreDistribution,
        Map<ApplicationStatus, Long> kanbanFunnel,
        List<SkillCount> topMissingSkills
) {
    public record MarketTotals(
            long nationalBr,
            long international,
            long total
    ) {
    }

    public record ScoreBucket(
            String range,
            long count
    ) {
    }

    public record SkillCount(
            String skill,
            long count
    ) {
    }
}
