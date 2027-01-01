package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.BatchEvaluationSummary;
import com.careerradar.application.dto.ManualEvaluationResult;
import com.careerradar.application.usecase.EvaluateJobMatchUseCase;
import com.careerradar.application.usecase.QueryJobsUseCase;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobSortField;
import com.careerradar.domain.model.vo.SortDirection;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobSearchCriteria;
import com.careerradar.domain.port.out.JobWithMatch;
import com.careerradar.domain.port.out.PageResult;
import com.careerradar.infrastructure.adapter.in.web.dto.BatchJobEvaluationResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.JobDetailResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.JobSummaryResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.ManualJobEvaluationResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.PagedResponse;
import com.careerradar.infrastructure.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jobs")
@Tag(name = "Jobs", description = "Search, filter, inspect, and manually evaluate multi-market job opportunities")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class JobController {

    private final QueryJobsUseCase queryJobsUseCase;
    private final EvaluateJobMatchUseCase evaluateJobMatchUseCase;

    public JobController(
            QueryJobsUseCase queryJobsUseCase,
            EvaluateJobMatchUseCase evaluateJobMatchUseCase
    ) {
        this.queryJobsUseCase = queryJobsUseCase;
        this.evaluateJobMatchUseCase = evaluateJobMatchUseCase;
    }

    @GetMapping
    @Operation(
            summary = "Search and filter job postings",
            description = "Returns a paginated list of jobs enriched with the authenticated candidate's match score and Kanban status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated job list returned"),
            @ApiResponse(responseCode = "400", description = "Invalid query parameter",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PagedResponse<JobSummaryResponse>> searchJobs(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "Market filter (NATIONAL_BR or INTERNATIONAL)")
            @RequestParam(name = "market", required = false) JobMarket market,
            @Parameter(description = "Work model filter (REMOTE, HYBRID, ONSITE)")
            @RequestParam(name = "workModel", required = false) WorkModel workModel,
            @Parameter(description = "Contract type filter (CLT, PJ, CONTRACTOR_B2B, EOR, VISA_SPONSORSHIP, UNKNOWN)")
            @RequestParam(name = "contractType", required = false) ContractType contractType,
            @Parameter(description = "Required English level filter")
            @RequestParam(name = "englishLevel", required = false) EnglishRequirement englishLevel,
            @Parameter(description = "Minimum match score (0-100)")
            @RequestParam(name = "minScore", required = false) Integer minScore,
            @Parameter(description = "Skill keyword filter (matches tags, matchedSkills, title, or description)")
            @RequestParam(name = "skill", required = false) String skill,
            @Parameter(description = "Free-text search in title, company, description, or location")
            @RequestParam(name = "search", required = false) String search,
            @Parameter(description = "Sort expression: totalScore,desc | totalScore,asc | publishedAt,desc | publishedAt,asc")
            @RequestParam(name = "sort", defaultValue = "totalScore,desc") String sort,
            @Parameter(description = "Zero-based page index")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size (1-100)")
            @RequestParam(name = "size", defaultValue = "20") int size,
            @Parameter(description = "When true, includes closed/expired ARCHIVED postings (defaults to false)")
            @RequestParam(name = "includeArchived", defaultValue = "false") boolean includeArchived
    ) {
        ParsedSort parsedSort = parseSort(sort);
        JobSearchCriteria criteria = new JobSearchCriteria(
                market,
                workModel,
                contractType,
                englishLevel,
                minScore,
                skill,
                search,
                parsedSort.field(),
                parsedSort.direction(),
                page,
                size,
                includeArchived
        );

        PageResult<JobWithMatch> result = queryJobsUseCase.searchJobs(jwt.getSubject(), criteria);
        return ResponseEntity.ok(PagedResponse.from(result, JobSummaryResponse::from));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get job details with full match evaluation breakdown",
            description = "Returns the full job posting along with the authenticated candidate's MatchEvaluation breakdown."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job detail returned"),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Job posting not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<JobDetailResponse> getJobDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") UUID id
    ) {
        JobWithMatch detail = queryJobsUseCase.getJobDetail(jwt.getSubject(), id);
        return ResponseEntity.ok(JobDetailResponse.from(detail));
    }

    @PostMapping("/{id}/evaluate")
    @Operation(
            summary = "Manually evaluate or recalculate match for a specific job",
            description = "Runs the two-stage matching pipeline for a specific job against the authenticated candidate's profile."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job match evaluated (or returned as prefilter-rejected / already evaluated)"),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Candidate profile or job posting not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Job posting is archived and cannot be evaluated",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "AI provider rejected the evaluation request",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "503", description = "AI provider temporarily unavailable or rate-limited",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ManualJobEvaluationResponse> evaluateJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") UUID id,
            @Parameter(description = "When true (default), recalculates match even if an evaluation already exists")
            @RequestParam(name = "force", defaultValue = "true") boolean force,
            @Parameter(description = "When true, skips Stage 1 deterministic prefilter and sends directly to AI")
            @RequestParam(name = "bypassPrefilter", defaultValue = "false") boolean bypassPrefilter
    ) {
        ManualEvaluationResult result = evaluateJobMatchUseCase.evaluateForCandidate(
                jwt.getSubject(),
                id,
                force,
                bypassPrefilter
        );
        return ResponseEntity.ok(ManualJobEvaluationResponse.from(result));
    }

    @PostMapping("/evaluate")
    @Operation(
            summary = "Manually evaluate recent jobs in batch for the authenticated candidate",
            description = "Evaluates recent non-archived jobs against the authenticated candidate's profile. By default evaluates only jobs not yet evaluated for this candidate."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Batch evaluation completed with summary counts"),
            @ApiResponse(responseCode = "400", description = "Invalid limit parameter (must be between 1 and 100)",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Candidate profile not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<BatchJobEvaluationResponse> evaluateJobsBatch(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "When true, recalculates jobs that already have an evaluation for this candidate")
            @RequestParam(name = "force", defaultValue = "false") boolean force,
            @Parameter(description = "When true, also re-checks jobs previously marked as REJECTED_PREFILTER")
            @RequestParam(name = "includeRejectedPrefilter", defaultValue = "false") boolean includeRejectedPrefilter,
            @Parameter(description = "Maximum number of recent jobs to process (1-100)")
            @RequestParam(name = "limit", defaultValue = "20") int limit
    ) {
        BatchEvaluationSummary summary = evaluateJobMatchUseCase.evaluateBatchForCandidate(
                jwt.getSubject(),
                force,
                includeRejectedPrefilter,
                limit
        );
        return ResponseEntity.ok(BatchJobEvaluationResponse.from(summary));
    }

    private static ParsedSort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return new ParsedSort(JobSortField.TOTAL_SCORE, SortDirection.DESC);
        }
        String[] parts = sortParam.split(",");
        String fieldRaw = parts[0].trim();
        JobSortField field = switch (fieldRaw) {
            case "totalScore", "total_score" -> JobSortField.TOTAL_SCORE;
            case "publishedAt", "published_at" -> JobSortField.PUBLISHED_AT;
            default -> throw new InvalidDomainValueException(
                    "Invalid sort field '%s'. Allowed fields: totalScore, publishedAt".formatted(fieldRaw)
            );
        };

        SortDirection direction = SortDirection.DESC;
        if (parts.length > 1 && !parts[1].isBlank()) {
            String dirRaw = parts[1].trim().toUpperCase(Locale.ROOT);
            direction = switch (dirRaw) {
                case "ASC" -> SortDirection.ASC;
                case "DESC" -> SortDirection.DESC;
                default -> throw new InvalidDomainValueException(
                        "Invalid sort direction '%s'. Allowed directions: asc, desc".formatted(parts[1].trim())
                );
            };
        }
        return new ParsedSort(field, direction);
    }

    private record ParsedSort(JobSortField field, SortDirection direction) {
    }
}
