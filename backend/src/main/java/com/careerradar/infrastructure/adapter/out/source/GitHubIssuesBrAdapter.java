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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fetches Brazilian developer job openings published as open GitHub Issues
 * (e.g., backend-br/vagas, frontendbr/vagas, soujava/vagas-java).
 */
@Component
public class GitHubIssuesBrAdapter implements JobSourceClient {

    public static final String SOURCE_NAME = "github-issues-br";

    private static final Logger log = LoggerFactory.getLogger(GitHubIssuesBrAdapter.class);
    private static final Pattern BRACKET_LOCATION_PATTERN = Pattern.compile("^\\[([^\\]]+)]");
    private static final Pattern COMPANY_AT_PATTERN = Pattern.compile("(?:@|\\bna\\s+|\\bno\\s+|\\bem\\s+)([\\p{L}0-9.&\\- ]{2,60})$", Pattern.CASE_INSENSITIVE);

    private final RestClient restClient;
    private final IngestionProperties.GitHubBrProperties properties;
    private final Duration maxJobAge;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public GitHubIssuesBrAdapter(
            RestClient.Builder restClientBuilder,
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.properties = ingestionProperties.sources().githubBr();
        this.maxJobAge = ingestionProperties.freshness().maxJobAge();
        this.objectMapper = objectMapper;
        this.clock = clock != null ? clock : Clock.systemUTC();

        RestClient.Builder builder = restClientBuilder
                .baseUrl(this.properties.baseUrl())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json");
        if (!this.properties.token().isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + this.properties.token());
        }
        this.restClient = builder.build();
    }

    @Override
    public String sourceName() {
        return SOURCE_NAME;
    }

    @Override
    public JobMarket supportedMarket() {
        return JobMarket.NATIONAL_BR;
    }

    @Override
    public List<RawJobListing> fetchJobs() {
        if (!properties.enabled() || properties.repositories().isEmpty()) {
            log.info("GitHubIssuesBrAdapter is disabled or has no repositories configured. Skipping.");
            return List.of();
        }

        List<RawJobListing> results = new ArrayList<>();
        for (String repository : properties.repositories()) {
            String[] parts = repository.split("/");
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                log.warn("Invalid GitHub repository format '{}'. Expected 'owner/repo'.", repository);
                continue;
            }
            String owner = parts[0].trim();
            String repo = parts[1].trim();
            fetchRepositoryIssues(owner, repo, results);
        }
        return results;
    }

    private void fetchRepositoryIssues(String owner, String repo, List<RawJobListing> results) {
        try {
            String sinceParam = (maxJobAge != null && !maxJobAge.isZero())
                    ? clock.instant().minus(maxJobAge).truncatedTo(ChronoUnit.SECONDS).toString()
                    : null;

            List<JsonNode> rawIssues = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder
                                .path("/repos/{owner}/{repo}/issues")
                                .queryParam("state", "open")
                                .queryParam("sort", "created")
                                .queryParam("direction", "desc")
                                .queryParam("per_page", properties.perPage());
                        if (sinceParam != null) {
                            builder.queryParam("since", sinceParam);
                        }
                        return builder.build(owner, repo);
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (rawIssues == null || rawIssues.isEmpty()) {
                return;
            }

            for (JsonNode issueNode : rawIssues) {
                // GitHub REST API /issues also returns pull requests; skip them.
                if (issueNode.has("pull_request")) {
                    continue;
                }
                GitHubIssuePayload issue = objectMapper.treeToValue(issueNode, GitHubIssuePayload.class);
                if (issue == null || issue.title() == null || issue.title().isBlank()
                        || issue.htmlUrl() == null || issue.htmlUrl().isBlank()) {
                    continue;
                }
                if (issue.state() != null && !"open".equalsIgnoreCase(issue.state().trim())) {
                    continue;
                }
                results.add(toRawJobListing(owner, repo, issue, issueNode));
            }
        } catch (RestClientException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("Failed to fetch GitHub issues from {}/{}: {}", owner, repo, ex.getMessage());
        }
    }

    private RawJobListing toRawJobListing(
            String owner,
            String repo,
            GitHubIssuePayload issue,
            JsonNode rawNode
    ) {
        List<String> labelNames = issue.labels() == null
                ? List.of()
                : issue.labels().stream()
                .map(GitHubLabel::name)
                .filter(name -> name != null && !name.isBlank())
                .toList();

        String title = issue.title().trim();
        String description = (issue.body() != null && !issue.body().isBlank()) ? issue.body().trim() : title;
        String location = extractLocation(title, labelNames);
        String company = extractCompany(title, issue.user(), owner + "/" + repo);

        WorkModel workModel = JobMetadataExtractor.detectWorkModel(labelNames, title, location, WorkModel.ONSITE);
        ContractType contractType = JobMetadataExtractor.detectContractType(labelNames, title, description, ContractType.UNKNOWN);
        SeniorityLevel seniorityLevel = JobMetadataExtractor.detectSeniority(labelNames, title);
        EnglishRequirement englishRequirement = JobMetadataExtractor.detectEnglishRequirement(
                labelNames, description, EnglishRequirement.NONE_PT_BR
        );
        SalaryRange salaryRange = JobMetadataExtractor.parseSalaryRange(title + " " + description);
        Set<String> tags = JobMetadataExtractor.extractTags(labelNames, title);
        Instant publishedAt = JobMetadataExtractor.parseInstant(issue.createdAt());

        String externalId = "%s/%s#%d".formatted(owner, repo, issue.number());
        String rawPayloadJson = JobMetadataExtractor.toJsonSafe(objectMapper, rawNode);

        return new RawJobListing(
                SOURCE_NAME,
                externalId,
                title,
                company,
                location,
                description,
                issue.htmlUrl().trim(),
                JobMarket.NATIONAL_BR,
                workModel,
                contractType,
                englishRequirement,
                seniorityLevel,
                salaryRange,
                tags,
                publishedAt,
                rawPayloadJson
        );
    }

    private String extractLocation(String title, List<String> labels) {
        Matcher bracketMatcher = BRACKET_LOCATION_PATTERN.matcher(title);
        if (bracketMatcher.find()) {
            return bracketMatcher.group(1).trim();
        }
        for (String label : labels) {
            String normalized = JobMetadataExtractor.normalizeForMatching(label);
            if (normalized.contains("remoto") || normalized.contains("sao paulo")
                    || normalized.contains("rio de janeiro") || normalized.contains("belo horizonte")
                    || normalized.contains("curitiba") || normalized.contains("florianopolis")) {
                return label.trim();
            }
        }
        return "Brasil";
    }

    private String extractCompany(String title, GitHubUser user, String repoFallback) {
        Matcher atMatcher = COMPANY_AT_PATTERN.matcher(title);
        if (atMatcher.find()) {
            String candidate = atMatcher.group(1).trim();
            if (!candidate.isBlank()) {
                return candidate;
            }
        }
        if (user != null && user.login() != null && !user.login().isBlank()) {
            return user.login().trim();
        }
        return repoFallback;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubIssuePayload(
            long id,
            long number,
            String state,
            String title,
            String body,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("created_at") String createdAt,
            List<GitHubLabel> labels,
            GitHubUser user
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubLabel(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubUser(String login) {
    }
}
