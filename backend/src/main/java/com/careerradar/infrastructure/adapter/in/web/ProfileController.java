package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.ResumeUploadResult;
import com.careerradar.application.usecase.ManageCandidateProfileUseCase;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.infrastructure.adapter.in.web.dto.CandidateProfileResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.ResumeUploadResponse;
import com.careerradar.infrastructure.adapter.in.web.dto.UpsertProfileRequest;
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
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/profile")
@Tag(name = "Candidate Profile", description = "Manage authenticated candidate profile, matching preferences, and PDF resume")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ProfileController {

    private final ManageCandidateProfileUseCase manageCandidateProfileUseCase;

    public ProfileController(ManageCandidateProfileUseCase manageCandidateProfileUseCase) {
        this.manageCandidateProfileUseCase = manageCandidateProfileUseCase;
    }

    @GetMapping
    @Operation(
            summary = "Get authenticated candidate profile",
            description = "Returns the career profile owned by the authenticated Keycloak JWT subject (sub)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Candidate profile returned"),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Profile not created yet",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<CandidateProfileResponse> getProfile(@AuthenticationPrincipal Jwt jwt) {
        CandidateProfile profile = manageCandidateProfileUseCase.getProfile(jwt.getSubject());
        return ResponseEntity.ok(CandidateProfileResponse.from(profile));
    }

    @PutMapping
    @Operation(
            summary = "Create or update authenticated candidate profile",
            description = "Upserts profile details, skills, target markets (BR/International), contracts, work models, salary floors, and English level."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Candidate profile saved"),
            @ApiResponse(responseCode = "400", description = "Validation error",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<CandidateProfileResponse> upsertProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpsertProfileRequest request
    ) {
        CandidateProfile saved = manageCandidateProfileUseCase.upsertProfile(jwt.getSubject(), request.toCommand());
        return ResponseEntity.ok(CandidateProfileResponse.from(saved));
    }

    @PostMapping(value = "/resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Upload candidate resume (PDF)",
            description = "Validates PDF magic bytes (%PDF-) and maximum size of 5MB before storing the resume in S3/MinIO."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resume uploaded successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid PDF file or exceeds 5MB limit",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Candidate profile not found",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ResumeUploadResponse> uploadResume(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "PDF resume file (max 5MB, must start with %PDF- magic bytes)")
            @RequestParam("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new InvalidDomainValueException("Resume file must not be empty");
        }
        if (file.getSize() > ManageCandidateProfileUseCase.MAX_RESUME_SIZE_BYTES) {
            throw new InvalidDomainValueException("Resume file exceeds maximum allowed size of 5MB (5242880 bytes)");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new InvalidDomainValueException("Unable to read uploaded resume file", ex);
        }

        ResumeUploadResult result = manageCandidateProfileUseCase.uploadResume(
                jwt.getSubject(),
                file.getOriginalFilename(),
                content
        );
        return ResponseEntity.ok(ResumeUploadResponse.from(result));
    }
}
