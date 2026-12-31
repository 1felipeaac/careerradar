package com.careerradar.application.usecase;

import com.careerradar.application.dto.ResumeUploadResult;
import com.careerradar.application.dto.UpsertProfileCommand;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.DocumentStoragePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManageCandidateProfileUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");

    @Mock
    private CandidateProfileRepository candidateProfileRepository;

    @Mock
    private DocumentStoragePort documentStoragePort;

    private ManageCandidateProfileUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ManageCandidateProfileUseCase(
                candidateProfileRepository,
                documentStoragePort,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldCreateNewProfileWhenAbsentForKeycloakSub() {
        when(candidateProfileRepository.findByKeycloakSub("sub-1")).thenReturn(Optional.empty());
        when(candidateProfileRepository.save(any(CandidateProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpsertProfileCommand command = new UpsertProfileCommand(
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java Engineer",
                SeniorityLevel.SENIOR,
                7,
                "São Paulo, SP",
                Set.of("Java", "Spring Boot"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                new BigDecimal("15000.00"),
                new BigDecimal("6000.00"),
                80
        );

        CandidateProfile saved = useCase.upsertProfile("sub-1", command);

        assertThat(saved.getKeycloakSub()).isEqualTo("sub-1");
        assertThat(saved.getFullName()).isEqualTo("Felipe Silva");
        assertThat(saved.getMinSalaryBrl()).isEqualByComparingTo("15000.00");
        assertThat(saved.getMinSalaryUsd()).isEqualByComparingTo("6000.00");
        assertThat(saved.getMatchAlertThreshold()).isEqualTo(80);
    }

    @Test
    void shouldUploadValidPdfResumeToS3AndUpdateProfile() {
        CandidateProfile existing = CandidateProfile.create(
                "sub-1",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java Engineer",
                SeniorityLevel.SENIOR,
                6,
                "São Paulo",
                Set.of("java"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                new BigDecimal("12000.00"),
                null,
                75,
                NOW
        );
        when(candidateProfileRepository.findByKeycloakSub("sub-1")).thenReturn(Optional.of(existing));
        when(documentStoragePort.store(anyString(), any(byte[].class), eq("application/pdf")))
                .thenAnswer(inv -> inv.getArgument(0));
        when(candidateProfileRepository.save(any(CandidateProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        byte[] pdfBytes = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

        ResumeUploadResult result = useCase.uploadResume("sub-1", "../my resume.pdf", pdfBytes);

        assertThat(result.resumeS3Key()).startsWith("resumes/" + existing.getId() + "/resume-").endsWith(".pdf");
        assertThat(result.fileName()).isEqualTo("my_resume.pdf");
        assertThat(result.contentType()).isEqualTo("application/pdf");
        assertThat(result.sizeBytes()).isEqualTo(pdfBytes.length);
        assertThat(existing.getResumeS3Key()).isEqualTo(result.resumeS3Key());
        verify(documentStoragePort).store(eq(result.resumeS3Key()), eq(pdfBytes), eq("application/pdf"));
    }

    @Test
    void shouldRejectNonPdfMagicBytes() {
        byte[] fakePdf = "This is plain text masquerading as a PDF".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> useCase.uploadResume("sub-1", "fake.pdf", fakePdf))
                .isInstanceOf(InvalidDomainValueException.class)
                .hasMessageContaining("%PDF-");

        verifyNoInteractions(documentStoragePort);
        verifyNoInteractions(candidateProfileRepository);
    }

    @Test
    void shouldRejectPdfLargerThan5Mb() {
        byte[] oversized = new byte[(int) ManageCandidateProfileUseCase.MAX_RESUME_SIZE_BYTES + 1];
        oversized[0] = '%';
        oversized[1] = 'P';
        oversized[2] = 'D';
        oversized[3] = 'F';
        oversized[4] = '-';

        assertThatThrownBy(() -> useCase.uploadResume("sub-1", "huge.pdf", oversized))
                .isInstanceOf(InvalidDomainValueException.class)
                .hasMessageContaining("5MB");

        verifyNoInteractions(documentStoragePort);
    }

    @Test
    void shouldThrowNotFoundWhenProfileMissingOnGet() {
        when(candidateProfileRepository.findByKeycloakSub("sub-missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.getProfile("sub-missing"))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
