package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.vo.ApplicationStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationTrackerRepository {

    ApplicationTracker save(ApplicationTracker tracker);

    Optional<ApplicationTracker> findById(UUID id);

    Optional<ApplicationTracker> findByCandidateProfileIdAndJobPostingId(UUID candidateProfileId, UUID jobPostingId);

    List<ApplicationTracker> findAllByOwnerKeycloakSub(String ownerKeycloakSub);

    List<ApplicationTracker> findAllByOwnerKeycloakSubAndStatus(String ownerKeycloakSub, ApplicationStatus status);
}
