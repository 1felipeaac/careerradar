package com.careerradar.domain.service;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.port.out.RawJobListing;

import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure domain policy that detects closed, filled, paused, or stale job listings
 * before ingestion and during periodic reconciliation of already-persisted postings.
 */
public class JobListingValidityPolicy {

    public static final Duration DEFAULT_MAX_JOB_AGE = Duration.ofDays(30);

    private static final Set<String> CLOSED_TAG_EXACT_MATCHES = Set.of(
            "encerrada", "encerrado", "vaga encerrada", "vaga-encerrada",
            "fechada", "fechado", "vaga fechada", "vaga-fechada",
            "preenchida", "preenchido", "vaga preenchida", "vaga-preenchida",
            "finalizada", "finalizado", "vaga finalizada",
            "cancelada", "cancelado", "vaga cancelada",
            "pausada", "pausado", "vaga pausada",
            "congelada", "congelado", "vaga congelada",
            "expirada", "expirado", "vaga expirada",
            "inativa", "inativo", "arquivada", "arquivado",
            "closed", "filled", "expired", "paused", "cancelled", "canceled",
            "on hold", "on-hold", "archived", "inactive", "stale", "outdated",
            "position filled", "job closed", "no longer available"
    );

    private static final List<String> CLOSED_TAG_SUBSTRINGS = List.of(
            "encerrad", "fechad", "preenchid", "congelad", "pausad",
            "cancelad", "expirad", "arquivad", "vaga finalizada",
            "position filled", "job closed", "on hold", "on-hold"
    );

    private static final Pattern CLOSED_TITLE_PATTERN = Pattern.compile(
            "(?<![a-z0-9])(" +
                    "(?:vaga\\s+)?(?:encerrad[ao]|fechad[ao]|preenchid[ao]|cancelad[ao]|pausad[ao]|congelad[ao]|expirad[ao]|finalizad[ao])" +
                    "|position\\s+filled" +
                    "|job\\s+(?:closed|expired)" +
                    "|role\\s+(?:closed|filled)" +
                    "|applications?\\s+closed" +
                    "|no\\s+longer\\s+(?:accepting|open|available)" +
                    "|on\\s+hold" +
                    "|expired" +
                    ")(?![a-z0-9])" +
                    "|[\\[\\(\\{]\\s*(?:closed|filled|expired|paused|archived|cancelled|canceled|inactive)\\s*[\\]\\)\\}]" +
                    "|^(?:closed|filled|expired|paused|archived)\\s*[:\\-–—]"
    );

    private static final List<Pattern> CLOSED_DESCRIPTION_PATTERNS = List.of(
            // PT-BR explicit closed-vacancy phrases
            Pattern.compile(
                    "(?<![a-z0-9])vaga\\s+(?:ja\\s+)?(?:foi\\s+|esta\\s+)?(?:encerrada|fechada|preenchida|finalizada|cancelada|pausada|congelada|expirada)(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])(?:processo\\s+seletivo|selecao|recrutamento)\\s+(?:ja\\s+)?(?:foi\\s+|esta\\s+)?(?:encerrad[ao]|finalizad[ao]|fechad[ao]|cancelad[ao]|pausad[ao])(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])(?:inscricoes|inscricao|candidaturas?)\\s+(?:ja\\s+)?(?:estao\\s+|foram\\s+)?(?:encerradas?|fechadas?|finalizadas?)(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])nao\\s+estamos\\s+mais\\s+(?:recebendo|aceitando)\\s+(?:curriculos|candidaturas|inscricoes)(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])esta\\s+(?:vaga|oportunidade|posicao)\\s+nao\\s+esta\\s+mais\\s+(?:disponivel|aberta)(?![a-z0-9])"
            ),
            // English explicit closed-vacancy phrases
            Pattern.compile(
                    "(?<![a-z0-9])no\\s+longer\\s+accepting\\s+(?:applications|candidates|resumes|submissions)(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])this\\s+(?:job|position|role|posting|opening|vacancy)\\s+(?:has\\s+been\\s+|is\\s+)?(?:now\\s+)?(?:closed|filled|expired|paused|cancelled|canceled|archived|no\\s+longer\\s+(?:available|open))(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])(?:the\\s+)?(?:position|role|job|vacancy)\\s+(?:has\\s+been\\s+|is\\s+now\\s+)(?:filled|closed|expired)(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])applications?\\s+(?:are|is)\\s+(?:now\\s+)?closed(?![a-z0-9])"
            ),
            Pattern.compile(
                    "(?<![a-z0-9])(?:job|posting|listing)\\s+(?:has\\s+)?expired(?![a-z0-9])"
            )
    );

