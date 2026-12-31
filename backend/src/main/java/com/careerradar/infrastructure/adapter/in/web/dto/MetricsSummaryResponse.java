package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.MetricsSummary;
import com.careerradar.domain.model.vo.ApplicationStatus;

import java.util.List;
import java.util.Map;

public record MetricsSummaryResponse(
        MarketTotalsResponse marketTotals,
        List<ScoreBucketResponse> scoreDistribution,
        Map<ApplicationStatus, Long> kanbanFunnel,
        List<SkillCountResponse> topMissingSkills
) {
    public static MetricsSummaryResponse from(MetricsSummary summary) {
        return new MetricsSummaryResponse(
                new MarketTotalsResponse(
                        summary.marketTotals().nationalBr(),
                        summary.marketTotals().international(),
                        summary.marketTotals().total()
                ),
                summary.scoreDistribution().stream()
                        .map(bucket -> new ScoreBucketResponse(bucket.range(), bucket.count()))
                        .toList(),
                summary.kanbanFunnel(),
                summary.topMissingSkills().stream()
                        .map(skill -> new SkillCountResponse(skill.skill(), skill.count()))
                        .toList()
        );
    }

    public record MarketTotalsResponse(
            long nationalBr,
            long international,
            long total
    ) {
    }

    public record ScoreBucketResponse(
            String range,
            long count
    ) {
    }

    public record SkillCountResponse(
            String skill,
            long count
    ) {
    }
}
