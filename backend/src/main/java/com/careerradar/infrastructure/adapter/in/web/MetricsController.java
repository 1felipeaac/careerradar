package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.MetricsSummary;
import com.careerradar.application.usecase.GetMetricsSummaryUseCase;
import com.careerradar.infrastructure.adapter.in.web.dto.MetricsSummaryResponse;
import com.careerradar.infrastructure.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/metrics")
@Tag(name = "Metrics", description = "Candidate-scoped multi-market job and pipeline analytics")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class MetricsController {

    private final GetMetricsSummaryUseCase getMetricsSummaryUseCase;

    public MetricsController(GetMetricsSummaryUseCase getMetricsSummaryUseCase) {
        this.getMetricsSummaryUseCase = getMetricsSummaryUseCase;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Get candidate analytics summary",
            description = "Returns BR vs International market totals, match score distribution, Kanban funnel counts, and top missing skills."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Analytics summary returned"),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<MetricsSummaryResponse> getSummary(@AuthenticationPrincipal Jwt jwt) {
        MetricsSummary summary = getMetricsSummaryUseCase.getSummary(jwt.getSubject());
        return ResponseEntity.ok(MetricsSummaryResponse.from(summary));
    }
}
