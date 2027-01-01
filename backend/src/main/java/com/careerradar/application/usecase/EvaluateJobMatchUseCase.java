package com.careerradar.application.usecase;

import com.careerradar.application.dto.BatchEvaluationSummary;
import com.careerradar.application.dto.EvaluationOutcome;
import com.careerradar.application.dto.ManualEvaluationResult;
import com.careerradar.application.service.JobEvaluationPersistenceService;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.event.HighMatchFoundEvent;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.domain.port.out.AiJobAnalyzerPort;
import com.careerradar.domain.port.out.CandidateProfileRepository;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.domain.port.out.JobMetricsPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.domain.port.out.MatchEvaluationRepository;
import com.careerradar.domain.service.DeterministicJobFilterService;
import com.careerradar.domain.service.MatchScoringPolicy;
import com.careerradar.domain.service.PrefilterResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Two-stage hybrid job matching use case:
 * Stage 1: Pure deterministic prefilter (market rules + skill overlap) avoiding unnecessary AI spend.
 * Stage 2: Gemini structured analysis + multi-market weighted scoring + HighMatchFoundEvent publication.
 */
@Service
public class EvaluateJobMatchUseCase {

    public static final int DEFAULT_BATCH_LIMIT = 20;
    public static final int MAX_BATCH_LIMIT = 100;
    private static final String MDC_CORRELATION_ID_KEY = "correlationId";

    private static final Logger log = LoggerFactory.getLogger(EvaluateJobMatchUseCase.class);

    private final JobPostingRepository jobPostingRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final MatchEvaluationRepository matchEvaluationRepository;
    private final DeterministicJobFilterService deterministicJobFilterService;
    private final MatchScoringPolicy matchScoringPolicy;
    private final AiJobAnalyzerPort aiJobAnalyzerPort;
    private final JobEvaluationPersistenceService persistenceService;
    private final JobEventPublisher jobEventPublisher;
    private final JobMetricsPort jobMetricsPort;
    private final Clock clock;

    public EvaluateJobMatchUseCase(
            JobPostingRepository jobPostingRepository,
            CandidateProfileRepository candidateProfileRepository,
            MatchEvaluationRepository matchEvaluationRepository,
            DeterministicJobFilterService deterministicJobFilterService,
            MatchScoringPolicy matchScoringPolicy,
            AiJobAnalyzerPort aiJobAnalyzerPort,
            JobEvaluationPersistenceService persistenceService,
            JobEventPublisher jobEventPublisher,
            JobMetricsPort jobMetricsPort,
            Clock clock
    ) {
        this.jobPostingRepository = jobPostingRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.matchEvaluationRepository = matchEvaluationRepository;
        this.deterministicJobFilterService = deterministicJobFilterService;
        this.matchScoringPolicy = matchScoringPolicy;
        this.aiJobAnalyzerPort = aiJobAnalyzerPort;
        this.persistenceService = persistenceService;
        this.jobEventPublisher = jobEventPublisher;
        this.jobMetricsPort = jobMetricsPort != null ? jobMetricsPort : JobMetricsPort.NO_OP;
        this.clock = clock;
    }

    public EvaluationOutcome execute(UUID jobPostingId, String correlationId) {
        JobPosting jobPosting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new EntityNotFoundException("JobPosting", jobPostingId));

        if (jobPosting.getStatus() == JobStatus.ARCHIVED || jobPosting.getStatus() == JobStatus.REJECTED_PREFILTER) {
            log.info("Skipping evaluation for job {} with terminal status {}", jobPostingId, jobPosting.getStatus());
            return new EvaluationOutcome(jobPostingId, jobPosting.getStatus(), 0, 0, 0);
        }

        List<CandidateProfile> profiles = candidateProfileRepository.findAll();
        if (profiles.isEmpty()) {
            log.info("No candidate profiles found while evaluating job {}; leaving status as {}",
                    jobPostingId, jobPosting.getStatus());
            return new EvaluationOutcome(jobPostingId, jobPosting.getStatus(), 0, 0, 0);
        }

        int evaluatedCount = 0;
        int alreadyEvaluatedCount = 0;
        int prefilterRejectedCount = 0;
        int highMatchesPublished = 0;

