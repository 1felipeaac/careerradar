package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.ReconciliationSummary;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.application.usecase.ReconcileExpiredJobsUseCase;
import com.careerradar.infrastructure.adapter.in.web.dto.IngestionTriggerResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.ReconciliationTriggerResponse;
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
@Tag(name = "Admin Ingestion", description = "Administrative endpoints to manually trigger job ingestion and closed-job reconciliation (requires ROLE_ADMIN)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AdminIngestionController {

    private final IngestJobsUseCase ingestJobsUseCase;
    private final ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase;

    public AdminIngestionController(
            IngestJobsUseCase ingestJobsUseCase,
            ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase
    ) {
        this.ingestJobsUseCase = ingestJobsUseCase;
        this.reconcileExpiredJobsUseCase = reconcileExpiredJobsUseCase;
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

    @PostMapping("/reconcile")
    @Operation(
            summary = "Reconcile and archive closed or expired job postings",
            description = "Checks active persisted jobs against freshness/closed-signal rules and live source availability (GitHub API, Greenhouse API, HTTP URL liveness), archiving closed postings."
    )
    public ResponseEntity<ReconciliationTriggerResponse> triggerReconciliation(
            @Parameter(description = "Optional source name filter (e.g., github-issues-br, adzuna, remotive, greenhouse)")
            @RequestParam(name = "source", required = false) String source,
            @Parameter(description = "Whether to perform live remote URL/API liveness verification (defaults to configured policy)")
            @RequestParam(name = "checkLiveUrls", required = false) Boolean checkLiveUrls,
            @Parameter(description = "Maximum number of active postings to inspect (1-1000)")
            @RequestParam(name = "limit", required = false) Integer limit
    ) {
        ReconciliationSummary summary = reconcileExpiredJobsUseCase.execute(source, checkLiveUrls, limit);
        return ResponseEntity.ok(ReconciliationTriggerResponse.from(summary));
    }
}
