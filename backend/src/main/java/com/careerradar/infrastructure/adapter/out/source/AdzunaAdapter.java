package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.JobSourceClient;
import com.careerradar.domain.port.out.RawJobListing;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fetches jobs from Adzuna Jobs API across configured countries (e.g., br and us).
 * Gracefully skips when ADZUNA_APP_ID or ADZUNA_APP_KEY are not configured.
 */
@Component
public class AdzunaAdapter implements JobSourceClient {

    public static final String SOURCE_NAME = "adzuna";

    private static final Logger log = LoggerFactory.getLogger(AdzunaAdapter.class);
    private static final Set<String> EURO_COUNTRIES = Set.of("de", "fr", "nl", "es", "it", "pt", "at", "be", "ie");

    private final RestClient restClient;
    private final IngestionProperties.AdzunaProperties properties;
    private final int maxDaysOld;
    private final ObjectMapper objectMapper;

    public AdzunaAdapter(
            RestClient.Builder restClientBuilder,
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper
    ) {
        this.properties = ingestionProperties.sources().adzuna();
        this.maxDaysOld = ingestionProperties.freshness().maxJobAgeDays();
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder
                .baseUrl(this.properties.baseUrl())
                .build();
    }

    @Override
    public String sourceName() {
        return SOURCE_NAME;
    }

    @Override
    public JobMarket supportedMarket() {
        boolean onlyInternational = properties.countries().stream()
                .noneMatch(country -> "br".equalsIgnoreCase(country));
        return onlyInternational ? JobMarket.INTERNATIONAL : JobMarket.NATIONAL_BR;
    }

    @Override
    public List<RawJobListing> fetchJobs() {
        if (!properties.enabled()) {
            log.info("AdzunaAdapter is disabled. Skipping.");
            return List.of();
        }
        if (!properties.hasCredentials()) {
            log.info("Adzuna credentials (ADZUNA_APP_ID / ADZUNA_APP_KEY) not configured. Skipping gracefully.");
            return List.of();
        }

        List<RawJobListing> listings = new ArrayList<>();
        for (String country : properties.countries()) {
            if (country == null || country.isBlank()) {
                continue;
            }
            fetchCountryJobs(country.trim().toLowerCase(Locale.ROOT), listings);
        }
        return listings;
    }

    private void fetchCountryJobs(String country, List<RawJobListing> listings) {
        try {
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/api/jobs/{country}/search/1")
                            .queryParam("app_id", properties.appId())
                            .queryParam("app_key", properties.appKey())
                            .queryParam("results_per_page", properties.resultsPerPage())
                            .queryParam("what", properties.query())
                            .queryParam("max_days_old", maxDaysOld)
                            .queryParam("sort_by", "date")
                            .queryParam("content-type", "application/json")
                            .build(country))
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || !root.has("results") || !root.get("results").isArray()) {
                return;
            }

            JobMarket market = resolveMarket(country);
            Currency currency = resolveCurrency(country);

