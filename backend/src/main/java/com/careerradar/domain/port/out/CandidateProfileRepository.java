package com.careerradar.domain.port.out;

import com.careerradar.domain.model.entity.CandidateProfile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CandidateProfileRepository {

    CandidateProfile save(CandidateProfile profile);

    Optional<CandidateProfile> findById(UUID id);

    Optional<CandidateProfile> findByKeycloakSub(String keycloakSub);

    List<CandidateProfile> findAll();
}
