package com.careerradar.application.usecase;

import com.careerradar.application.dto.ApplicationWithJob;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.ApplicationTrackerRepository;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManageApplicationsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-04-01T12:00:00Z");

    @Mock
    private ApplicationTrackerRepository applicationTrackerRepository;
    @Mock
    private CandidateProfileRepository candidateProfileRepository;
    @Mock
    private JobPostingRepository jobPostingRepository;
    @Mock
    private MatchEvaluationRepository matchEvaluationRepository;

    private ManageApplicationsUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ManageApplicationsUseCase(
                applicationTrackerRepository,
                candidateProfileRepository,
                jobPostingRepository,
                matchEvaluationRepository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldRejectIdorAttemptWhenAnotherUserUpdatesApplication() {
        UUID applicationId = UUID.randomUUID();
        ApplicationTracker userBTracker = ApplicationTracker.reconstitute(
                applicationId,
                UUID.randomUUID(),
                "keycloak-user-b",
                UUID.randomUUID(),
                ApplicationStatus.SAVED,
                "Private notes",
                null,
                NOW,
                NOW
        );
        when(applicationTrackerRepository.findById(applicationId)).thenReturn(Optional.of(userBTracker));

        assertThatThrownBy(() -> useCase.updateApplication("keycloak-user-a", applicationId, ApplicationStatus.APPLIED, "Hijack"))
                .isInstanceOf(UnauthorizedAccessException.class);

        verify(applicationTrackerRepository, never()).save(any());
    }

    @Test
    void shouldCreateAndMoveApplicationForAuthenticatedOwner() {
        CandidateProfile profile = CandidateProfile.create(
                "keycloak-user-a",
                "User A",
                "usera@careerradar.dev",
                "Dev",
                SeniorityLevel.SENIOR,
                5,
                "SP",
                Set.of("java"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                null,
                null,
                75,
                NOW
        );
        JobPosting job = JobPosting.ingest(
                JobFingerprint.generate("github-br", "Acme", "Java Dev", "1"),
                "github-br",
                "1",
                "Java Dev",
                "Acme",
                "Remote",
                "Java Spring",
                "https://example.com/1",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java"),
                NOW,
                NOW
        );

        when(candidateProfileRepository.findByKeycloakSub("keycloak-user-a")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(job.getId())).thenReturn(Optional.of(job));
        when(applicationTrackerRepository.findByCandidateProfileIdAndJobPostingId(profile.getId(), job.getId()))
                .thenReturn(Optional.empty());
        when(applicationTrackerRepository.save(any(ApplicationTracker.class))).thenAnswer(inv -> inv.getArgument(0));
        when(matchEvaluationRepository.findByJobPostingIdAndCandidateProfileId(job.getId(), profile.getId()))
                .thenReturn(Optional.empty());

        ApplicationWithJob created = useCase.createApplication("keycloak-user-a", job.getId(), ApplicationStatus.APPLIED, "Sent CV");

        assertThat(created.application().getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(created.application().getAppliedAt()).isEqualTo(NOW);
        assertThat(created.application().getNotes()).isEqualTo("Sent CV");
        assertThat(created.jobPosting().getTitle()).isEqualTo("Java Dev");
    }

    @Test
    void shouldRejectDuplicateApplicationForSameJob() {
        CandidateProfile profile = CandidateProfile.create(
                "keycloak-user-a",
                "User A",
                "usera@careerradar.dev",
                "Dev",
                SeniorityLevel.MID,
                4,
                "SP",
                Set.of("java"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                null,
                null,
                75,
                NOW
        );
        UUID jobId = UUID.randomUUID();
        JobPosting job = JobPosting.reconstitute(
                jobId,
                JobFingerprint.generate("remotive", "Co", "Role", "2"),
                "remotive",
                "2",
                "Role",
                "Co",
                "Remote",
                "Desc",
                "https://example.com/2",
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                ContractType.CONTRACTOR_B2B,
                EnglishRequirement.B2,
                SeniorityLevel.MID,
                null,
                Set.of("java"),
                null,
                com.careerradar.domain.model.vo.JobStatus.EVALUATED,
                NOW,
                NOW,
                NOW
        );
        ApplicationTracker existing = ApplicationTracker.saveForLater(profile.getId(), "keycloak-user-a", jobId, null, NOW);

        when(candidateProfileRepository.findByKeycloakSub("keycloak-user-a")).thenReturn(Optional.of(profile));
        when(jobPostingRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(applicationTrackerRepository.findByCandidateProfileIdAndJobPostingId(profile.getId(), jobId))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> useCase.createApplication("keycloak-user-a", jobId, ApplicationStatus.SAVED, null))
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}
