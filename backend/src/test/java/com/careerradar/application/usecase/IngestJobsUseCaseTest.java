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
import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityVerifierPort;
import com.careerradar.domain.port.out.JobDeduplicationPort;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.domain.service.JobListingValidityPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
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

    @Mock
    private JobAvailabilityVerifierPort availabilityVerifier;

    private Clock fixedClock;
    private JobPostingIngestionService ingestionService;
    private IngestJobsUseCase useCase;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-03-16T10:00:00Z"), ZoneOffset.UTC);
        ingestionService = new JobPostingIngestionService(jobPostingRepository, documentStoragePort);
        useCase = new IngestJobsUseCase(
                List.of(sourceClient),
                deduplicationPort,
                ingestionService,
                jobEventPublisher,
                jobMetricsPort,
                new JobListingValidityPolicy(Duration.ofDays(30)),
                availabilityVerifier,
                false,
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

    @Test
    void shouldSkipClosedAndExpiredListingsBeforePersistingAndCacheTheirFingerprints() {
        RawJobListing staleListing = new RawJobListing(
                "remotive", "ext-old", "Old Java Role", "Acme Global", "Remote",
                "Java 21", "https://remotive.com/jobs/ext-old",
                JobMarket.INTERNATIONAL, WorkModel.REMOTE, ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2, SeniorityLevel.SENIOR, null,
                Set.of("java"), Instant.parse("2026-01-01T12:00:00Z"), "{}"
        );
        RawJobListing closedListing = new RawJobListing(
                "github-issues-br", "repo#10", "[ENCERRADA] Java Dev", "FinTech", "Remoto",
                "Vaga encerrada", "https://github.com/backend-br/vagas/issues/10",
                JobMarket.NATIONAL_BR, WorkModel.REMOTE, ContractType.CLT,
                EnglishRequirement.NONE_PT_BR, SeniorityLevel.MID, null,
                Set.of("java", "vaga encerrada"), Instant.parse("2026-03-15T12:00:00Z"), "{}"
        );

        when(sourceClient.sourceName()).thenReturn("remotive");
        when(sourceClient.supportedMarket()).thenReturn(JobMarket.INTERNATIONAL);
        when(sourceClient.fetchJobs()).thenReturn(List.of(staleListing, closedListing));
        when(deduplicationPort.isAlreadySeen(any())).thenReturn(false);

        IngestionSummary summary = useCase.execute();

        assertThat(summary.totalFetched()).isEqualTo(2);
        assertThat(summary.totalIngested()).isZero();
        assertThat(summary.totalSkippedClosedOrExpired()).isEqualTo(2);
        verify(jobPostingRepository, never()).save(any());
        verify(documentStoragePort, never()).store(any(), any(), any());
        verify(jobEventPublisher, never()).publishJobIngested(any());
        verify(jobMetricsPort).recordJobSkipped("remotive", JobMarket.INTERNATIONAL, "expired_age");
        verify(jobMetricsPort).recordJobSkipped("github-issues-br", JobMarket.NATIONAL_BR, "closed_label");
    }

    @Test
    void shouldSkipAggregatorListingWhenLiveUrlCheckReturnsClosedAndPersistWhenUnknown() {
        IngestJobsUseCase liveCheckingUseCase = new IngestJobsUseCase(
                List.of(sourceClient),
                deduplicationPort,
                ingestionService,
                jobEventPublisher,
                jobMetricsPort,
                new JobListingValidityPolicy(Duration.ofDays(30)),
                availabilityVerifier,
                true,
                fixedClock
        );

        RawJobListing deadUrlListing = sampleListing("ext-dead", "Dead Aggregator Job");
        RawJobListing wafListing = sampleListing("ext-waf", "WAF Protected Job");

        when(sourceClient.sourceName()).thenReturn("remotive");
        when(sourceClient.supportedMarket()).thenReturn(JobMarket.INTERNATIONAL);
        when(sourceClient.fetchJobs()).thenReturn(List.of(deadUrlListing, wafListing));
        when(deduplicationPort.isAlreadySeen(any())).thenReturn(false);
        when(availabilityVerifier.checkAvailability("remotive", "ext-dead", deadUrlListing.sourceUrl()))
                .thenReturn(JobAvailabilityCheckResult.closed("HTTP 404"));
        when(availabilityVerifier.checkAvailability("remotive", "ext-waf", wafListing.sourceUrl()))
                .thenReturn(JobAvailabilityCheckResult.unknown("HTTP 403"));
        when(jobPostingRepository.existsByFingerprint(any())).thenReturn(false);
        when(documentStoragePort.store(any(), any(), any())).thenReturn("snapshots/key.json");
        when(jobPostingRepository.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionSummary summary = liveCheckingUseCase.execute();

        assertThat(summary.totalFetched()).isEqualTo(2);
        assertThat(summary.totalIngested()).isEqualTo(1);
        assertThat(summary.totalSkippedClosedOrExpired()).isEqualTo(1);
        verify(jobMetricsPort).recordJobSkipped("remotive", JobMarket.INTERNATIONAL, "remote_closed");
        verify(jobMetricsPort).recordJobIngested("remotive", JobMarket.INTERNATIONAL);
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
