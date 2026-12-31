package com.careerradar.infrastructure.adapter.out.ai;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.domain.port.out.AiJobAnalyzerPort;
import com.careerradar.infrastructure.config.GeminiProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stage 2 AI analyzer adapter consuming the Gemini Interactions API (POST /v1/interactions)
 * using the current 'gemini-helium' model with JSON Schema Structured Output and Resilience4j protection.
 */
@Component
public class GeminiJobAnalyzerAdapter implements AiJobAnalyzerPort {

    public static final String INTERACTIONS_PATH = "/v1/interactions";
    private static final int MAX_DESCRIPTION_CHARS = 12_000;
    private static final int MAX_RESUME_CHARS = 6_000;

    private static final Logger log = LoggerFactory.getLogger(GeminiJobAnalyzerAdapter.class);
    private static final Map<String, Object> RESPONSE_JSON_SCHEMA = buildResponseJsonSchema();

    private final RestClient geminiRestClient;
    private final GeminiProperties properties;
    private final ObjectMapper objectMapper;

    public GeminiJobAnalyzerAdapter(
            @Qualifier("geminiRestClient") RestClient geminiRestClient,
            GeminiProperties properties,
            ObjectMapper objectMapper
    ) {
        GeminiProperties.validateModel(properties.model());
        this.geminiRestClient = geminiRestClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    @Retry(name = "geminiJobAnalyzer")
    @CircuitBreaker(name = "geminiJobAnalyzer")
    @RateLimiter(name = "geminiJobAnalyzer")
    public AiJobAnalysisResult analyze(JobPosting jobPosting, CandidateProfile candidateProfile) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new AiNonRetryableException("Gemini API key is not configured (careerradar.ai.gemini.api-key)");
        }

        Map<String, Object> requestBody = buildInteractionRequest(jobPosting, candidateProfile);

