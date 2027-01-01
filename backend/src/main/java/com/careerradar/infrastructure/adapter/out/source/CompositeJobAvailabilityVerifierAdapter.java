package com.careerradar.infrastructure.adapter.out.source;

import com.careerradar.domain.port.out.JobAvailabilityCheckResult;
import com.careerradar.domain.port.out.JobAvailabilityVerifierPort;
import com.careerradar.domain.service.JobListingValidityPolicy;
import com.careerradar.infrastructure.config.IngestionProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifies live job availability via source-native APIs (GitHub Issues API, Greenhouse Job API)
 * and lightweight HTTP GET liveness + closed-banner inspection for aggregator URLs (Adzuna, Remotive, etc.).
 * Fails open (returns UNKNOWN) on WAF 403, rate limits 429, 5xx, or network timeouts.
 */
@Component
public class CompositeJobAvailabilityVerifierAdapter implements JobAvailabilityVerifierPort {

    private static final Logger log = LoggerFactory.getLogger(CompositeJobAvailabilityVerifierAdapter.class);
    private static final int MAX_RESPONSE_BODY_BYTES = 64 * 1024;
    private static final String USER_AGENT = "Mozilla/5.0 (compatible; CareerRadar-JobVerifier/1.0)";

    private static final Pattern GITHUB_EXTERNAL_ID_PATTERN = Pattern.compile("^([^/\\s]+)/([^#\\s]+)#(\\d+)$");
    private static final Pattern GITHUB_ISSUE_URL_PATTERN = Pattern.compile(
            "https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/issues/(\\d+)(?:[/?#].*)?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern GREENHOUSE_EXTERNAL_ID_PATTERN = Pattern.compile("^([^:\\s]+):(\\d+)$");

    private static final List<Pattern> CLOSED_PAGE_PATTERNS = List.of(
            // English ATS / job board closed banners
            Pattern.compile("(?<![a-z0-9])no\\s+longer\\s+accepting\\s+(?:applications|candidates|submissions)(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])job\\s+you\\s+are\\s+looking\\s+for\\s+is\\s+no\\s+longer(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])sorry,?\\s+we\\s+couldn'?t\\s+find\\s+that(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])sorry,?\\s+we\\s+could\\s+not\\s+find\\s+that(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])this\\s+(?:job|position|role|posting|opening|vacancy)\\s+(?:has\\s+been\\s+|is\\s+)?(?:now\\s+)?(?:closed|filled|expired|no\\s+longer\\s+(?:available|open|active))(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])(?:job|posting|listing|vacancy)\\s+(?:has\\s+)?expired(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])(?:posting|job|vacancy)\\s+not\\s+found(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])(?:the\\s+)?(?:position|role|job)\\s+(?:has\\s+been\\s+|is\\s+now\\s+)(?:filled|closed)(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])applications?\\s+(?:are|is)\\s+(?:now\\s+)?closed(?![a-z0-9])"),
            // PT-BR ATS / job board closed banners
            Pattern.compile("(?<![a-z0-9])vaga\\s+(?:ja\\s+)?(?:foi\\s+|esta\\s+)?(?:encerrada|expirada|preenchida|fechada|cancelada|inativa|nao\\s+encontrada)(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])esta\\s+(?:vaga|oportunidade|posicao)\\s+(?:nao\\s+esta\\s+mais\\s+(?:disponivel|aberta)|foi\\s+(?:encerrada|preenchida|cancelada))(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])processo\\s+seletivo\\s+(?:ja\\s+)?(?:foi\\s+|esta\\s+)?(?:encerrado|finalizado|fechado|cancelado)(?![a-z0-9])"),
            Pattern.compile("(?<![a-z0-9])(?:inscricoes|candidaturas?)\\s+(?:ja\\s+)?(?:estao\\s+|foram\\s+)?(?:encerradas?|fechadas?|finalizadas?)(?![a-z0-9])")
    );

    private final HttpClient httpClient;
    private final IngestionProperties properties;
    private final ObjectMapper objectMapper;
    private final JobListingValidityPolicy validityPolicy;
    private final Duration readTimeout;

    @Autowired
    public CompositeJobAvailabilityVerifierAdapter(
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper,
            JobListingValidityPolicy validityPolicy
    ) {
        this(
                HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(ingestionProperties.freshness().livenessConnectTimeout())
                        .build(),
                ingestionProperties,
                objectMapper,
                validityPolicy
        );
    }

    CompositeJobAvailabilityVerifierAdapter(
            HttpClient httpClient,
            IngestionProperties ingestionProperties,
            ObjectMapper objectMapper,
            JobListingValidityPolicy validityPolicy
    ) {
        this.httpClient = httpClient;
        this.properties = ingestionProperties;
        this.objectMapper = objectMapper;
        this.validityPolicy = validityPolicy;
        this.readTimeout = ingestionProperties.freshness().livenessReadTimeout();
    }

    @Override
    public JobAvailabilityCheckResult checkAvailability(String source, String externalId, String sourceUrl) {
        String normalizedSource = source != null ? source.trim().toLowerCase(Locale.ROOT) : "";

        if (GitHubIssuesBrAdapter.SOURCE_NAME.equals(normalizedSource)) {
            JobAvailabilityCheckResult ghResult = checkGitHubIssue(externalId, sourceUrl);
            if (ghResult != null) {
                return ghResult;
            }
        } else if (GreenhouseAdapter.SOURCE_NAME.equals(normalizedSource)) {
            JobAvailabilityCheckResult greenhouseResult = checkGreenhouseJob(externalId);
            if (greenhouseResult != null) {
                return greenhouseResult;
            }
        }

        return checkGenericHttpUrl(sourceUrl);
    }

    private JobAvailabilityCheckResult checkGitHubIssue(String externalId, String sourceUrl) {
        String owner = null;
        String repo = null;
        String number = null;

        if (externalId != null) {
            Matcher idMatcher = GITHUB_EXTERNAL_ID_PATTERN.matcher(externalId.trim());
            if (idMatcher.matches()) {
                owner = idMatcher.group(1);
                repo = idMatcher.group(2);
                number = idMatcher.group(3);
            }
        }
        if (owner == null && sourceUrl != null) {
            Matcher urlMatcher = GITHUB_ISSUE_URL_PATTERN.matcher(sourceUrl.trim());
            if (urlMatcher.matches()) {
                owner = urlMatcher.group(1);
                repo = urlMatcher.group(2);
                number = urlMatcher.group(3);
            }
        }
        if (owner == null) {
            return null;
        }

        IngestionProperties.GitHubBrProperties ghProps = properties.sources().githubBr();
        String baseUrl = stripTrailingSlash(ghProps.baseUrl());
        URI uri = URI.create("%s/repos/%s/%s/issues/%s".formatted(baseUrl, owner, repo, number));

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(readTimeout)
                .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .header(HttpHeaders.USER_AGENT, USER_AGENT);
        if (!ghProps.token().isBlank()) {
            requestBuilder.header(HttpHeaders.AUTHORIZATION, "Bearer " + ghProps.token());
        }

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            int status = response.statusCode();
            String body = readBoundedBody(response.body());

            if (status == 404 || status == 410) {
                return JobAvailabilityCheckResult.closed("GitHub issue not found (HTTP %d)".formatted(status));
            }
            if (status == 200) {
                JsonNode node = objectMapper.readTree(body);
                String state = node.path("state").asText("");
                if (!"open".equalsIgnoreCase(state)) {
                    return JobAvailabilityCheckResult.closed("GitHub issue state is '%s'".formatted(state));
                }
                String title = node.path("title").asText("");
                List<String> labels = new ArrayList<>();
                if (node.has("labels") && node.get("labels").isArray()) {
                    for (JsonNode labelNode : node.get("labels")) {
                        String labelName = labelNode.path("name").asText("");
                        if (!labelName.isBlank()) {
                            labels.add(labelName);
                        }
                    }
                }
                if (validityPolicy.hasClosedTagOrTitle(labels, title)) {
                    return JobAvailabilityCheckResult.closed("GitHub issue updated with closed label or title");
                }
                return JobAvailabilityCheckResult.open();
            }
            return JobAvailabilityCheckResult.unknown("GitHub API returned HTTP %d".formatted(status));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return JobAvailabilityCheckResult.unknown("Interrupted while checking GitHub issue");
        } catch (IOException | RuntimeException ex) {
            log.debug("GitHub availability check failed for {}/{}#{}: {}", owner, repo, number, ex.getMessage());
            return JobAvailabilityCheckResult.unknown("GitHub availability check error: " + ex.getMessage());
        }
    }

