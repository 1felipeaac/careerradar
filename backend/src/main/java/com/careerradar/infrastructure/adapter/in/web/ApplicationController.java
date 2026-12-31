package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.ApplicationWithJob;
import com.careerradar.application.usecase.ManageApplicationsUseCase;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.infrastructure.adapter.in.web.dto.ApplicationResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.CreateApplicationRequest;
import com.careerradar.infrastructure.adapter.in.web.dto.UpdateApplicationRequest;
import com.careerradar.infrastructure.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/applications")
@Tag(name = "Applications (Kanban)", description = "Manage the candidate's personal Kanban application pipeline")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ApplicationController {

    private final ManageApplicationsUseCase manageApplicationsUseCase;

    public ApplicationController(ManageApplicationsUseCase manageApplicationsUseCase) {
        this.manageApplicationsUseCase = manageApplicationsUseCase;
    }

    @PostMapping
    @Operation(
            summary = "Track a job posting in the Kanban pipeline",
            description = "Creates a new application entry (default status SAVED) bound to the authenticated Keycloak subject."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Application created"),
            @ApiResponse(responseCode = "400", description = "Validation error",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Candidate profile or job posting not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Job posting is already tracked by this candidate",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ApplicationResponse> createApplication(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateApplicationRequest request
    ) {
        ApplicationWithJob created = manageApplicationsUseCase.createApplication(
                jwt.getSubject(),
                request.jobPostingId(),
                request.status(),
                request.notes()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApplicationResponse.from(created));
    }

    @GetMapping
    @Operation(
            summary = "List candidate's tracked applications",
            description = "Returns all Kanban applications owned by the authenticated Keycloak subject, optionally filtered by status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Applications returned"),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<ApplicationResponse>> listApplications(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "Optional Kanban status filter (SAVED, APPLIED, INTERVIEW, OFFER, REJECTED)")
            @RequestParam(name = "status", required = false) ApplicationStatus status
    ) {
        List<ApplicationResponse> responses = manageApplicationsUseCase.listApplications(jwt.getSubject(), status)
                .stream()
                .map(ApplicationResponse::from)
                .toList();
        return ResponseEntity.ok(responses);
    }

    @PatchMapping("/{id}")
    @Operation(
            summary = "Update Kanban status or notes for an application",
            description = "Moves an application between SAVED, APPLIED, INTERVIEW, OFFER, REJECTED and/or updates notes. Enforces strict ownership validation."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Application updated"),
            @ApiResponse(responseCode = "400", description = "Invalid request payload",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Forbidden (IDOR protection: application belongs to another user)",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Application not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ApplicationResponse> updateApplication(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateApplicationRequest request
    ) {
        ApplicationWithJob updated = manageApplicationsUseCase.updateApplication(
                jwt.getSubject(),
                id,
                request.status(),
                request.notes()
        );
        return ResponseEntity.ok(ApplicationResponse.from(updated));
    }
}
