package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.infrastructure.adapter.in.web.dto.IngestionTriggerResponse;
import com.careerradar.infrastructure.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/ingestion")
@Tag(name = "Admin Ingestion", description = "Administrative endpoints to manually trigger job ingestion (requires ROLE_ADMIN)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AdminIngestionController {

    private final IngestJobsUseCase ingestJobsUseCase;

    public AdminIngestionController(IngestJobsUseCase ingestJobsUseCase) {
        this.ingestJobsUseCase = ingestJobsUseCase;
    }

    @PostMapping("/trigger")
    @Operation(
            summary = "Trigger job ingestion manually",
            description = "Runs the idempotent multi-market job ingestion pipeline across all enabled sources or a single specified source."
    )
    public ResponseEntity<IngestionTriggerResponse> triggerIngestion(
            @Parameter(description = "Optional source name filter (e.g., github-issues-br, adzuna, remotive, greenhouse)")
            @RequestParam(name = "source", required = false) String source
    ) {
        IngestionSummary summary = ingestJobsUseCase.execute(source);
        return ResponseEntity.ok(IngestionTriggerResponse.from(summary));
    }
}
