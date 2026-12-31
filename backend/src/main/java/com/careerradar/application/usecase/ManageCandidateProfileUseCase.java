package com.careerradar.application.usecase;

import com.careerradar.application.dto.ResumeUploadResult;
import com.careerradar.application.dto.UpsertProfileCommand;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.DocumentStoragePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Use case managing the authenticated candidate's profile and resume upload.
 * Strictly bound to the Keycloak JWT 'sub' to guarantee zero IDOR.
 */
@Service
public class ManageCandidateProfileUseCase {

    public static final long MAX_RESUME_SIZE_BYTES = 5L * 1024L * 1024L;
    public static final String PDF_CONTENT_TYPE = "application/pdf";
    private static final int DEFAULT_MATCH_ALERT_THRESHOLD = 75;
    private static final byte[] PDF_MAGIC_BYTES = {'%', 'P', 'D', 'F', '-'};

    private final CandidateProfileRepository candidateProfileRepository;
    private final DocumentStoragePort documentStoragePort;
    private final Clock clock;

    public ManageCandidateProfileUseCase(
            CandidateProfileRepository candidateProfileRepository,
            DocumentStoragePort documentStoragePort,
            Clock clock
    ) {
        this.candidateProfileRepository = candidateProfileRepository;
        this.documentStoragePort = documentStoragePort;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CandidateProfile getProfile(String keycloakSub) {
        String validSub = requireKeycloakSub(keycloakSub);
        CandidateProfile profile = candidateProfileRepository.findByKeycloakSub(validSub)
                .orElseThrow(() -> new EntityNotFoundException("CandidateProfile", validSub));
        profile.assertOwnedBy(validSub);
        return profile;
    }

    @Transactional
    public CandidateProfile upsertProfile(String keycloakSub, UpsertProfileCommand command) {
        String validSub = requireKeycloakSub(keycloakSub);
        if (command == null) {
            throw new InvalidDomainValueException("Profile update payload must not be null");
        }

        Instant now = clock.instant();
        int threshold = command.matchAlertThreshold() != null
                ? command.matchAlertThreshold()
                : DEFAULT_MATCH_ALERT_THRESHOLD;

        Optional<CandidateProfile> existingOpt = candidateProfileRepository.findByKeycloakSub(validSub);
        if (existingOpt.isPresent()) {
            CandidateProfile existing = existingOpt.get();
            existing.assertOwnedBy(validSub);
            existing.updatePreferences(
                    command.fullName(),
                    command.headline(),
                    command.seniorityLevel(),
                    command.yearsOfExperience(),
                    command.location(),
                    command.skills(),
                    command.targetMarkets(),
                    command.acceptedContracts(),
                    command.acceptedWorkModels(),
                    command.currentEnglishLevel(),
                    command.minSalaryBrl(),
                    command.minSalaryUsd(),
                    threshold,
                    now
            );
            return candidateProfileRepository.save(existing);
        }

        CandidateProfile created = CandidateProfile.create(
                validSub,
                command.fullName(),
                command.email(),
                command.headline(),
                command.seniorityLevel(),
                command.yearsOfExperience(),
                command.location(),
                command.skills(),
                command.targetMarkets(),
                command.acceptedContracts(),
                command.acceptedWorkModels(),
                command.currentEnglishLevel(),
                command.minSalaryBrl(),
                command.minSalaryUsd(),
                threshold,
                now
        );
        return candidateProfileRepository.save(created);
    }

    @Transactional
    public ResumeUploadResult uploadResume(String keycloakSub, String originalFilename, byte[] content) {
        String validSub = requireKeycloakSub(keycloakSub);
        validatePdfBytes(content);

        CandidateProfile profile = candidateProfileRepository.findByKeycloakSub(validSub)
                .orElseThrow(() -> new EntityNotFoundException("CandidateProfile", validSub));
        profile.assertOwnedBy(validSub);

        Instant now = clock.instant();
        String sanitizedFileName = sanitizeFileName(originalFilename);
        String objectKey = "resumes/%s/resume-%d.pdf".formatted(profile.getId(), now.toEpochMilli());
        String storedKey = documentStoragePort.store(objectKey, content, PDF_CONTENT_TYPE);

        profile.updateResume(storedKey, null, now);
        candidateProfileRepository.save(profile);

        return new ResumeUploadResult(
                storedKey,
                sanitizedFileName,
                content.length,
                PDF_CONTENT_TYPE,
                now
        );
    }

    private static void validatePdfBytes(byte[] content) {
        if (content == null || content.length == 0) {
            throw new InvalidDomainValueException("Resume file must not be empty");
        }
        if (content.length > MAX_RESUME_SIZE_BYTES) {
            throw new InvalidDomainValueException(
                    "Resume file exceeds maximum allowed size of 5MB (5242880 bytes)"
            );
        }
        if (content.length < PDF_MAGIC_BYTES.length) {
            throw new InvalidDomainValueException(
                    "Invalid file format: file must be a valid PDF starting with %PDF- magic bytes"
            );
        }
        for (int i = 0; i < PDF_MAGIC_BYTES.length; i++) {
            if (content[i] != PDF_MAGIC_BYTES[i]) {
                throw new InvalidDomainValueException(
                        "Invalid file format: file must be a valid PDF starting with %PDF- magic bytes"
                );
            }
        }
    }

    private static String sanitizeFileName(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "resume.pdf";
        }
        String baseName = originalFilename.replace('\\', '/');
        int lastSlash = baseName.lastIndexOf('/');
        if (lastSlash >= 0) {
            baseName = baseName.substring(lastSlash + 1);
        }
        String cleaned = baseName.replaceAll("[^a-zA-Z0-9._-]", "_").trim();
        return cleaned.isBlank() ? "resume.pdf" : cleaned;
    }

    private static String requireKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new InvalidDomainValueException("Authenticated Keycloak subject (sub) must not be blank");
        }
        return keycloakSub.trim();
    }
}
