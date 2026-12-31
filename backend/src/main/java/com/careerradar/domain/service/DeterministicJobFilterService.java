package com.careerradar.domain.service;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.WorkModel;

import java.text.Normalizer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stage 1 deterministic prefilter implemented purely in the domain layer.
 * Filters out ineligible jobs by market rules (NATIONAL_BR vs INTERNATIONAL) and preliminary
 * normalized skill overlap before incurring any AI API cost.
 */
public class DeterministicJobFilterService {

    public static final double DEFAULT_MIN_SKILL_OVERLAP_RATIO = 0.25;
    public static final int DEFAULT_MIN_MATCHED_SKILLS = 1;

    private static final List<RestrictionRule> INTERNATIONAL_RESTRICTIONS = List.of(
            new RestrictionRule(
                    "US-only geographic or work authorization restriction",
                    Pattern.compile(
                            "(?<![a-z0-9])(" +
                                    "u\\.?s\\.?a?\\s*-?\\s*only" +
                                    "|united\\s+states\\s+only" +
                                    "|remote\\s*[-–—:(]\\s*u\\.?s\\.?a?(?:\\s+only)?\\b" +
                                    "|only\\s+in\\s+the\\s+u\\.?s\\.?a?\\b" +
                                    "|must\\s+(?:be\\s+located|reside|live)\\s+in\\s+(?:the\\s+)?(?:u\\.?s\\.?a?|united\\s+states)" +
                                    "|based\\s+in\\s+(?:the\\s+)?(?:u\\.?s\\.?a?|united\\s+states)\\s+only" +
                                    "|authorized\\s+to\\s+work\\s+in\\s+the\\s+(?:u\\.?s\\.?a?|united\\s+states)" +
                                    "|u\\.?s\\.?\\s+work\\s+authorization\\s+required" +
                                    "|u\\.?s\\.?\\s+citizen(?:ship)?(?:\\s+required)?" +
                                    "|green\\s+card\\s+(?:holder|required)" +
                                    "|w-?2\\s+only" +
                                    "|continental\\s+u\\.?s\\.?" +
                                    ")(?![a-z0-9])"
                    )
            ),
            new RestrictionRule(
                    "EU/UK-only geographic or work authorization restriction",
                    Pattern.compile(
                            "(?<![a-z0-9])(" +
                                    "eu\\s*-?\\s*only" +
                                    "|europe\\s*-?\\s*only" +
                                    "|european\\s+union\\s+only" +
                                    "|eea\\s+only" +
                                    "|emea\\s+only" +
                                    "|u\\.?k\\.?\\s*-?\\s*only" +
                                    "|united\\s+kingdom\\s+only" +
                                    "|remote\\s*[-–—:(]\\s*(?:eu|europe|uk)(?:\\s+only)?\\b" +
                                    "|must\\s+(?:be\\s+located|reside|live)\\s+in\\s+(?:the\\s+)?(?:eu|europe|european\\s+union|uk)" +
                                    "|right\\s+to\\s+work\\s+in\\s+the\\s+(?:eu|uk|european\\s+union)" +
                                    "|eu\\s+work\\s+authorization" +
                                    ")(?![a-z0-9])"
                    )
            ),
            new RestrictionRule(
                    "Security clearance requirement",
                    Pattern.compile(
                            "(?<![a-z0-9])(" +
                                    "security\\s+clearance" +
                                    "|active\\s+clearance" +
                                    "|top\\s+secret(?:\\s+clearance)?" +
                                    "|ts/sci" +
                                    "|secret\\s+clearance" +
                                    "|dod\\s+clearance" +
                                    "|public\\s+trust\\s+clearance" +
                                    "|itar\\s+(?:compliance|restricted|clearance)" +
                                    ")(?![a-z0-9])"
                    )
            ),
            new RestrictionRule(
                    "No sponsorship or no LATAM/Brazil eligibility restriction",
                    Pattern.compile(
                            "(?<![a-z0-9])(" +
                                    "no\\s+(?:visa\\s+)?sponsorship" +
                                    "|without\\s+(?:visa\\s+)?sponsorship" +
                                    "|cannot\\s+sponsor" +
                                    "|unable\\s+to\\s+sponsor" +
                                    "|will\\s+not\\s+sponsor" +
                                    "|not\\s+able\\s+to\\s+sponsor" +
                                    "|no\\s+latam" +
                                    "|excluding\\s+latam" +
                                    "|not\\s+(?:available|hiring)\\s+in\\s+(?:latam|latin\\s+america|brazil)" +
                                    "|excluding\\s+brazil" +
                                    "|canada\\s+only" +
                                    "|u\\.?s\\.?/canada\\s+only" +
                                    "|north\\s+america\\s+only" +
                                    ")(?![a-z0-9])"
                    )
            )
    );