        for (CandidateProfile profile : profiles) {
            Optional<MatchEvaluation> existing = matchEvaluationRepository
                    .findByJobPostingIdAndCandidateProfileId(jobPosting.getId(), profile.getId());
            if (existing.isPresent()) {
                alreadyEvaluatedCount++;
                log.debug("Job {} already evaluated for candidate {}, skipping duplicate evaluation",
                        jobPosting.getId(), profile.getId());
                continue;
            }

            PrefilterResult prefilter = deterministicJobFilterService.evaluate(jobPosting, profile);
            if (!prefilter.passed()) {
                prefilterRejectedCount++;
                log.info("Stage 1 prefilter rejected job {} ({}) for candidate {}: {}",
                        jobPosting.getId(), jobPosting.getMarket(), profile.getId(), prefilter.rejectionReason());
                continue;
            }

            log.info("Stage 1 prefilter passed for job {} ({}) and candidate {} (overlap={}%, matched={})",
                    jobPosting.getId(),
                    jobPosting.getMarket(),
                    profile.getId(),
                    Math.round(prefilter.skillOverlapRatio() * 100),
                    prefilter.matchedSkills());

            JobMarket effectiveMarket = jobPosting.getMarket();
            AiJobAnalysisResult aiResult = analyzeWithMetrics(jobPosting, profile, effectiveMarket);
            Instant evaluatedAt = clock.instant();

            MatchScore englishViabilityScore = resolveEnglishViabilityScore(effectiveMarket, jobPosting, profile, aiResult);
            MatchScore totalScore = matchScoringPolicy.calculateTotalScore(
                    effectiveMarket,
                    aiResult.stackScore(),
                    aiResult.seniorityDomainScore(),
                    aiResult.eligibilitySalaryScore(),
                    englishViabilityScore
            );

            MatchEvaluation evaluation = MatchEvaluation.create(
                    jobPosting.getId(),
                    profile.getId(),
                    totalScore,
                    aiResult.stackScore(),
                    aiResult.seniorityDomainScore(),
                    aiResult.eligibilitySalaryScore(),
                    englishViabilityScore,
                    aiResult.matchedSkills(),
                    aiResult.missingSkills(),
                    aiResult.redFlags(),
                    aiResult.tailoringSuggestions(),
                    aiResult.summary(),
                    aiResult.modelUsed(),
                    evaluatedAt
            );

            MatchEvaluation savedEvaluation = persistenceService.saveEvaluationAndMarkJobEvaluated(
                    jobPosting,
                    aiResult,
                    evaluation,
                    evaluatedAt
            );
            evaluatedCount++;

            int threshold = profile.getMatchAlertThreshold();
            if (savedEvaluation.isHighMatch(threshold)) {
                HighMatchFoundEvent highMatchEvent = new HighMatchFoundEvent(
                        savedEvaluation.getId(),
                        jobPosting.getId(),
                        profile.getId(),
                        effectiveMarket,
                        savedEvaluation.getTotalScore(),
                        evaluatedAt,
                        correlationId
                );
                jobEventPublisher.publishHighMatchFound(highMatchEvent);
                jobMetricsPort.recordJobMatched(effectiveMarket);
                highMatchesPublished++;
                log.info("Published HighMatchFoundEvent for job {} and candidate {} (score={} >= threshold={})",
                        jobPosting.getId(), profile.getId(), savedEvaluation.getTotalScore().value(), threshold);
            }
        }

        if (evaluatedCount == 0 && alreadyEvaluatedCount == 0 && prefilterRejectedCount > 0
                && jobPosting.getStatus() == JobStatus.INGESTED) {
            persistenceService.markJobRejectedByPrefilter(jobPosting, clock.instant());
            log.info("Job {} marked as REJECTED_PREFILTER after failing Stage 1 for all {} candidate profile(s)",
                    jobPosting.getId(), prefilterRejectedCount);
        }