            for (JsonNode resultNode : root.get("results")) {
                AdzunaJobPayload payload = objectMapper.treeToValue(resultNode, AdzunaJobPayload.class);
                if (payload == null || payload.title() == null || payload.title().isBlank()
                        || payload.redirectUrl() == null || payload.redirectUrl().isBlank()) {
                    continue;
                }
                listings.add(toRawJobListing(country, market, currency, payload, resultNode));
            }
        } catch (RestClientException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("Failed to fetch Adzuna jobs for country '{}': {}", country, ex.getMessage());
        }
    }

    private RawJobListing toRawJobListing(
            String country,
            JobMarket market,
            Currency currency,
            AdzunaJobPayload payload,
            JsonNode rawNode
    ) {
        String title = JobMetadataExtractor.stripHtml(payload.title());
        String company = (payload.company() != null && payload.company().displayName() != null
                && !payload.company().displayName().isBlank())
                ? payload.company().displayName().trim()
                : "Unknown Company";
        String location = (payload.location() != null && payload.location().displayName() != null
                && !payload.location().displayName().isBlank())
                ? payload.location().displayName().trim()
                : country.toUpperCase(Locale.ROOT);
        String description = (payload.description() != null && !payload.description().isBlank())
                ? JobMetadataExtractor.stripHtml(payload.description())
                : title;

        List<String> hints = new ArrayList<>();
        if (payload.contractType() != null) {
            hints.add(payload.contractType());
        }
        if (payload.contractTime() != null) {
            hints.add(payload.contractTime());
        }
        if (payload.category() != null && payload.category().label() != null) {
            hints.add(payload.category().label());
        }

        WorkModel workModel = JobMetadataExtractor.detectWorkModel(hints, title, location + " " + description, WorkModel.ONSITE);
        ContractType contractType = resolveContractType(payload, title, description);
        SeniorityLevel seniorityLevel = JobMetadataExtractor.detectSeniority(hints, title);
        EnglishRequirement englishRequirement = JobMetadataExtractor.detectEnglishRequirement(
                hints,
                description,
                market.isNational() ? EnglishRequirement.NONE_PT_BR : EnglishRequirement.UNSPECIFIED
        );
        SalaryRange salaryRange = JobMetadataExtractor.safeSalaryRange(payload.salaryMin(), payload.salaryMax(), currency);
        Set<String> tags = JobMetadataExtractor.extractTags(
                payload.category() != null && payload.category().tag() != null ? List.of(payload.category().tag(), country) : List.of(country),
                title
        );
        Instant publishedAt = JobMetadataExtractor.parseInstant(payload.created());
        String externalId = (payload.id() != null && !payload.id().isBlank())
                ? country + ":" + payload.id().trim()
                : payload.redirectUrl().trim();

        return new RawJobListing(
                SOURCE_NAME,
                externalId,
                title,
                company,
                location,
                description,
                payload.redirectUrl().trim(),
                market,
                workModel,
                contractType,
                englishRequirement,
                seniorityLevel,
                salaryRange,
                tags,
                publishedAt,
                JobMetadataExtractor.toJsonSafe(objectMapper, rawNode)
        );
    }

    private ContractType resolveContractType(AdzunaJobPayload payload, String title, String description) {
        List<String> hints = payload.contractType() != null ? List.of(payload.contractType()) : List.of();
        ContractType detected = JobMetadataExtractor.detectContractType(hints, title, description, ContractType.UNKNOWN);
        if (detected != ContractType.UNKNOWN) {
            return detected;
        }
        if ("contract".equalsIgnoreCase(payload.contractType())) {
            return ContractType.CONTRACTOR_B2B;
        }
        return ContractType.UNKNOWN;
    }

    private JobMarket resolveMarket(String country) {
        return "br".equalsIgnoreCase(country) ? JobMarket.NATIONAL_BR : JobMarket.INTERNATIONAL;
    }

    private Currency resolveCurrency(String country) {
        if ("br".equalsIgnoreCase(country)) {
            return Currency.BRL;
        }
        if (EURO_COUNTRIES.contains(country.toLowerCase(Locale.ROOT))) {
            return Currency.EUR;
        }
        return Currency.USD;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AdzunaJobPayload(
            String id,
            String title,
            String description,
            @JsonProperty("redirect_url") String redirectUrl,
            String created,
            @JsonProperty("salary_min") BigDecimal salaryMin,
            @JsonProperty("salary_max") BigDecimal salaryMax,
            @JsonProperty("contract_type") String contractType,
            @JsonProperty("contract_time") String contractTime,
            AdzunaCompany company,
            AdzunaLocation location,
            AdzunaCategory category
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AdzunaCompany(@JsonProperty("display_name") String displayName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AdzunaLocation(@JsonProperty("display_name") String displayName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AdzunaCategory(String label, String tag) {
    }
}
