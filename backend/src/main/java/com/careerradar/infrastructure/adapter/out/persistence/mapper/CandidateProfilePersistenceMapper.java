package com.careerradar.infrastructure.adapter.out.persistence.mapper;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.infrastructure.adapter.out.persistence.entity.CandidateProfileJpaEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Explicit mapper between CandidateProfile domain aggregate and CandidateProfileJpaEntity.
 */
@Component
public class CandidateProfilePersistenceMapper {

    public CandidateProfileJpaEntity toEntity(CandidateProfile domain) {
        return new CandidateProfileJpaEntity(
                domain.getId(),
                domain.getKeycloakSub(),
                domain.getFullName(),
                domain.getEmail(),
                domain.getHeadline(),
                domain.getSeniorityLevel().name(),
                domain.getYearsOfExperience(),
                domain.getLocation(),
                new ArrayList<>(domain.getSkills()),
                domain.getTargetMarkets().stream().map(Enum::name).toList(),
                domain.getAcceptedContracts().stream().map(Enum::name).toList(),
                domain.getAcceptedWorkModels().stream().map(Enum::name).toList(),
                domain.getCurrentEnglishLevel().name(),
                domain.getMinSalaryBrl(),
                domain.getMinSalaryUsd(),
                domain.getMatchAlertThreshold(),
                domain.getResumeS3Key(),
                domain.getResumeText(),
                domain.getCreatedAt(),
                domain.getUpdatedAt()
        );
    }

    public CandidateProfile toDomain(CandidateProfileJpaEntity entity) {
        Set<String> skills = entity.getSkills() != null
                ? new LinkedHashSet<>(entity.getSkills())
                : new LinkedHashSet<>();

        return CandidateProfile.reconstitute(
                entity.getId(),
                entity.getKeycloakSub(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getHeadline(),
                SeniorityLevel.valueOf(entity.getSeniorityLevel()),
                entity.getYearsOfExperience(),
                entity.getLocation(),
                skills,
                toEnumSet(entity.getTargetMarkets(), JobMarket.class),
                toEnumSet(entity.getAcceptedContracts(), ContractType.class),
                toEnumSet(entity.getAcceptedWorkModels(), WorkModel.class),
                EnglishRequirement.valueOf(entity.getCurrentEnglishLevel()),
                entity.getMinSalaryBrl(),
                entity.getMinSalaryUsd(),
                entity.getMatchAlertThreshold(),
                entity.getResumeS3Key(),
                entity.getResumeText(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private static <E extends Enum<E>> Set<E> toEnumSet(List<String> names, Class<E> enumType) {
        EnumSet<E> result = EnumSet.noneOf(enumType);
        if (names != null) {
            for (String name : names) {
                if (name != null && !name.isBlank()) {
                    result.add(Enum.valueOf(enumType, name));
                }
            }
        }
        return result;
    }
}