    private static final Map<String, List<String>> CANONICAL_SKILLS = buildCanonicalSkills();
    private static final Map<String, Pattern> SKILL_ALIAS_PATTERNS = buildAliasPatterns(CANONICAL_SKILLS);
    private static final Map<String, String> ALIAS_TO_CANONICAL = buildAliasLookup(CANONICAL_SKILLS);

    private static final Set<String> BRAZIL_STATE_CODES = Set.of(
            "ac", "al", "ap", "am", "ba", "ce", "df", "es", "go", "ma", "mt", "ms",
            "mg", "pa", "pb", "pr", "pe", "pi", "rj", "rn", "rs", "ro", "rr", "sc",
            "sp", "se", "to"
    );

    private static final Set<String> GENERIC_BR_LOCATIONS = Set.of(
            "brasil", "brazil", "br", "remoto", "remote", "anywhere", "nacional", "todo o brasil", "todo brasil"
    );

    private static final Pattern STATE_CODE_PATTERN = Pattern.compile("(?<![a-z0-9])([a-z]{2})(?![a-z0-9])");

    private final double minSkillOverlapRatio;
    private final int minMatchedSkills;

    public DeterministicJobFilterService() {
        this(DEFAULT_MIN_SKILL_OVERLAP_RATIO, DEFAULT_MIN_MATCHED_SKILLS);
    }

    public DeterministicJobFilterService(double minSkillOverlapRatio, int minMatchedSkills) {
        if (minSkillOverlapRatio < 0.0 || minSkillOverlapRatio > 1.0) {
            throw new InvalidDomainValueException(
                    "minSkillOverlapRatio must be between 0.0 and 1.0, got: " + minSkillOverlapRatio
            );
        }
        if (minMatchedSkills < 0) {
            throw new InvalidDomainValueException(
                    "minMatchedSkills must not be negative, got: " + minMatchedSkills
            );
        }
        this.minSkillOverlapRatio = minSkillOverlapRatio;
        this.minMatchedSkills = minMatchedSkills;
    }

