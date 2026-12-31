package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.model.vo.ContractType;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Fetches jobs from Greenhouse public Job Board API for configurable BR/LATAM and global companies.
 */
@Component
public class GreenhouseAdapter implements JobSourceClient {

    public static final String SOURCE_NAME = "greenhouse";

    private static final Logger log = LoggerFactory.getLogger(GreenhouseAdapter.class);

    private final RestClient restClient;
    private final IngestionProperties.GreenhouseProperties properties;
    private final ObjectMapper objectMapper;

    public GreenhouseAdapter(
            RestClient.Builder restClientBuilder,
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper
    ) {
        this.properties = ingestionProperties.sources().greenhouse();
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
        return JobMarket.INTERNATIONAL;
    }

    @Override
    public List<RawJobListing> fetchJobs() {
        if (!properties.enabled() || properties.boards().isEmpty()) {
            log.info("GreenhouseAdapter is disabled or has no boards configured. Skipping.");
            return List.of();
        }

        List<RawJobListing> listings = new ArrayList<>();
        for (IngestionProperties.GreenhouseBoard board : properties.boards()) {
            if (board == null || board.token().isBlank()) {
                continue;
            }
            fetchBoardJobs(board, listings);
        }
        return listings;
    }

    private void fetchBoardJobs(IngestionProperties.GreenhouseBoard board, List<RawJobListing> listings) {
        try {
            JsonNode root = restClient.get()
                    .uri("/v1/boards/{boardToken}/jobs?content=true", board.token())
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || !root.has("jobs") || !root.get("jobs").isArray()) {
                return;
            }

            for (JsonNode jobNode : root.get("jobs")) {
                GreenhouseJobPayload payload = objectMapper.treeToValue(jobNode, GreenhouseJobPayload.class);
                if (payload == null || payload.title() == null || payload.title().isBlank()
                        || payload.absoluteUrl() == null || payload.absoluteUrl().isBlank()) {
                    continue;
                }
                listings.add(toRawJobListing(board, payload, jobNode));
            }
        } catch (RestClientException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("Failed to fetch Greenhouse jobs for board '{}': {}", board.token(), ex.getMessage());
        }
    }

    private RawJobListing toRawJobListing(
            IngestionProperties.GreenhouseBoard board,
            GreenhouseJobPayload payload,
            JsonNode rawNode
    ) {
        String title = payload.title().trim();
        String location = (payload.location() != null && payload.location().name() != null
                && !payload.location().name().isBlank())
                ? payload.location().name().trim()
                : "Unspecified";
        String strippedContent = JobMetadataExtractor.stripHtml(payload.content());
        String description = !strippedContent.isBlank() ? strippedContent : title;

        List<String> hints = new ArrayList<>();
        if (payload.departments() != null) {
            payload.departments().stream()
                    .map(GreenhouseNamedItem::name)
                    .filter(name -> name != null && !name.isBlank())
                    .forEach(hints::add);
        }
        if (payload.offices() != null) {
            payload.offices().stream()
                    .map(GreenhouseNamedItem::name)
                    .filter(name -> name != null && !name.isBlank())
                    .forEach(hints::add);
        }

        WorkModel workModel = JobMetadataExtractor.detectWorkModel(hints, title, location, WorkModel.HYBRID);
        ContractType contractType = JobMetadataExtractor.detectContractType(hints, title, description, ContractType.UNKNOWN);
        SeniorityLevel seniorityLevel = JobMetadataExtractor.detectSeniority(hints, title);
        EnglishRequirement englishRequirement = JobMetadataExtractor.detectEnglishRequirement(
                hints,
                description,
                board.market().isNational() ? EnglishRequirement.NONE_PT_BR : EnglishRequirement.UNSPECIFIED
        );
        SalaryRange salaryRange = JobMetadataExtractor.parseSalaryRange(description);
        Set<String> tags = JobMetadataExtractor.extractTags(hints, title);
        Instant publishedAt = JobMetadataExtractor.parseInstant(payload.updatedAt());
        String externalId = payload.id() != null
                ? board.token() + ":" + payload.id()
                : payload.absoluteUrl().trim();

        return new RawJobListing(
                SOURCE_NAME,
                externalId,
                title,
                board.company(),
                location,
                description,
                payload.absoluteUrl().trim(),
                board.market(),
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

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GreenhouseJobPayload(
            Long id,
            String title,
            @JsonProperty("updated_at") String updatedAt,
            @JsonProperty("absolute_url") String absoluteUrl,
            String content,
            GreenhouseNamedItem location,
            List<GreenhouseNamedItem> departments,
            List<GreenhouseNamedItem> offices
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GreenhouseNamedItem(String name) {
    }
}
