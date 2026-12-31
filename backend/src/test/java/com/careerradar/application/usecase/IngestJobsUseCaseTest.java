package com.careerradar.application.usecase;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.service.JobPostingIngestionService;
import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.event.JobIngestedEvent;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.DocumentStoragePort;
import com.careerradar.domain.port.out.JobDeduplicationPort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngestJobsUseCaseTest {

    @Mock
    private JobSourceClient sourceClient;

    @Mock
    private JobDeduplicationPort deduplicationPort;

    @Mock
    private JobPostingRepository jobPostingRepository;

    @Mock
    private DocumentStoragePort documentStoragePort;

    @Mock
    private JobEventPublisher jobEventPublisher;

    @Mock
    private JobMetricsPort jobMetricsPort;

    private Clock fixedClock;
    private IngestJobsUseCase useCase;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-03-16T10:00:00Z"), ZoneOffset.UTC);
        JobPostingIngestionService ingestionService = new JobPostingIngestionService(jobPostingRepository, documentStoragePort);
        useCase = new IngestJobsUseCase(
                List.of(sourceClient),
                deduplicationPort,
                ingestionService,
                jobEventPublisher,
                jobMetricsPort,
                fixedClock
        );
    }

    @Test
    void shouldStoreSnapshotPersistJobAndPublishEventForNewListing() {
        RawJobListing listing = sampleListing("ext-1", "Senior Java Engineer");
        JobFingerprint expectedFingerprint = JobFingerprint.generate("remotive", "Acme Global", "Senior Java Engineer", "ext-1");
        String expectedSnapshotKey = "snapshots/international/2026-03-16/" + expectedFingerprint.value() + ".json";

        when(sourceClient.sourceName()).thenReturn("remotive");
        when(sourceClient.supportedMarket()).thenReturn(JobMarket.INTERNATIONAL);
        when(sourceClient.fetchJobs()).thenReturn(List.of(listing));
        when(deduplicationPort.isAlreadySeen(expectedFingerprint)).thenReturn(false);
        when(jobPostingRepository.existsByFingerprint(expectedFingerprint)).thenReturn(false);
        when(documentStoragePort.store(eq(expectedSnapshotKey), any(byte[].class), eq("application/json")))
                .thenReturn(expectedSnapshotKey);
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionSummary summary = useCase.execute();

        assertThat(summary.totalFetched()).isEqualTo(1);
        assertThat(summary.totalIngested()).isEqualTo(1);
        assertThat(summary.totalDuplicatesSkipped()).isZero();
        assertThat(summary.totalFailed()).isZero();

        verify(documentStoragePort).store(eq(expectedSnapshotKey), any(byte[].class), eq("application/json"));
        verify(deduplicationPort).markAsSeen(expectedFingerprint);

        ArgumentCaptor<JobIngestedEvent> eventCaptor = ArgumentCaptor.forClass(JobIngestedEvent.class);
        verify(jobEventPublisher).publishJobIngested(eventCaptor.capture());
        verify(jobMetricsPort).recordJobIngested("remotive", JobMarket.INTERNATIONAL);
        assertThat(eventCaptor.getValue().fingerprint()).isEqualTo(expectedFingerprint);
        assertThat(eventCaptor.getValue().market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(eventCaptor.getValue().source()).isEqualTo("remotive");
    }

    @Test
    void shouldSkipDuplicateWhenDatabaseUniqueConstraintTriggers() {
        RawJobListing listing = sampleListing("ext-dup", "Duplicate Role");
        JobFingerprint fingerprint = JobFingerprint.generate("remotive", "Acme Global", "Duplicate Role", "ext-dup");

        when(sourceClient.sourceName()).thenReturn("remotive");
        when(sourceClient.supportedMarket()).thenReturn(JobMarket.INTERNATIONAL);
        when(sourceClient.fetchJobs()).thenReturn(List.of(listing));
        when(deduplicationPort.isAlreadySeen(fingerprint)).thenReturn(false);
        when(jobPostingRepository.existsByFingerprint(fingerprint)).thenReturn(false);
        when(documentStoragePort.store(any(), any(), any())).thenReturn("snapshots/international/2026-03-16/" + fingerprint.value() + ".json");
        when(jobPostingRepository.save(any(JobPosting.class))).thenThrow(new DuplicateJobPostingException(fingerprint));

        IngestionSummary summary = useCase.execute();

        assertThat(summary.totalIngested()).isZero();
        assertThat(summary.totalDuplicatesSkipped()).isEqualTo(1);
        verify(deduplicationPort).markAsSeen(fingerprint);
        verify(jobEventPublisher, never()).publishJobIngested(any());
        verify(jobMetricsPort, never()).recordJobIngested(any(), any());
    }

    private RawJobListing sampleListing(String externalId, String title) {
        return new RawJobListing(
                "remotive",
                externalId,
                title,
                "Acme Global",
                "Remote - LATAM",
                "Java 21 + Spring Boot",
                "https://remotive.com/jobs/" + externalId,
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring"),
                Instant.parse("2026-03-15T12:00:00Z"),
                "{\"id\":\"" + externalId + "\"}"
        );
    }
}