    public PrefilterResult evaluate(JobPosting jobPosting, CandidateProfile candidateProfile) {
        if (jobPosting == null) {
            throw new InvalidDomainValueException("JobPosting must not be null");
        }
        if (candidateProfile == null) {
            throw new InvalidDomainValueException("CandidateProfile must not be null");
        }

        // 1. Target market check
        if (!candidateProfile.getTargetMarkets().contains(jobPosting.getMarket())) {
            return PrefilterResult.rejected(
                    0.0,
                    Set.of(),
                    Set.of(),
                    "Job market %s is not in candidate target markets".formatted(jobPosting.getMarket())
            );
        }

        // 2. Market-specific deterministic eligibility rules
        String marketRejection = jobPosting.getMarket() == JobMarket.INTERNATIONAL
                ? checkInternationalRestrictions(jobPosting, candidateProfile)
                : checkNationalBrRules(jobPosting, candidateProfile);
        if (marketRejection != null) {
            return PrefilterResult.rejected(0.0, Set.of(), Set.of(), marketRejection);
        }

        // 3. Preliminary normalized skill overlap
        Set<String> candidateSkills = normalizeCandidateSkills(candidateProfile.getSkills());
        Set<String> jobDetectedSkills = extractNormalizedJobSkills(jobPosting, candidateSkills);

        Set<String> matchedSkills = new LinkedHashSet<>();
        for (String jobSkill : jobDetectedSkills) {
            if (candidateSkills.contains(jobSkill)) {
                matchedSkills.add(jobSkill);
            }
        }

        double overlapRatio = jobDetectedSkills.isEmpty()
                ? 0.0
                : (double) matchedSkills.size() / (double) jobDetectedSkills.size();

        if (matchedSkills.size() < minMatchedSkills || overlapRatio < minSkillOverlapRatio) {
            String reason = "Preliminary skill overlap below cutoff: matched=%d/%d (%.0f%% < %.0f%%)"
                    .formatted(
                            matchedSkills.size(),
                            jobDetectedSkills.size(),
                            overlapRatio * 100.0,
                            minSkillOverlapRatio * 100.0
                    );
            return PrefilterResult.rejected(overlapRatio, matchedSkills, jobDetectedSkills, reason);
        }

        return PrefilterResult.accepted(overlapRatio, matchedSkills, jobDetectedSkills);
    }

    public Set<String> extractNormalizedJobSkills(JobPosting jobPosting) {
        return extractNormalizedJobSkills(jobPosting, Set.of());
    }

    private Set<String> extractNormalizedJobSkills(JobPosting jobPosting, Set<String> candidateSkills) {
        Set<String> detected = new LinkedHashSet<>();
        if (jobPosting == null) {
            return detected;
        }

        for (String tag : jobPosting.getTags()) {
            String normalizedTag = normalizeText(tag);
            if (normalizedTag.isBlank()) {
                continue;
            }
            String canonical = ALIAS_TO_CANONICAL.get(normalizedTag);
            if (canonical != null) {
                detected.add(canonical);
            } else if (candidateSkills.contains(normalizedTag)) {
                detected.add(normalizedTag);
            }
        }

        String searchableText = normalizeText(jobPosting.getTitle()) + " " + normalizeText(jobPosting.getDescription());
        for (Map.Entry<String, Pattern> entry : SKILL_ALIAS_PATTERNS.entrySet()) {
            if (entry.getValue().matcher(searchableText).find()) {
                String canonical = ALIAS_TO_CANONICAL.get(entry.getKey());
                if (canonical != null) {
                    detected.add(canonical);
                }
            }
        }

        // Also match any custom candidate skills not listed in the canonical dictionary
        for (String candidateSkill : candidateSkills) {
            if (!CANONICAL_SKILLS.containsKey(candidateSkill) && !candidateSkill.isBlank()) {
                Pattern customPattern = buildSkillPattern(candidateSkill);
                if (customPattern.matcher(searchableText).find()) {
                    detected.add(candidateSkill);
                }
            }
        }

        // Avoid double-counting generic "spring" when "spring boot" is already detected
        if (detected.contains("spring boot") && !candidateSkills.contains("spring")) {
            detected.remove("spring");
        }

        return detected;
    }

    public Set<String> normalizeCandidateSkills(Collection<String> rawSkills) {
        Set<String> normalized = new LinkedHashSet<>();
        if (rawSkills == null) {
            return normalized;
        }
        for (String rawSkill : rawSkills) {
            String canonical = canonicalizeSkill(rawSkill);
            if (canonical != null) {
                normalized.add(canonical);
            }
        }
        return normalized;
    }

    public static String canonicalizeSkill(String rawSkill) {
        if (rawSkill == null || rawSkill.isBlank()) {
            return null;
        }
        String normalized = normalizeText(rawSkill);
        if (normalized.isBlank()) {
            return null;
        }
        String mapped = ALIAS_TO_CANONICAL.get(normalized);
        return mapped != null ? mapped : normalized;
    }