        return new EvaluationOutcome(
                jobPosting.getId(),
                jobPosting.getStatus(),
                evaluatedCount,
                prefilterRejectedCount,
                highMatchesPublished
        );
    }

    /**
     * Manually evaluates (or recalculates) a single job posting for the authenticated candidate.
     */
    public ManualEvaluationResult evaluateForCandidate(
            String keycloakSub,
            UUID jobPostingId,
            boolean force,
            boolean bypassPrefilter
    ) {
        String validSub = requireKeycloakSub(keycloakSub);
        CandidateProfile profile = loadOwnedProfile(validSub);
        JobPosting jobPosting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new EntityNotFoundException("JobPosting", jobPostingId));

        if (jobPosting.getStatus() == JobStatus.ARCHIVED) {
            throw new InvalidStateTransitionException("JobPosting", JobStatus.ARCHIVED, JobStatus.EVALUATED);
        }

        String correlationId = resolveCorrelationId();
        return evaluateSingleJobForProfile(jobPosting, profile, force, bypassPrefilter, correlationId);
    }

    /**
     * Manually evaluates recent non-archived jobs in batch for the authenticated candidate.
     */
    public BatchEvaluationSummary evaluateBatchForCandidate(
            String keycloakSub,
            boolean force,
            boolean includeRejectedPrefilter,
            int limit
    ) {
        String validSub = requireKeycloakSub(keycloakSub);
        if (limit < 1 || limit > MAX_BATCH_LIMIT) {
            throw new InvalidDomainValueException(
                    "Batch evaluation limit must be between 1 and %d, got: %d".formatted(MAX_BATCH_LIMIT, limit)
            );
        }

        CandidateProfile profile = loadOwnedProfile(validSub);

        Set<JobStatus> statuses = EnumSet.of(JobStatus.INGESTED, JobStatus.EVALUATED);
        if (includeRejectedPrefilter) {
            statuses.add(JobStatus.REJECTED_PREFILTER);
        }

        List<JobPosting> jobs = jobPostingRepository.findRecentByStatuses(statuses, limit);

        String previousCorrelationId = MDC.get(MDC_CORRELATION_ID_KEY);
        String correlationId = (previousCorrelationId != null && !previousCorrelationId.isBlank())
                ? previousCorrelationId
                : UUID.randomUUID().toString();
        boolean boundLocally = previousCorrelationId == null || previousCorrelationId.isBlank();
        if (boundLocally) {
            MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
        }

        int evaluated = 0;
        int alreadyEvaluated = 0;
        int rejectedByPrefilter = 0;
        int highMatchesPublished = 0;
        int failed = 0;

        try {
            for (JobPosting job : jobs) {
                try {
                    ManualEvaluationResult result = evaluateSingleJobForProfile(
                            job,
                            profile,
                            force,
                            false,
                            correlationId
                    );
                    switch (result.outcome()) {
                        case EVALUATED -> {
                            evaluated++;
                            if (result.highMatchPublished()) {
                                highMatchesPublished++;
                            }
                        }
                        case ALREADY_EVALUATED -> alreadyEvaluated++;
                        case REJECTED_PREFILTER -> rejectedByPrefilter++;
                    }
                } catch (RuntimeException ex) {
                    failed++;
                    log.warn("Manual batch evaluation failed for job {} and candidate {} [correlationId={}]: {}",
                            job.getId(), profile.getId(), correlationId, ex.getMessage());
                }
            }

            log.info("Manual batch evaluation finished for candidate {} [correlationId={}]: total={}, evaluated={}, alreadyEvaluated={}, rejectedPrefilter={}, highMatches={}, failed={}",
                    profile.getId(), correlationId, jobs.size(), evaluated, alreadyEvaluated,
                    rejectedByPrefilter, highMatchesPublished, failed);

            return new BatchEvaluationSummary(
                    correlationId,
                    jobs.size(),
                    evaluated,
                    alreadyEvaluated,
                    rejectedByPrefilter,
                    highMatchesPublished,
                    failed
            );
        } finally {
            if (boundLocally) {
                MDC.remove(MDC_CORRELATION_ID_KEY);
            }
        }
    }

    private ManualEvaluationResult evaluateSingleJobForProfile(
            JobPosting jobPosting,
            CandidateProfile profile,
            boolean force,
            boolean bypassPrefilter,
            String correlationId
    ) {
        Optional<MatchEvaluation> existing = matchEvaluationRepository
                .findByJobPostingIdAndCandidateProfileId(jobPosting.getId(), profile.getId());
        if (existing.isPresent() && !force) {
            log.debug("Job {} already evaluated for candidate {} and force=false, returning existing evaluation",
                    jobPosting.getId(), profile.getId());
            return new ManualEvaluationResult(
                    jobPosting.getId(),
                    jobPosting.getStatus(),
                    ManualEvaluationResult.Outcome.ALREADY_EVALUATED,
                    null,
                    false,
                    existing.get()
            );
        }

        if (!bypassPrefilter) {
            PrefilterResult prefilter = deterministicJobFilterService.evaluate(jobPosting, profile);
            if (!prefilter.passed()) {
                log.info("Manual evaluation Stage 1 prefilter rejected job {} ({}) for candidate {}: {}",
                        jobPosting.getId(), jobPosting.getMarket(), profile.getId(), prefilter.rejectionReason());
                return new ManualEvaluationResult(
                        jobPosting.getId(),
                        jobPosting.getStatus(),
                        ManualEvaluationResult.Outcome.REJECTED_PREFILTER,
                        prefilter.rejectionReason(),
                        false,
                        null
                );
            }
        }

        JobMarket effectiveMarket = jobPosting.getMarket();
        AiJobAnalysisResult aiResult = analyzeWithMetrics(jobPosting, profile, effectiveMarket);
        Instant evaluatedAt = clock.instant();

        MatchScore englishViabilityScore = resolveEnglishViabilityScore(effectiveMarket, jobPosting, profile, aiResult);
        MatchScore totalScore = matchScoringPolicy.calculateTotalScore(
                effectiveMarket,
                aiResult.stackScore(),
                aiResult.seniorityDomainScore(),
                aiResult.eligibilitySalaryScore(),
                englishViabilityScore
        );

        MatchEvaluation evaluation = existing.isPresent()
                ? existing.get().recalculate(
                        totalScore,
                        aiResult.stackScore(),
                        aiResult.seniorityDomainScore(),
                        aiResult.eligibilitySalaryScore(),
                        englishViabilityScore,
                        aiResult.matchedSkills(),
                        aiResult.missingSkills(),
                        aiResult.redFlags(),
                        aiResult.tailoringSuggestions(),
                        aiResult.summary(),
                        aiResult.modelUsed(),
                        evaluatedAt
                )
                : MatchEvaluation.create(
                        jobPosting.getId(),
                        profile.getId(),
                        totalScore,
                        aiResult.stackScore(),
                        aiResult.seniorityDomainScore(),
                        aiResult.eligibilitySalaryScore(),
                        englishViabilityScore,
                        aiResult.matchedSkills(),
                        aiResult.missingSkills(),
                        aiResult.redFlags(),
                        aiResult.tailoringSuggestions(),
                        aiResult.summary(),
                        aiResult.modelUsed(),
                        evaluatedAt
                );

        if (jobPosting.getStatus() == JobStatus.REJECTED_PREFILTER) {
            jobPosting.reopenForEvaluation(evaluatedAt);
        }

        MatchEvaluation savedEvaluation = persistenceService.saveEvaluationAndMarkJobEvaluated(
                jobPosting,
                aiResult,
                evaluation,
                evaluatedAt
        );

        boolean highMatchPublished = false;
        int threshold = profile.getMatchAlertThreshold();
        if (savedEvaluation.isHighMatch(threshold) && !savedEvaluation.isAlertSent()) {
            HighMatchFoundEvent highMatchEvent = new HighMatchFoundEvent(
                    savedEvaluation.getId(),
                    jobPosting.getId(),
                    profile.getId(),
                    effectiveMarket,
                    savedEvaluation.getTotalScore(),
                    evaluatedAt,
                    correlationId
            );
            jobEventPublisher.publishHighMatchFound(highMatchEvent);
            jobMetricsPort.recordJobMatched(effectiveMarket);
            highMatchPublished = true;
            log.info("Published HighMatchFoundEvent from manual evaluation for job {} and candidate {} (score={} >= threshold={})",
                    jobPosting.getId(), profile.getId(), savedEvaluation.getTotalScore().value(), threshold);
        }

        return new ManualEvaluationResult(
                jobPosting.getId(),
                jobPosting.getStatus(),
                ManualEvaluationResult.Outcome.EVALUATED,
                null,
                highMatchPublished,
                savedEvaluation
        );
    }

    private CandidateProfile loadOwnedProfile(String keycloakSub) {
        CandidateProfile profile = candidateProfileRepository.findByKeycloakSub(keycloakSub)
                .orElseThrow(() -> new EntityNotFoundException("CandidateProfile", keycloakSub));
        profile.assertOwnedBy(keycloakSub);
        return profile;
    }

    private static String requireKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new InvalidDomainValueException("Authenticated Keycloak subject (sub) must not be blank");
        }
        return keycloakSub.trim();
    }

    private static String resolveCorrelationId() {
        String existing = MDC.get(MDC_CORRELATION_ID_KEY);
        return (existing != null && !existing.isBlank()) ? existing : UUID.randomUUID().toString();
    }

    private AiJobAnalysisResult analyzeWithMetrics(
            JobPosting jobPosting,
            CandidateProfile profile,
            JobMarket market
    ) {
        long startNanos = System.nanoTime();
        String outcome = "success";
        try {
            return aiJobAnalyzerPort.analyze(jobPosting, profile);
        } catch (RuntimeException ex) {
            outcome = "error";
            throw ex;
        } finally {
            Duration elapsed = Duration.ofNanos(Math.max(0L, System.nanoTime() - startNanos));
            jobMetricsPort.recordAiEvaluationDuration(elapsed, market, outcome);
        }
    }

    private MatchScore resolveEnglishViabilityScore(
            JobMarket market,
            JobPosting jobPosting,
            CandidateProfile profile,
            AiJobAnalysisResult aiResult
    ) {
        if (market == JobMarket.INTERNATIONAL) {
            if (aiResult.englishViabilityScore() != null) {
                return aiResult.englishViabilityScore();
            }
            EnglishRequirement effectiveRequirement = aiResult.requiredEnglishLevel() != null
                    ? aiResult.requiredEnglishLevel()
                    : jobPosting.getEnglishRequirement();
            return matchScoringPolicy.calculateEnglishViabilityScore(
                    effectiveRequirement,
                    profile.getCurrentEnglishLevel()
            );
        }
        return aiResult.englishViabilityScore();
    }
}
