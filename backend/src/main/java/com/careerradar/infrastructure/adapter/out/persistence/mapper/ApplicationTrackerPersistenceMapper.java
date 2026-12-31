package com.careerradar.infrastructure.adapter.out.persistence.mapper;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.vo.ApplicationStatus;
import com.careerradar.infrastructure.adapter.out.persistence.entity.ApplicationTrackerJpaEntity;
import org.springframework.stereotype.Component;

@Component
public class ApplicationTrackerPersistenceMapper {

    public ApplicationTrackerJpaEntity toEntity(ApplicationTracker domain) {
        return new ApplicationTrackerJpaEntity(
                domain.getId(),
                domain.getCandidateProfileId(),
                domain.getOwnerKeycloakSub(),
                domain.getJobPostingId(),
                domain.getStatus().name(),
                domain.getNotes(),
                domain.getAppliedAt(),
                domain.getCreatedAt(),
                domain.getUpdatedAt()
        );
    }

    public ApplicationTracker toDomain(ApplicationTrackerJpaEntity entity) {
        return ApplicationTracker.reconstitute(
                entity.getId(),
                entity.getCandidateProfileId(),
                entity.getOwnerKeycloakSub(),
                entity.getJobPostingId(),
                ApplicationStatus.valueOf(entity.getStatus()),
                entity.getNotes(),
                entity.getAppliedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