    private String checkInternationalRestrictions(JobPosting jobPosting, CandidateProfile candidateProfile) {
        String combinedText = normalizeText(jobPosting.getTitle())
                + " " + normalizeText(jobPosting.getLocation())
                + " " + normalizeText(jobPosting.getDescription())
                + " " + normalizeCollection(jobPosting.getTags());

        for (RestrictionRule rule : INTERNATIONAL_RESTRICTIONS) {
            if (rule.pattern().matcher(combinedText).find()) {
                return "International job rejected: " + rule.reason();
            }
        }

        if (!candidateProfile.getAcceptedWorkModels().contains(jobPosting.getWorkModel())) {
            return "International job work model %s is not accepted by candidate"
                    .formatted(jobPosting.getWorkModel());
        }

        return null;
    }

    private String checkNationalBrRules(JobPosting jobPosting, CandidateProfile candidateProfile) {
        WorkModel jobWorkModel = jobPosting.getWorkModel();
        if (!candidateProfile.getAcceptedWorkModels().contains(jobWorkModel)) {
            return "National BR job work model %s is not in candidate acceptedWorkModels"
                    .formatted(jobWorkModel);
        }

        if (jobWorkModel == WorkModel.ONSITE || jobWorkModel == WorkModel.HYBRID) {
            String candidateLocation = candidateProfile.getLocation();
            String jobLocation = jobPosting.getLocation();
            if (candidateLocation != null && !candidateLocation.isBlank()
                    && jobLocation != null && !jobLocation.isBlank()
                    && !isGenericBrazilLocation(jobLocation)
                    && !isLocationCompatible(jobLocation, candidateLocation)) {
                return "National BR %s job location '%s' is outside candidate configured region '%s'"
                        .formatted(jobWorkModel, jobLocation, candidateLocation);
            }
        }

        return null;
    }

    private boolean isGenericBrazilLocation(String location) {
        String normalized = normalizeText(location);
        return GENERIC_BR_LOCATIONS.contains(normalized);
    }

    private boolean isLocationCompatible(String jobLocation, String candidateLocation) {
        String normalizedJob = normalizeText(jobLocation);
        String normalizedCandidate = normalizeText(candidateLocation);

        if (normalizedJob.equals(normalizedCandidate)
                || normalizedJob.contains(normalizedCandidate)
                || normalizedCandidate.contains(normalizedJob)) {
            return true;
        }

        String candidateCity = extractPrimaryCity(normalizedCandidate);
        String jobCity = extractPrimaryCity(normalizedJob);
        if (!candidateCity.isBlank() && !jobCity.isBlank()
                && (jobCity.equals(candidateCity) || normalizedJob.contains(candidateCity) || normalizedCandidate.contains(jobCity))) {
            return true;
        }

        String candidateState = extractBrazilStateCode(normalizedCandidate);
        String jobState = extractBrazilStateCode(normalizedJob);
        if (candidateState != null && jobState != null) {
            if (!candidateState.equals(jobState)) {
                return false;
            }
            // Same state: if both specify different cities, treat different city as incompatible for ONSITE
            return candidateCity.isBlank() || jobCity.isBlank() || candidateCity.equals(jobCity);
        }

        return false;
    }

    private static String extractPrimaryCity(String normalizedLocation) {
        String[] parts = normalizedLocation.split("[,\\-/|]");
        for (String part : parts) {
            String cleaned = part.trim();
            if (cleaned.length() > 2 && !BRAZIL_STATE_CODES.contains(cleaned)
                    && !cleaned.equals("brasil") && !cleaned.equals("brazil")) {
                return cleaned;
            }
        }
        return "";
    }

    private static String extractBrazilStateCode(String normalizedLocation) {
        Matcher matcher = STATE_CODE_PATTERN.matcher(normalizedLocation);
        String lastMatch = null;
        while (matcher.find()) {
            String code = matcher.group(1);
            if (BRAZIL_STATE_CODES.contains(code)) {
                lastMatch = code;
            }
        }
        return lastMatch;
    }

