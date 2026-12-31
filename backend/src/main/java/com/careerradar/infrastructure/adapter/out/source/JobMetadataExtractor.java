package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared pure-Java parsing helpers for external job board adapters.
 */
final class JobMetadataExtractor {

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern MULTI_SPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern SALARY_RANGE_PATTERN = Pattern.compile(
            "(R\\$|USD|US\\$|\\$|EUR|€)\\s*([0-9](?:[0-9.,]*[0-9])?)\\s*([kK])?\\s*(?:[-–—]|to|a|até)\\s*(?:R\\$|USD|US\\$|\\$|EUR|€)?\\s*([0-9](?:[0-9.,]*[0-9])?)\\s*([kK])?",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> KNOWN_TECH_KEYWORDS = Set.of(
            "java", "spring", "spring boot", "kotlin", "python", "node", "nodejs", "typescript",
            "javascript", "react", "angular", "vue", "nestjs", "go", "golang", "rust", "c#", ".net",
            "postgresql", "postgres", "mysql", "oracle", "mongodb", "redis", "rabbitmq", "kafka",
            "docker", "kubernetes", "aws", "gcp", "azure", "keycloak", "graphql"
    );

    private JobMetadataExtractor() {
    }

    static String normalizeForMatching(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    static WorkModel detectWorkModel(Collection<String> labels, String title, String location, WorkModel fallback) {
        String combinedLabels = joinNormalized(labels);
        WorkModel fromLabels = matchWorkModel(combinedLabels);
        if (fromLabels != null) {
            return fromLabels;
        }
        WorkModel fromHeader = matchWorkModel(normalizeForMatching(title) + " " + normalizeForMatching(location));
        return fromHeader != null ? fromHeader : fallback;
    }

    private static WorkModel matchWorkModel(String normalized) {
        if (normalized.isBlank()) {
            return null;
        }
        if (containsAny(normalized, "remoto", "remote", "home office", "home-office", "anywhere", "work from home")) {
            return WorkModel.REMOTE;
        }
        if (containsAny(normalized, "hibrido", "hybrid")) {
            return WorkModel.HYBRID;
        }
        if (containsAny(normalized, "presencial", "onsite", "on-site", "alocado")) {
            return WorkModel.ONSITE;
        }
        return null;
    }

    static ContractType detectContractType(Collection<String> labels, String title, String description, ContractType fallback) {
        ContractType fromLabels = matchContractType(joinNormalized(labels));
        if (fromLabels != null) {
            return fromLabels;
        }
        ContractType fromTitle = matchContractType(normalizeForMatching(title));
        if (fromTitle != null) {
            return fromTitle;
        }
        ContractType fromBody = matchContractType(normalizeForMatching(description));
        return fromBody != null ? fromBody : fallback;
    }

    private static ContractType matchContractType(String normalized) {
        if (normalized.isBlank()) {
            return null;
        }
        if (containsWord(normalized, "clt")) {
            return ContractType.CLT;
        }
        if (containsWord(normalized, "pj")) {
            return ContractType.PJ;
        }
        if (containsAny(normalized, "visa sponsorship", "relocation sponsorship", "h1b sponsorship")) {
            return ContractType.VISA_SPONSORSHIP;
        }
        if (containsAny(normalized, "employer of record", "deel eor", "remote.com eor") || containsWord(normalized, "eor")) {
            return ContractType.EOR;
        }
        if (containsAny(normalized, "contractor", "b2b", "freelance", "independent contract")) {
            return ContractType.CONTRACTOR_B2B;
        }
        return null;
    }

    static SeniorityLevel detectSeniority(Collection<String> labels, String title) {
        SeniorityLevel fromLabels = matchSeniority(joinNormalized(labels));
        if (fromLabels != null) {
            return fromLabels;
        }
        SeniorityLevel fromTitle = matchSeniority(normalizeForMatching(title));
        return fromTitle != null ? fromTitle : SeniorityLevel.UNSPECIFIED;
    }

    private static SeniorityLevel matchSeniority(String normalized) {
        if (normalized.isBlank()) {
            return null;
        }
        if (containsAny(normalized, "principal", "especialista", "specialist")) {
            return SeniorityLevel.PRINCIPAL;
        }
        if (containsAny(normalized, "staff")) {
            return SeniorityLevel.STAFF;
        }
        if (containsAny(normalized, "tech lead", "team lead", "engineering lead", "lider tecnico") || containsWord(normalized, "lead")) {
            return SeniorityLevel.LEAD;
        }
        if (containsAny(normalized, "senior") || containsWord(normalized, "sr")) {
            return SeniorityLevel.SENIOR;
        }
        if (containsAny(normalized, "pleno", "mid-level", "mid level") || containsWord(normalized, "mid")) {
            return SeniorityLevel.MID;
        }
        if (containsAny(normalized, "junior", "estagio", "estagiario", "trainee", "entry-level", "entry level") || containsWord(normalized, "jr")) {
            return SeniorityLevel.JUNIOR;
        }
        return null;
    }

    static EnglishRequirement detectEnglishRequirement(Collection<String> labels, String text, EnglishRequirement fallback) {
        String normalized = joinNormalized(labels) + " " + normalizeForMatching(text);
        if (containsAny(normalized, "ingles fluente", "fluent english", "native english", "c1", "c2")) {
            return EnglishRequirement.C1_FLUENT;
        }
        if (containsAny(normalized, "ingles avancado", "advanced english", "upper-intermediate", "b2")) {
            return EnglishRequirement.B2;
        }
        if (containsAny(normalized, "ingles intermediario", "intermediate english", "b1")) {
            return EnglishRequirement.B1;
        }
        if (containsAny(normalized, "ingles tecnico", "technical english", "leitura tecnica")) {
            return EnglishRequirement.TECHNICAL_READING;
        }
        return fallback;
    }

    static Set<String> extractTags(Collection<String> explicitTags, String title) {
        Set<String> tags = new LinkedHashSet<>();
        if (explicitTags != null) {
            for (String tag : explicitTags) {
                if (tag != null && !tag.isBlank()) {
                    tags.add(tag.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        String normalizedTitle = normalizeForMatching(title);
        for (String keyword : KNOWN_TECH_KEYWORDS) {
            if (containsWord(normalizedTitle, keyword)) {
                tags.add(keyword);
            }
        }
        return tags;
    }

    static SalaryRange parseSalaryRange(String salaryText) {
        if (salaryText == null || salaryText.isBlank()) {
            return null;
        }
        Matcher matcher = SALARY_RANGE_PATTERN.matcher(salaryText);
        if (!matcher.find()) {
            return null;
        }
        Currency currency = resolveCurrencySymbol(matcher.group(1));
        BigDecimal min = parseAmount(matcher.group(2), matcher.group(3) != null);
        BigDecimal max = parseAmount(matcher.group(4), matcher.group(5) != null);
        return safeSalaryRange(min, max, currency);
    }

    static SalaryRange safeSalaryRange(BigDecimal min, BigDecimal max, Currency currency) {
        if (currency == null || (min == null && max == null)) {
            return null;
        }
        BigDecimal validMin = (min != null && min.compareTo(BigDecimal.ZERO) >= 0) ? min : null;
        BigDecimal validMax = (max != null && max.compareTo(BigDecimal.ZERO) >= 0) ? max : null;
        if (validMin == null && validMax == null) {
            return null;
        }
        if (validMin != null && validMax != null && validMin.compareTo(validMax) > 0) {
            return SalaryRange.of(validMax, validMin, currency);
        }
        return SalaryRange.of(validMin, validMax, currency);
    }

    static String stripHtml(String rawHtml) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return "";
        }
        String unescaped = rawHtml
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ");
        String stripped = HTML_TAG_PATTERN.matcher(unescaped).replaceAll(" ");
        return MULTI_SPACE_PATTERN.matcher(stripped).replaceAll(" ").trim();
    }

    static Instant parseInstant(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        String trimmed = rawDate.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            // Try OffsetDateTime
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try LocalDateTime assuming UTC
        }
        try {
            return LocalDateTime.parse(trimmed).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    static String toJsonSafe(ObjectMapper objectMapper, Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private static Currency resolveCurrencySymbol(String symbol) {
        String upper = symbol.toUpperCase(Locale.ROOT);
        if (upper.startsWith("R$")) {
            return Currency.BRL;
        }
        if (upper.contains("EUR") || upper.contains("€")) {
            return Currency.EUR;
        }
        return Currency.USD;
    }

    private static BigDecimal parseAmount(String rawNumber, boolean isThousands) {
        if (rawNumber == null || rawNumber.isBlank()) {
            return null;
        }
        String cleaned = rawNumber.trim();
        // Handle formats like 120,000 or 12.000
        if (cleaned.matches("^\\d{1,3}(,\\d{3})+$")) {
            cleaned = cleaned.replace(",", "");
        } else if (cleaned.matches("^\\d{1,3}(\\.\\d{3})+$")) {
            cleaned = cleaned.replace(".", "");
        } else {
            cleaned = cleaned.replace(",", ".");
        }
        try {
            BigDecimal value = new BigDecimal(cleaned);
            return isThousands ? value.multiply(BigDecimal.valueOf(1_000)) : value;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String joinNormalized(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                sb.append(' ').append(normalizeForMatching(value));
            }
        }
        return sb.toString();
    }

    private static boolean containsAny(String text, String... candidates) {
        for (String candidate : candidates) {
            if (text.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWord(String text, String word) {
        if (text.isBlank()) {
            return false;
        }
        Pattern pattern = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(word) + "(?![a-z0-9])");
        return pattern.matcher(text).find();
    }
}
