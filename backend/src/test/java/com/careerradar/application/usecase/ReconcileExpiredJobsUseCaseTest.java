package com.careerradar.application.usecase;

import com.careerradar.application.dto.ReconciliationSummary;
import com.careerradar.application.service.JobArchivalService;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityVerifierPort;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.service.JobListingValidityPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
class ReconcileExpiredJobsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-06-15T12:00:00Z");

    @Mock
    private JobPostingRepository jobPostingRepository;

    @Mock
    private JobArchivalService jobArchivalService;

    @Mock
    private JobAvailabilityVerifierPort availabilityVerifier;

    @Mock
    private JobMetricsPort jobMetricsPort;

    private ReconcileExpiredJobsUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ReconcileExpiredJobsUseCase(
                jobPostingRepository,
                jobArchivalService,
                new JobListingValidityPolicy(Duration.ofDays(30)),
                availabilityVerifier,
                jobMetricsPort,
                200,
                true,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldArchiveExpiredAndRemotelyClosedJobsWhileKeepingOpenAndUnverifiedActive() {
        JobPosting staleJob = sampleJob("github-issues-br", "repo#1", "Java Senior", NOW.minus(Duration.ofDays(45)));
        JobPosting closedRemotelyJob = sampleJob("greenhouse", "nubank:2", "Staff Engineer", NOW.minus(Duration.ofDays(5)));
        JobPosting openJob = sampleJob("remotive", "3", "Backend Java", NOW.minus(Duration.ofDays(2)));
        JobPosting wafUnknownJob = sampleJob("adzuna", "br:4", "Fullstack Dev", NOW.minus(Duration.ofDays(4)));

        when(jobPostingRepository.findActiveForReconciliation(null, 200))
                .thenReturn(List.of(staleJob, closedRemotelyJob, openJob, wafUnknownJob));
        when(jobArchivalService.archiveIfActive(staleJob.getId(), NOW)).thenReturn(true);
        when(jobArchivalService.archiveIfActive(closedRemotelyJob.getId(), NOW)).thenReturn(true);

        when(availabilityVerifier.checkAvailability("greenhouse", "nubank:2", closedRemotelyJob.getSourceUrl()))
                .thenReturn(JobAvailabilityCheckResult.closed("Greenhouse 404"));
        when(availabilityVerifier.checkAvailability("remotive", "3", openJob.getSourceUrl()))
                .thenReturn(JobAvailabilityCheckResult.open());
        when(availabilityVerifier.checkAvailability("adzuna", "br:4", wafUnknownJob.getSourceUrl()))
                .thenReturn(JobAvailabilityCheckResult.unknown("HTTP 403"));

        ReconciliationSummary summary = useCase.execute();

        assertThat(summary.totalChecked()).isEqualTo(4);
        assertThat(summary.archivedByValidityPolicy()).isEqualTo(1);
        assertThat(summary.archivedByLiveCheck()).isEqualTo(1);
        assertThat(summary.totalArchived()).isEqualTo(2);
        assertThat(summary.stillOpen()).isEqualTo(1);
        assertThat(summary.unverified()).isEqualTo(1);
        assertThat(summary.failed()).isZero();

        verify(jobArchivalService).archiveIfActive(staleJob.getId(), NOW);
        verify(jobArchivalService).archiveIfActive(closedRemotelyJob.getId(), NOW);
        verify(jobArchivalService, never()).archiveIfActive(eq(openJob.getId()), any());
        verify(jobArchivalService, never()).archiveIfActive(eq(wafUnknownJob.getId()), any());
        verify(availabilityVerifier, never()).checkAvailability(eq("github-issues-br"), eq("repo#1"), any());

        verify(jobMetricsPort).recordJobArchived("github-issues-br", JobMarket.NATIONAL_BR, "expired_age");
        verify(jobMetricsPort).recordJobArchived("greenhouse", JobMarket.NATIONAL_BR, "remote_closed");
    }

    @Test
    void shouldSkipLiveChecksWhenCheckLiveUrlsIsFalse() {
        JobPosting freshJob = sampleJob("remotive", "99", "Java Engineer", NOW.minus(Duration.ofDays(3)));
        when(jobPostingRepository.findActiveForReconciliation("remotive", 50))
                .thenReturn(List.of(freshJob));

        ReconciliationSummary summary = useCase.execute("remotive", false, 50);

        assertThat(summary.totalChecked()).isEqualTo(1);
        assertThat(summary.stillOpen()).isEqualTo(1);
        assertThat(summary.totalArchived()).isZero();
        verify(availabilityVerifier, never()).checkAvailability(any(), any(), any());
    }

    private static JobPosting sampleJob(String source, String externalId, String title, Instant publishedAt) {
        return JobPosting.ingest(
                JobFingerprint.generate(source, "Acme", title, externalId),
                source,
                externalId,
                title,
                "Acme",
                "Remote",
                "Java 21 + Spring Boot",
                "https://example.com/jobs/" + externalId,
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java"),
                publishedAt,
                publishedAt
        );
    }
}