    private static String normalizeCollection(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                sb.append(' ').append(normalizeText(value));
            }
        }
        return sb.toString();
    }

    private static String normalizeText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static Map<String, List<String>> buildCanonicalSkills() {
        Map<String, List<String>> skills = new LinkedHashMap<>();
        skills.put("spring boot", List.of("spring boot", "springboot", "spring-boot"));
        skills.put("spring", List.of("spring", "spring framework", "spring cloud", "spring security", "spring data"));
        skills.put("java", List.of("java", "java 21", "java 17", "java 11", "java 8", "jdk"));
        skills.put("kotlin", List.of("kotlin"));
        skills.put("typescript", List.of("typescript", "ts"));
        skills.put("javascript", List.of("javascript", "js", "ecmascript"));
        skills.put("react", List.of("react", "reactjs", "react.js"));
        skills.put("next.js", List.of("next.js", "nextjs"));
        skills.put("angular", List.of("angular", "angularjs"));
        skills.put("vue", List.of("vue", "vuejs", "vue.js"));
        skills.put("node", List.of("node", "nodejs", "node.js"));
        skills.put("nestjs", List.of("nestjs", "nest.js"));
        skills.put("rabbitmq", List.of("rabbitmq", "rabbit mq", "amqp"));
        skills.put("kafka", List.of("kafka", "apache kafka"));
        skills.put("keycloak", List.of("keycloak"));
        skills.put("postgresql", List.of("postgresql", "postgres", "psql"));
        skills.put("oracle", List.of("oracle", "oracle db", "oracle database", "pl/sql", "plsql"));
        skills.put("mysql", List.of("mysql"));
        skills.put("mongodb", List.of("mongodb", "mongo"));
        skills.put("redis", List.of("redis"));
        skills.put("aws", List.of("aws", "amazon web services"));
        skills.put("gcp", List.of("gcp", "google cloud", "google cloud platform"));
        skills.put("azure", List.of("azure", "microsoft azure"));
        skills.put("docker", List.of("docker", "dockerfile"));
        skills.put("kubernetes", List.of("kubernetes", "k8s"));
        skills.put("terraform", List.of("terraform"));
        skills.put("python", List.of("python"));
        skills.put("django", List.of("django"));
        skills.put("fastapi", List.of("fastapi"));
        skills.put("go", List.of("golang", "go"));
        skills.put("rust", List.of("rust"));
        skills.put("c#", List.of("c#", "csharp"));
        skills.put(".net", List.of(".net", "dotnet", "asp.net"));
        skills.put("php", List.of("php"));
        skills.put("laravel", List.of("laravel"));
        skills.put("ruby", List.of("ruby", "ruby on rails", "rails"));
        skills.put("graphql", List.of("graphql"));
        skills.put("hibernate", List.of("hibernate", "jpa"));
        skills.put("tailwind", List.of("tailwind", "tailwindcss", "tailwind css"));
        return skills;
    }

    private static Map<String, Pattern> buildAliasPatterns(Map<String, List<String>> canonicalSkills) {
        Map<String, Pattern> patterns = new LinkedHashMap<>();
        for (List<String> aliases : canonicalSkills.values()) {
            for (String alias : aliases) {
                patterns.put(alias, buildSkillPattern(alias));
            }
        }
        return patterns;
    }

    private static Pattern buildSkillPattern(String alias) {
        String prefix = alias.startsWith(".")
                ? "(?<![a-z0-9+#])"
                : "(?<![a-z0-9+#])(?<![a-z0-9]\\.)";
        String suffix = "(?![a-z0-9+#])(?!\\.[a-z0-9])";
        return Pattern.compile(prefix + Pattern.quote(alias) + suffix);
    }

    private static Map<String, String> buildAliasLookup(Map<String, List<String>> canonicalSkills) {
        Map<String, String> lookup = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : canonicalSkills.entrySet()) {
            for (String alias : entry.getValue()) {
                lookup.put(alias, entry.getKey());
            }
        }
        return lookup;
    }

    private record RestrictionRule(String reason, Pattern pattern) {
    }
}
