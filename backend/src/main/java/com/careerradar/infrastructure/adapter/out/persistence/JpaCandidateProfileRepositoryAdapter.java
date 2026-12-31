package com.careerradar.infrastructure.adapter.out.persistence;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.infrastructure.adapter.out.persistence.entity.CandidateProfileJpaEntity;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.CandidateProfilePersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataCandidateProfileRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaCandidateProfileRepositoryAdapter implements CandidateProfileRepository {

    private final SpringDataCandidateProfileRepository springDataRepository;
    private final CandidateProfilePersistenceMapper mapper;

    public JpaCandidateProfileRepositoryAdapter(
            SpringDataCandidateProfileRepository springDataRepository,
            CandidateProfilePersistenceMapper mapper
    ) {
        this.springDataRepository = springDataRepository;
        this.mapper = mapper;
    }

    @Override
    public CandidateProfile save(CandidateProfile profile) {
        CandidateProfileJpaEntity saved = springDataRepository.saveAndFlush(mapper.toEntity(profile));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<CandidateProfile> findById(UUID id) {
        return springDataRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<CandidateProfile> findByKeycloakSub(String keycloakSub) {
        return springDataRepository.findByKeycloakSub(keycloakSub).map(mapper::toDomain);
    }

    @Override
    public List<CandidateProfile> findAll() {
        return springDataRepository.findAll().stream()
                .map(mapper::toDomain)
                .toList();
    }
}