    private final Duration maxJobAge;

    public JobListingValidityPolicy() {
        this(DEFAULT_MAX_JOB_AGE);
    }

    public JobListingValidityPolicy(Duration maxJobAge) {
        if (maxJobAge != null && maxJobAge.isNegative()) {
            throw new InvalidDomainValueException("maxJobAge must not be negative, got: " + maxJobAge);
        }
        this.maxJobAge = maxJobAge;
    }

    public Duration maxJobAge() {
        return maxJobAge;
    }

    public JobValidityResult evaluate(RawJobListing listing, Instant now) {
        if (listing == null) {
            throw new InvalidDomainValueException("RawJobListing must not be null");
        }
        return evaluateFields(
                listing.tags(),
                listing.title(),
                listing.description(),
                listing.publishedAt(),
                now
        );
    }

    public JobValidityResult evaluate(JobPosting posting, Instant now) {
        if (posting == null) {
            throw new InvalidDomainValueException("JobPosting must not be null");
        }
        Instant referenceTime = posting.getPublishedAt() != null
                ? posting.getPublishedAt()
                : posting.getIngestedAt();
        return evaluateFields(
                posting.getTags(),
                posting.getTitle(),
                posting.getDescription(),
                referenceTime,
                now
        );
    }

    public boolean hasClosedTagOrTitle(Collection<String> tags, String title) {
        return findClosedTag(tags) != null || hasClosedTitleSignal(title);
    }

    private JobValidityResult evaluateFields(
            Collection<String> tags,
            String title,
            String description,
            Instant referenceTimestamp,
            Instant now
    ) {
        Instant effectiveNow = now != null ? now : Instant.now();

        String closedTag = findClosedTag(tags);
        if (closedTag != null) {
            return JobValidityResult.invalid(
                    JobValidityResult.Category.CLOSED_LABEL,
                    "Job has closed/inactive label or tag: '%s'".formatted(closedTag)
            );
        }

        if (hasClosedTitleSignal(title)) {
            return JobValidityResult.invalid(
                    JobValidityResult.Category.CLOSED_TEXT,
                    "Job title indicates posting is closed or filled"
            );
        }

        if (hasClosedDescriptionSignal(description)) {
            return JobValidityResult.invalid(
                    JobValidityResult.Category.CLOSED_TEXT,
                    "Job description explicitly states posting is closed or no longer accepting applications"
            );
        }

        if (maxJobAge != null && !maxJobAge.isZero() && referenceTimestamp != null) {
            Duration age = Duration.between(referenceTimestamp, effectiveNow);
            if (age.compareTo(maxJobAge) > 0) {
                return JobValidityResult.invalid(
                        JobValidityResult.Category.EXPIRED_AGE,
                        "Job age (%d days) exceeds maximum allowed age (%d days)"
                                .formatted(age.toDays(), maxJobAge.toDays())
                );
            }
        }

        return JobValidityResult.accepted();
    }

    private static String findClosedTag(Collection<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        for (String tag : tags) {
            String normalized = normalizeText(tag);
            if (normalized.isBlank()) {
                continue;
            }
            if (CLOSED_TAG_EXACT_MATCHES.contains(normalized)) {
                return tag.trim();
            }
            for (String token : CLOSED_TAG_SUBSTRINGS) {
                if (normalized.contains(token)) {
                    return tag.trim();
                }
            }
        }
        return null;
    }

    private static boolean hasClosedTitleSignal(String title) {
        String normalized = normalizeText(title);
        if (normalized.isBlank()) {
            return false;
        }
        return CLOSED_TITLE_PATTERN.matcher(normalized).find();
    }

    private static boolean hasClosedDescriptionSignal(String description) {
        String normalized = normalizeText(description);
        if (normalized.isBlank()) {
            return false;
        }
        for (Pattern pattern : CLOSED_DESCRIPTION_PATTERNS) {
            if (pattern.matcher(normalized).find()) {
                return true;
            }
        }
        return false;
    }

    public static String normalizeText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
