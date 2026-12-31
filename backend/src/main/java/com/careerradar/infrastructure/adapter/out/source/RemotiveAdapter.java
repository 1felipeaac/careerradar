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
 * Fetches international remote software development jobs from Remotive public API.
 */
@Component
public class RemotiveAdapter implements JobSourceClient {

    public static final String SOURCE_NAME = "remotive";

    private static final Logger log = LoggerFactory.getLogger(RemotiveAdapter.class);

    private final RestClient restClient;
    private final IngestionProperties.RemotiveProperties properties;
    private final ObjectMapper objectMapper;

    public RemotiveAdapter(
            RestClient.Builder restClientBuilder,
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper
    ) {
        this.properties = ingestionProperties.sources().remotive();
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
        if (!properties.enabled()) {
            log.info("RemotiveAdapter is disabled. Skipping.");
            return List.of();
        }

        try {
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/remote-jobs")
                            .queryParam("category", properties.category())
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || !root.has("jobs") || !root.get("jobs").isArray()) {
                return List.of();
            }

            List<RawJobListing> listings = new ArrayList<>();
            int count = 0;
            for (JsonNode jobNode : root.get("jobs")) {
                if (count >= properties.limit()) {
                    break;
                }
                RemotiveJobPayload payload = objectMapper.treeToValue(jobNode, RemotiveJobPayload.class);
                if (payload == null || payload.title() == null || payload.title().isBlank()
                        || payload.url() == null || payload.url().isBlank()) {
                    continue;
                }
                listings.add(toRawJobListing(payload, jobNode));
                count++;
            }
            return listings;
        } catch (RestClientException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("Failed to fetch Remotive jobs: {}", ex.getMessage());
            return List.of();
        }
    }

    private RawJobListing toRawJobListing(RemotiveJobPayload payload, JsonNode rawNode) {
        String title = payload.title().trim();
        String company = (payload.companyName() != null && !payload.companyName().isBlank())
                ? payload.companyName().trim()
                : "Unknown Company";
        String location = (payload.candidateRequiredLocation() != null && !payload.candidateRequiredLocation().isBlank())
                ? payload.candidateRequiredLocation().trim()
                : "Remote";
        String description = (payload.description() != null && !payload.description().isBlank())
                ? JobMetadataExtractor.stripHtml(payload.description())
                : title;

        List<String> rawTags = new ArrayList<>();
        if (payload.tags() != null) {
            rawTags.addAll(payload.tags());
        }
        if (payload.category() != null && !payload.category().isBlank()) {
            rawTags.add(payload.category());
        }
        if (payload.jobType() != null && !payload.jobType().isBlank()) {
            rawTags.add(payload.jobType());
        }

        ContractType contractType = resolveContractType(payload.jobType(), rawTags, title, description);
        SeniorityLevel seniorityLevel = JobMetadataExtractor.detectSeniority(rawTags, title);
        EnglishRequirement englishRequirement = JobMetadataExtractor.detectEnglishRequirement(
                rawTags, description, EnglishRequirement.UNSPECIFIED
        );
        SalaryRange salaryRange = JobMetadataExtractor.parseSalaryRange(payload.salary());
        Set<String> tags = JobMetadataExtractor.extractTags(rawTags, title);
        Instant publishedAt = JobMetadataExtractor.parseInstant(payload.publicationDate());
        String externalId = payload.id() != null ? String.valueOf(payload.id()) : payload.url().trim();

        return new RawJobListing(
                SOURCE_NAME,
                externalId,
                title,
                company,
                location,
                description,
                payload.url().trim(),
                JobMarket.INTERNATIONAL,
                WorkModel.REMOTE,
                contractType,
                englishRequirement,
                seniorityLevel,
                salaryRange,
                tags,
                publishedAt,
                JobMetadataExtractor.toJsonSafe(objectMapper, rawNode)
        );
    }

    private ContractType resolveContractType(String jobType, List<String> tags, String title, String description) {
        ContractType detected = JobMetadataExtractor.detectContractType(tags, title, description, ContractType.UNKNOWN);
        if (detected != ContractType.UNKNOWN) {
            return detected;
        }
        if (jobType != null && (jobType.equalsIgnoreCase("contract") || jobType.equalsIgnoreCase("freelance"))) {
            return ContractType.CONTRACTOR_B2B;
        }
        return ContractType.UNKNOWN;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RemotiveJobPayload(
            Long id,
            String url,
            String title,
            @JsonProperty("company_name") String companyName,
            String category,
            List<String> tags,
            @JsonProperty("job_type") String jobType,
            @JsonProperty("publication_date") String publicationDate,
            @JsonProperty("candidate_required_location") String candidateRequiredLocation,
            String salary,
            String description
    ) {
    }
}
