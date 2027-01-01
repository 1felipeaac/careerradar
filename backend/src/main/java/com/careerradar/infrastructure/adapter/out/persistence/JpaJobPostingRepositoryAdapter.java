package com.careerradar.infrastructure.adapter.out.persistence;

import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.infrastructure.adapter.out.persistence.entity.JobPostingJpaEntity;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.JobPostingPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataJobPostingRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class JpaJobPostingRepositoryAdapter implements JobPostingRepository {

    private final SpringDataJobPostingRepository springDataRepository;
    private final JobPostingPersistenceMapper mapper;

    public JpaJobPostingRepositoryAdapter(
            SpringDataJobPostingRepository springDataRepository,
            JobPostingPersistenceMapper mapper
    ) {
        this.springDataRepository = springDataRepository;
        this.mapper = mapper;
    }

    @Override
    public JobPosting save(JobPosting jobPosting) {
        try {
            JobPostingJpaEntity saved = springDataRepository.saveAndFlush(mapper.toEntity(jobPosting));
            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isFingerprintConstraintViolation(ex)) {
                throw new DuplicateJobPostingException(jobPosting.getFingerprint());
            }
            throw ex;
        }
    }

    @Override
    public Optional<JobPosting> findById(UUID id) {
        return springDataRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<JobPosting> findByFingerprint(JobFingerprint fingerprint) {
        return springDataRepository.findByFingerprint(fingerprint.value()).map(mapper::toDomain);
    }

    @Override
    public boolean existsByFingerprint(JobFingerprint fingerprint) {
        return springDataRepository.existsByFingerprint(fingerprint.value());
    }

    @Override
    public List<JobPosting> findRecentByStatuses(Set<JobStatus> statuses, int limit) {
        if (statuses == null || statuses.isEmpty() || limit <= 0) {
            return List.of();
        }
        List<String> statusNames = statuses.stream().map(JobStatus::name).toList();
        return springDataRepository.findByStatusInOrderByIngestedAtDesc(statusNames, PageRequest.of(0, limit))
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<JobPosting> findActiveForReconciliation(String source, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        PageRequest pageable = PageRequest.of(0, limit);
        List<JobPostingJpaEntity> entities = (source == null || source.isBlank())
                ? springDataRepository.findByStatusNotOrderByUpdatedAtAsc(JobStatus.ARCHIVED.name(), pageable)
                : springDataRepository.findBySourceIgnoreCaseAndStatusNotOrderByUpdatedAtAsc(
                        source.trim(),
                        JobStatus.ARCHIVED.name(),
                        pageable
                );
        return entities.stream().map(mapper::toDomain).toList();
    }

    private boolean isFingerprintConstraintViolation(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && (message.contains("uq_job_postings_fingerprint")
                    || message.contains("idx_job_postings_fingerprint")
                    || message.contains("fingerprint"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
