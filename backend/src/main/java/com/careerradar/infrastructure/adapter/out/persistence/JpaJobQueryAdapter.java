package com.careerradar.infrastructure.adapter.out.persistence;

import com.careerradar.domain.model.entity.ApplicationTracker;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobSortField;
import com.careerradar.domain.model.vo.SortDirection;
import com.careerradar.domain.port.out.JobQueryPort;
import com.careerradar.domain.port.out.JobSearchCriteria;
import com.careerradar.domain.port.out.JobWithMatch;
import com.careerradar.domain.port.out.PageResult;
import com.careerradar.infrastructure.adapter.out.persistence.entity.JobPostingJpaEntity;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.ApplicationTrackerPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.JobPostingPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.mapper.MatchEvaluationPersistenceMapper;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataApplicationTrackerRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataJobPostingRepository;
import com.careerradar.infrastructure.adapter.out.persistence.repository.SpringDataMatchEvaluationRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * PostgreSQL-backed query adapter supporting multi-market filtering, JSONB skill matching,
 * score/publication sorting, and strict candidate-scoped match evaluation joins.
 */
@Repository
public class JpaJobQueryAdapter implements JobQueryPort {

    private final EntityManager entityManager;
    private final SpringDataJobPostingRepository jobPostingRepository;
    private final SpringDataMatchEvaluationRepository matchEvaluationRepository;
    private final SpringDataApplicationTrackerRepository applicationTrackerRepository;
    private final JobPostingPersistenceMapper jobMapper;
    private final MatchEvaluationPersistenceMapper matchMapper;
    private final ApplicationTrackerPersistenceMapper applicationMapper;

    public JpaJobQueryAdapter(
            EntityManager entityManager,
            SpringDataJobPostingRepository jobPostingRepository,
            SpringDataMatchEvaluationRepository matchEvaluationRepository,
            SpringDataApplicationTrackerRepository applicationTrackerRepository,
            JobPostingPersistenceMapper jobMapper,
            MatchEvaluationPersistenceMapper matchMapper,
            ApplicationTrackerPersistenceMapper applicationMapper
    ) {
        this.entityManager = entityManager;
        this.jobPostingRepository = jobPostingRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.applicationTrackerRepository = applicationTrackerRepository;
        this.jobMapper = jobMapper;
        this.matchMapper = matchMapper;
        this.applicationMapper = applicationMapper;
    }