    private JobAvailabilityCheckResult checkGreenhouseJob(String externalId) {
        if (externalId == null) {
            return null;
        }
        Matcher matcher = GREENHOUSE_EXTERNAL_ID_PATTERN.matcher(externalId.trim());
        if (!matcher.matches()) {
            return null;
        }

        String boardToken = matcher.group(1);
        String jobId = matcher.group(2);
        String baseUrl = stripTrailingSlash(properties.sources().greenhouse().baseUrl());
        URI uri = URI.create("%s/v1/boards/%s/jobs/%s".formatted(baseUrl, boardToken, jobId));

        HttpRequest request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(readTimeout)
                .header(HttpHeaders.ACCEPT, "application/json")
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .build();

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            int status = response.statusCode();
            // Always close stream to release connection
            try (InputStream ignored = response.body()) {
                // no body parsing needed
            }
            if (status == 200) {
                return JobAvailabilityCheckResult.open();
            }
            if (status == 404 || status == 410) {
                return JobAvailabilityCheckResult.closed("Greenhouse posting no longer exists (HTTP %d)".formatted(status));
            }
            return JobAvailabilityCheckResult.unknown("Greenhouse API returned HTTP %d".formatted(status));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return JobAvailabilityCheckResult.unknown("Interrupted while checking Greenhouse job");
        } catch (IOException | RuntimeException ex) {
            log.debug("Greenhouse availability check failed for {}:{}: {}", boardToken, jobId, ex.getMessage());
            return JobAvailabilityCheckResult.unknown("Greenhouse availability check error: " + ex.getMessage());
        }
    }

    private JobAvailabilityCheckResult checkGenericHttpUrl(String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank()) {
            return JobAvailabilityCheckResult.unknown("Source URL is blank");
        }

        URI uri;
        try {
            uri = URI.create(sourceUrl.trim());
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return JobAvailabilityCheckResult.unknown("Unsupported URL scheme");
            }
        } catch (IllegalArgumentException ex) {
            return JobAvailabilityCheckResult.unknown("Malformed source URL");
        }

        HttpRequest request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(readTimeout)
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .header(HttpHeaders.ACCEPT, "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
                .build();

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            int status = response.statusCode();
            String body = readBoundedBody(response.body());

            if (status == 404 || status == 410) {
                return JobAvailabilityCheckResult.closed("Job URL returned HTTP %d".formatted(status));
            }

            if (status >= 200 && status < 300) {
                URI finalUri = response.uri();
                if (isClosedRedirectUri(finalUri)) {
                    return JobAvailabilityCheckResult.closed("Job URL redirected to expired/error page: " + finalUri);
                }

                String plainText = JobListingValidityPolicy.normalizeText(JobMetadataExtractor.stripHtml(body));
                for (Pattern closedPattern : CLOSED_PAGE_PATTERNS) {
                    if (closedPattern.matcher(plainText).find()) {
                        return JobAvailabilityCheckResult.closed("Job page body indicates posting is closed or expired");
                    }
                }
                return JobAvailabilityCheckResult.open();
            }

            return JobAvailabilityCheckResult.unknown("Job URL returned HTTP %d".formatted(status));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return JobAvailabilityCheckResult.unknown("Interrupted while checking job URL");
        } catch (IOException | RuntimeException ex) {
            log.debug("Generic URL availability check failed for {}: {}", sourceUrl, ex.getMessage());
            return JobAvailabilityCheckResult.unknown("URL availability check error: " + ex.getMessage());
        }
    }

    private static boolean isClosedRedirectUri(URI finalUri) {
        if (finalUri == null) {
            return false;
        }
        String query = finalUri.getQuery() != null ? finalUri.getQuery().toLowerCase(Locale.ROOT) : "";
        String path = finalUri.getPath() != null ? finalUri.getPath().toLowerCase(Locale.ROOT) : "";
        return query.contains("error=true")
                || path.endsWith("/404")
                || path.contains("/job-expired")
                || path.contains("/vaga-encerrada")
                || path.endsWith("/expired");
    }

    private static String readBoundedBody(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return "";
        }
        try (InputStream in = inputStream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while (total < MAX_RESPONSE_BODY_BYTES && (read = in.read(buffer, 0, Math.min(buffer.length, MAX_RESPONSE_BODY_BYTES - total))) != -1) {
                out.write(buffer, 0, read);
                total += read;
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    private static String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