        JsonNode responseBody;
        try {
            responseBody = geminiRestClient.post()
                    .uri(INTERACTIONS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", properties.apiKey())
                    .body(requestBody)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException ex) {
            HttpStatusCode status = ex.getStatusCode();
            if (status.value() == 429 || status.value() == 408) {
                throw new AiTransientException(
                        "Gemini Interactions API transient HTTP error %d: %s".formatted(status.value(), ex.getMessage()),
                        ex
                );
            }
            throw new AiNonRetryableException(
                    "Gemini Interactions API non-retryable HTTP client error %d: %s".formatted(status.value(), ex.getMessage()),
                    ex
            );
        } catch (HttpServerErrorException ex) {
            throw new AiTransientException(
                    "Gemini Interactions API server error %d: %s".formatted(ex.getStatusCode().value(), ex.getMessage()),
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new AiTransientException("Gemini Interactions API network/timeout error: " + ex.getMessage(), ex);
        }

        return parseInteractionResponse(responseBody, jobPosting);
    }

    private Map<String, Object> buildInteractionRequest(JobPosting jobPosting, CandidateProfile candidateProfile) {
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", properties.temperature());
        generationConfig.put("max_output_tokens", properties.maxOutputTokens());

        Map<String, Object> responseFormat = new LinkedHashMap<>();
        responseFormat.put("type", "text");
        responseFormat.put("mime_type", "application/json");
        responseFormat.put("schema", RESPONSE_JSON_SCHEMA);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", properties.model());
        payload.put("system_instruction", buildSystemInstruction(jobPosting.getMarket()));
        payload.put("input", buildUserPrompt(jobPosting, candidateProfile));
        payload.put("store", false);
        payload.put("generation_config", generationConfig);
        payload.put("response_format", responseFormat);
        return payload;
    }

    private String buildSystemInstruction(JobMarket market) {
        String outputLanguageInstruction = market == JobMarket.NATIONAL_BR
                ? "Write redFlags, tailoringSuggestions, and summary strictly in Brazilian Portuguese (PT-BR)."
                : "Write redFlags, tailoringSuggestions, and summary strictly in clear professional English (EN).";

        return """
                You are CareerRadar's multi-market career intelligence analyzer.
                Analyze a Job Posting against a Candidate Profile and return ONLY a JSON object strictly matching the schema.
                Rules:
                - %s
                - Extract market, workModel, contractType, requiredEnglishLevel, salaryMin, salaryMax, salaryCurrency faithfully from the job description.
                - Use null for salaryMin, salaryMax, salaryCurrency if no salary is mentioned.
                - Score each dimension independently from 0 to 100:
                  * stackScore: technical stack and architecture alignment.
                  * seniorityDomainScore: seniority level, years of experience, and problem domain fit.
                  * eligibilitySalaryScore: contract type, work model, geographic eligibility, and salary alignment.
                  * englishViabilityScore: English requirement viability vs candidate English level (required 0..100 for INTERNATIONAL; may be null for NATIONAL_BR).
                - matchedSkills and missingSkills must contain concise canonical skill names.
                - redFlags should list concrete risks (e.g., visa/region mismatch, unrealistic stack, low salary, missing language level).
                - tailoringSuggestions should list actionable resume/interview adjustments tailored to this specific job.
                """.formatted(outputLanguageInstruction);
    }

    private String buildUserPrompt(JobPosting job, CandidateProfile profile) {
        String description = truncate(job.getDescription(), MAX_DESCRIPTION_CHARS);
        String resumeText = truncate(profile.getResumeText(), MAX_RESUME_CHARS);

        return """
                === CANDIDATE PROFILE ===
                Seniority: %s
                Years of experience: %d
                Location: %s
                Headline: %s
                Skills: %s
                Target Markets: %s
                Accepted Contracts: %s
                Accepted Work Models: %s
                Current English Level: %s
                Min Salary BRL: %s
                Min Salary USD: %s
                Resume Excerpt: %s

                === JOB POSTING ===
                Market Hint: %s
                Source: %s
                Title: %s
                Company: %s
                Location: %s
                Work Model Hint: %s
                Contract Type Hint: %s
                English Requirement Hint: %s
                Seniority Hint: %s
                Tags: %s
                Description:
                %s
                """.formatted(
                profile.getSeniorityLevel(),
                profile.getYearsOfExperience(),
                nullSafe(profile.getLocation()),
                nullSafe(profile.getHeadline()),
                String.join(", ", profile.getSkills()),
                profile.getTargetMarkets(),
                profile.getAcceptedContracts(),
                profile.getAcceptedWorkModels(),
                profile.getCurrentEnglishLevel(),
                profile.getMinSalaryBrl() != null ? profile.getMinSalaryBrl().toPlainString() : "N/A",
                profile.getMinSalaryUsd() != null ? profile.getMinSalaryUsd().toPlainString() : "N/A",
                resumeText != null ? resumeText : "N/A",
                job.getMarket(),
                job.getSource(),
                job.getTitle(),
                job.getCompany(),
                nullSafe(job.getLocation()),
                job.getWorkModel(),
                job.getContractType(),
                job.getEnglishRequirement(),
                job.getSeniorityLevel(),
                String.join(", ", job.getTags()),
                description
        );
    }

    private AiJobAnalysisResult parseInteractionResponse(JsonNode responseBody, JobPosting jobPosting) {
        if (responseBody == null || responseBody.isNull()) {
            throw new AiTransientException("Gemini Interactions API returned an empty response body");
        }

        String status = responseBody.path("status").asText("");
        if ("failed".equalsIgnoreCase(status) || "cancelled".equalsIgnoreCase(status)) {
            throw new AiTransientException("Gemini interaction ended with non-success status: " + status);
        }

        String outputJson = extractOutputText(responseBody);
        if (outputJson == null || outputJson.isBlank()) {
            throw new AiTransientException("Gemini Interactions API response did not contain model_output text");
        }

        GeminiStructuredEvaluationDto dto;
        try {
            dto = objectMapper.readValue(outputJson, GeminiStructuredEvaluationDto.class);
        } catch (JsonProcessingException ex) {
            throw new AiTransientException("Failed to deserialize Gemini structured output JSON: " + ex.getMessage(), ex);
        }

        JobMarket market = parseEnum(dto.market(), JobMarket.class, jobPosting.getMarket());
        WorkModel workModel = parseEnum(dto.workModel(), WorkModel.class, jobPosting.getWorkModel());
        ContractType contractType = parseEnum(dto.contractType(), ContractType.class, jobPosting.getContractType());
        EnglishRequirement englishReq = parseEnum(
                dto.requiredEnglishLevel(),
                EnglishRequirement.class,
                jobPosting.getEnglishRequirement()
        );
        SalaryRange salaryRange = parseSalaryRange(dto.salaryMin(), dto.salaryMax(), dto.salaryCurrency());
        if (salaryRange == null) {
            salaryRange = jobPosting.getSalaryRange();
        }

        MatchScore stackScore = clampScore(dto.stackScore(), "stackScore");
        MatchScore seniorityScore = clampScore(dto.seniorityDomainScore(), "seniorityDomainScore");
        MatchScore eligibilityScore = clampScore(dto.eligibilitySalaryScore(), "eligibilitySalaryScore");
        MatchScore englishScore = dto.englishViabilityScore() != null
                ? clampScore(dto.englishViabilityScore(), "englishViabilityScore")
                : null;

        String modelUsed = responseBody.path("model").asText("").isBlank()
                ? properties.model()
                : responseBody.path("model").asText();

        return new AiJobAnalysisResult(
                market,
                workModel,
                contractType,
                englishReq,
                salaryRange,
                stackScore,
                seniorityScore,
                eligibilityScore,
                englishScore,
                sanitizeList(dto.matchedSkills()),
                sanitizeList(dto.missingSkills()),
                sanitizeList(dto.redFlags()),
                sanitizeList(dto.tailoringSuggestions()),
                dto.summary(),
                modelUsed
        );
    }

    /**
     * Extracts trailing model_output text parts per Gemini Interactions API v1 steps schema.
     */
    private String extractOutputText(JsonNode responseBody) {
        JsonNode steps = responseBody.path("steps");
        if (!steps.isArray() || steps.isEmpty()) {
            return null;
        }

        StringBuilder extracted = new StringBuilder();
        for (int i = steps.size() - 1; i >= 0; i--) {
            JsonNode step = steps.get(i);
            if (!"model_output".equals(step.path("type").asText())) {
                if (!extracted.isEmpty()) {
                    break;
                }
                continue;
            }
            JsonNode content = step.path("content");
            if (content.isArray()) {
                StringBuilder stepText = new StringBuilder();
                for (JsonNode part : content) {
                    if ("text".equals(part.path("type").asText()) && part.hasNonNull("text")) {
                        stepText.append(part.get("text").asText());
                    }
                }
                if (!stepText.isEmpty()) {
                    extracted.insert(0, stepText);
                }
            }
        }
        return extracted.toString().trim();
    }

    private SalaryRange parseSalaryRange(BigDecimal min, BigDecimal max, String currencyCode) {
        if ((min == null && max == null) || currencyCode == null || currencyCode.isBlank()) {
            return null;
        }
        Currency currency;
        try {
            currency = Currency.fromCode(currencyCode);
        } catch (RuntimeException ex) {
            log.debug("Ignoring unrecognized salary currency from AI output: {}", currencyCode);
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

    private MatchScore clampScore(Integer rawValue, String fieldName) {
        if (rawValue == null) {
            throw new AiTransientException("Gemini structured output missing required score field: " + fieldName);
        }
        int clamped = Math.max(MatchScore.MIN_VALUE, Math.min(MatchScore.MAX_VALUE, rawValue));
        return MatchScore.of(clamped);
    }

    private static <E extends Enum<E>> E parseEnum(String raw, Class<E> enumType, E fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static List<String> sanitizeList(List<String> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .toList();
    }

    private static String nullSafe(String value) {
        return (value == null || value.isBlank()) ? "N/A" : value;
    }

    private static String truncate(String value, int maxChars) {
        if (value == null || value.length() <= maxChars) {
            return value;
        }
        return value.substring(0, maxChars);
    }

    private static Map<String, Object> buildResponseJsonSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("market", Map.of("type", "string", "enum", List.of("NATIONAL_BR", "INTERNATIONAL")));
        properties.put("workModel", Map.of("type", "string", "enum", List.of("REMOTE", "HYBRID", "ONSITE")));
        properties.put("contractType", Map.of(
                "type", "string",
                "enum", List.of("CLT", "PJ", "CONTRACTOR_B2B", "EOR", "VISA_SPONSORSHIP", "UNKNOWN")
        ));
        properties.put("requiredEnglishLevel", Map.of(
                "type", "string",
                "enum", List.of("NONE_PT_BR", "TECHNICAL_READING", "B1", "B2", "C1_FLUENT", "UNSPECIFIED")
        ));
        properties.put("salaryMin", Map.of("type", List.of("number", "null")));
        properties.put("salaryMax", Map.of("type", List.of("number", "null")));
        properties.put("salaryCurrency", Map.of(
                "type", List.of("string", "null"),
                "enum", java.util.Arrays.asList("BRL", "USD", "EUR", null)
        ));
        properties.put("stackScore", Map.of("type", "integer", "minimum", 0, "maximum", 100));
        properties.put("seniorityDomainScore", Map.of("type", "integer", "minimum", 0, "maximum", 100));
        properties.put("eligibilitySalaryScore", Map.of("type", "integer", "minimum", 0, "maximum", 100));
        properties.put("englishViabilityScore", Map.of(
                "type", List.of("integer", "null"),
                "minimum", 0,
                "maximum", 100
        ));
        properties.put("matchedSkills", Map.of("type", "array", "items", Map.of("type", "string")));
        properties.put("missingSkills", Map.of("type", "array", "items", Map.of("type", "string")));
        properties.put("redFlags", Map.of("type", "array", "items", Map.of("type", "string")));
        properties.put("tailoringSuggestions", Map.of("type", "array", "items", Map.of("type", "string")));
        properties.put("summary", Map.of("type", "string"));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of(
                "market",
                "workModel",
                "contractType",
                "requiredEnglishLevel",
                "stackScore",
                "seniorityDomainScore",
                "eligibilitySalaryScore",
                "matchedSkills",
                "missingSkills",
                "redFlags",
                "tailoringSuggestions",
                "summary"
        ));
        return schema;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GeminiStructuredEvaluationDto(
            String market,
            String workModel,
            String contractType,
            String requiredEnglishLevel,
            BigDecimal salaryMin,
            BigDecimal salaryMax,
            String salaryCurrency,
            Integer stackScore,
            Integer seniorityDomainScore,
            Integer eligibilitySalaryScore,
            Integer englishViabilityScore,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> redFlags,
            List<String> tailoringSuggestions,
            String summary
    ) {
    }
}