    @Override
    public PageResult<JobWithMatch> searchJobs(
            UUID candidateProfileId,
            String ownerKeycloakSub,
            JobSearchCriteria criteria
    ) {
        if (criteria.minScore() != null && candidateProfileId == null) {
            return PageResult.of(List.of(), criteria.page(), criteria.size(), 0L);
        }

        StringBuilder fromAndWhere = new StringBuilder(" FROM job_postings jp ");
        Map<String, Object> params = new HashMap<>();

        if (candidateProfileId != null) {
            fromAndWhere.append(" LEFT JOIN match_evaluations me ON me.job_posting_id = jp.id AND me.candidate_profile_id = :candidateProfileId ");
            params.put("candidateProfileId", candidateProfileId);
        }

        fromAndWhere.append(" WHERE 1 = 1 ");

        if (!criteria.includeArchived()) {
            fromAndWhere.append(" AND jp.status <> 'ARCHIVED' ");
        }
        if (criteria.market() != null) {
            fromAndWhere.append(" AND jp.market = :market ");
            params.put("market", criteria.market().name());
        }
        if (criteria.workModel() != null) {
            fromAndWhere.append(" AND jp.work_model = :workModel ");
            params.put("workModel", criteria.workModel().name());
        }
        if (criteria.contractType() != null) {
            fromAndWhere.append(" AND jp.contract_type = :contractType ");
            params.put("contractType", criteria.contractType().name());
        }
        if (criteria.englishLevel() != null) {
            fromAndWhere.append(" AND jp.english_requirement = :englishLevel ");
            params.put("englishLevel", criteria.englishLevel().name());
        }
        if (criteria.minScore() != null) {
            fromAndWhere.append(" AND me.total_score >= :minScore ");
            params.put("minScore", criteria.minScore());
        }
        if (criteria.skill() != null) {
            String skillLike = "%" + criteria.skill().toLowerCase(Locale.ROOT) + "%";
            if (candidateProfileId != null) {
                fromAndWhere.append("""
                         AND (
                            EXISTS (SELECT 1 FROM jsonb_array_elements_text(jp.tags) t WHERE LOWER(t) LIKE :skillLike)
                            OR (me.id IS NOT NULL AND EXISTS (SELECT 1 FROM jsonb_array_elements_text(me.matched_skills) ms WHERE LOWER(ms) LIKE :skillLike))
                            OR LOWER(jp.title) LIKE :skillLike
                            OR LOWER(jp.description) LIKE :skillLike
                         )
                        """);
            } else {
                fromAndWhere.append("""
                         AND (
                            EXISTS (SELECT 1 FROM jsonb_array_elements_text(jp.tags) t WHERE LOWER(t) LIKE :skillLike)
                            OR LOWER(jp.title) LIKE :skillLike
                            OR LOWER(jp.description) LIKE :skillLike
                         )
                        """);
            }
            params.put("skillLike", skillLike);
        }
        if (criteria.search() != null) {
            String searchLike = "%" + criteria.search().toLowerCase(Locale.ROOT) + "%";
            fromAndWhere.append("""
                     AND (
                        LOWER(jp.title) LIKE :searchLike
                        OR LOWER(jp.company) LIKE :searchLike
                        OR LOWER(jp.description) LIKE :searchLike
                        OR LOWER(COALESCE(jp.location, '')) LIKE :searchLike
                     )
                    """);
            params.put("searchLike", searchLike);
        }

        Query countQuery = entityManager.createNativeQuery("SELECT COUNT(*) " + fromAndWhere);
        applyParameters(countQuery, params);
        long totalElements = ((Number) countQuery.getSingleResult()).longValue();
        if (totalElements == 0) {
            return PageResult.of(List.of(), criteria.page(), criteria.size(), 0L);
        }

        String orderBy = resolveOrderBy(criteria.sortBy(), criteria.sortDirection(), candidateProfileId != null);
        Query idsQuery = entityManager.createNativeQuery("SELECT jp.id " + fromAndWhere + orderBy);
        applyParameters(idsQuery, params);
        idsQuery.setFirstResult(criteria.page() * criteria.size());
        idsQuery.setMaxResults(criteria.size());

        @SuppressWarnings("unchecked")
        List<Object> rawIds = idsQuery.getResultList();
        if (rawIds.isEmpty()) {
            return PageResult.of(List.of(), criteria.page(), criteria.size(), totalElements);
        }

        List<UUID> orderedIds = rawIds.stream()
                .map(id -> id instanceof UUID uuid ? uuid : UUID.fromString(id.toString()))
                .toList();

        Map<UUID, JobPosting> jobsById = jobPostingRepository.findAllById(orderedIds).stream()
                .map(jobMapper::toDomain)
                .collect(Collectors.toMap(JobPosting::getId, Function.identity()));

        Map<UUID, MatchEvaluation> evaluationsByJobId = candidateProfileId == null
                ? Map.of()
                : matchEvaluationRepository.findAllByCandidateProfileIdAndJobPostingIdIn(candidateProfileId, orderedIds)
                        .stream()
                        .map(matchMapper::toDomain)
                        .collect(Collectors.toMap(MatchEvaluation::getJobPostingId, Function.identity()));

        Map<UUID, ApplicationTracker> trackersByJobId = (ownerKeycloakSub == null || ownerKeycloakSub.isBlank())
                ? Map.of()
                : applicationTrackerRepository.findAllByOwnerKeycloakSubAndJobPostingIdIn(ownerKeycloakSub, orderedIds)
                        .stream()
                        .map(applicationMapper::toDomain)
                        .collect(Collectors.toMap(ApplicationTracker::getJobPostingId, Function.identity()));

        List<JobWithMatch> content = new ArrayList<>(orderedIds.size());
        for (UUID jobId : orderedIds) {
            JobPosting job = jobsById.get(jobId);
            if (job != null) {
                content.add(new JobWithMatch(
                        job,
                        evaluationsByJobId.get(jobId),
                        trackersByJobId.get(jobId)
                ));
            }
        }

        return PageResult.of(content, criteria.page(), criteria.size(), totalElements);
    }

    @Override
    public Map<JobMarket, Long> countJobsByMarket() {
        Map<JobMarket, Long> counts = new EnumMap<>(JobMarket.class);
        for (JobMarket market : JobMarket.values()) {
            counts.put(market, 0L);
        }
        for (Object[] row : jobPostingRepository.countGroupedByMarket()) {
            if (row[0] != null && row[1] != null) {
                JobMarket market = JobMarket.valueOf(row[0].toString());
                long count = ((Number) row[1]).longValue();
                counts.put(market, count);
            }
        }
        return counts;
    }

    private static void applyParameters(Query query, Map<String, Object> params) {
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            query.setParameter(entry.getKey(), entry.getValue());
        }
    }

    private static String resolveOrderBy(JobSortField sortBy, SortDirection direction, boolean hasCandidateProfile) {
        boolean ascending = direction == SortDirection.ASC;
        return switch (sortBy) {
            case TOTAL_SCORE -> {
                if (!hasCandidateProfile) {
                    yield ascending
                            ? " ORDER BY jp.published_at ASC NULLS LAST, jp.ingested_at ASC, jp.id ASC "
                            : " ORDER BY jp.published_at DESC NULLS LAST, jp.ingested_at DESC, jp.id ASC ";
                }
                yield ascending
                        ? " ORDER BY COALESCE(me.total_score, 101) ASC, jp.published_at DESC NULLS LAST, jp.ingested_at DESC, jp.id ASC "
                        : " ORDER BY COALESCE(me.total_score, -1) DESC, jp.published_at DESC NULLS LAST, jp.ingested_at DESC, jp.id ASC ";
            }
            case PUBLISHED_AT -> ascending
                    ? " ORDER BY jp.published_at ASC NULLS LAST, jp.ingested_at ASC, jp.id ASC "
                    : " ORDER BY jp.published_at DESC NULLS LAST, jp.ingested_at DESC, jp.id ASC ";
        };
    }
}
