package com.careerradar.infrastructure.config;

import com.careerradar.domain.model.vo.JobMarket;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "careerradar.ingestion")
public record IngestionProperties(
        SchedulerProperties scheduler,
        HttpProperties http,
        SourcesProperties sources,
        FreshnessProperties freshness,
        ReconciliationProperties reconciliation
) {
    @ConstructorBinding
    public IngestionProperties {
        scheduler = scheduler != null ? scheduler : new SchedulerProperties(true, "0 0 */4 * * *", Duration.ofMinutes(1), Duration.ofMinutes(15));
        http = http != null ? http : new HttpProperties(Duration.ofSeconds(5), Duration.ofSeconds(15));
        sources = sources != null ? sources : new SourcesProperties(null, null, null, null);
        freshness = freshness != null ? freshness : new FreshnessProperties(Duration.ofDays(30), true, Duration.ofSeconds(4), Duration.ofSeconds(6));
        reconciliation = reconciliation != null ? reconciliation : new ReconciliationProperties(true, "0 30 */6 * * *", 200, true, Duration.ofMinutes(1), Duration.ofMinutes(15));
    }

    public IngestionProperties(
            SchedulerProperties scheduler,
            HttpProperties http,
            SourcesProperties sources
    ) {
        this(scheduler, http, sources, null, null);
    }

    public record FreshnessProperties(
            Duration maxJobAge,
            boolean verifyUrlLivenessOnIngestion,
            Duration livenessConnectTimeout,
            Duration livenessReadTimeout
    ) {
        public FreshnessProperties {
            maxJobAge = (maxJobAge == null || maxJobAge.isNegative()) ? Duration.ofDays(30) : maxJobAge;
            livenessConnectTimeout = livenessConnectTimeout != null ? livenessConnectTimeout : Duration.ofSeconds(4);
            livenessReadTimeout = livenessReadTimeout != null ? livenessReadTimeout : Duration.ofSeconds(6);
        }

        public int maxJobAgeDays() {
            return (int) Math.max(1L, maxJobAge.toDays());
        }
    }

    public record ReconciliationProperties(
            boolean enabled,
            String cron,
            int batchSize,
            boolean checkLiveUrls,
            Duration lockAtLeastFor,
            Duration lockAtMostFor
    ) {
        public ReconciliationProperties {
            cron = (cron == null || cron.isBlank()) ? "0 30 */6 * * *" : cron;
            batchSize = batchSize > 0 ? Math.min(batchSize, 1000) : 200;
            lockAtLeastFor = lockAtLeastFor != null ? lockAtLeastFor : Duration.ofMinutes(1);
            lockAtMostFor = lockAtMostFor != null ? lockAtMostFor : Duration.ofMinutes(15);
        }
    }

    public record SchedulerProperties(
            boolean enabled,
            String cron,
            Duration lockAtLeastFor,
            Duration lockAtMostFor
    ) {
        public SchedulerProperties {
            cron = (cron == null || cron.isBlank()) ? "0 0 */4 * * *" : cron;
            lockAtLeastFor = lockAtLeastFor != null ? lockAtLeastFor : Duration.ofMinutes(1);
            lockAtMostFor = lockAtMostFor != null ? lockAtMostFor : Duration.ofMinutes(15);
        }
    }

    public record HttpProperties(
            Duration connectTimeout,
            Duration readTimeout
    ) {
        public HttpProperties {
            connectTimeout = connectTimeout != null ? connectTimeout : Duration.ofSeconds(5);
            readTimeout = readTimeout != null ? readTimeout : Duration.ofSeconds(15);
        }
    }

    public record SourcesProperties(
            GitHubBrProperties githubBr,
            AdzunaProperties adzuna,
            RemotiveProperties remotive,
            GreenhouseProperties greenhouse
    ) {
        public SourcesProperties {
            githubBr = githubBr != null ? githubBr : new GitHubBrProperties(
                    true,
                    "https://api.github.com",
                    "",
                    30,
                    List.of("backend-br/vagas", "frontendbr/vagas", "soujava/vagas-java")
            );
            adzuna = adzuna != null ? adzuna : new AdzunaProperties(
                    true,
                    "https://api.adzuna.com",
                    "",
                    "",
                    List.of("br", "us"),
                    "software engineer",
                    25
            );
            remotive = remotive != null ? remotive : new RemotiveProperties(
                    true,
                    "https://remotive.com",
                    "software-dev",
                    50
            );
            greenhouse = greenhouse != null ? greenhouse : new GreenhouseProperties(
                    true,
                    "https://boards-api.greenhouse.io",
                    List.of()
            );
        }
    }

    public record GitHubBrProperties(
            boolean enabled,
            String baseUrl,
            String token,
            int perPage,
            List<String> repositories
    ) {
        public GitHubBrProperties {
            baseUrl = (baseUrl == null || baseUrl.isBlank()) ? "https://api.github.com" : baseUrl.trim();
            token = token == null ? "" : token.trim();
            perPage = perPage > 0 ? Math.min(perPage, 100) : 30;
            repositories = repositories != null ? List.copyOf(repositories)
                    : List.of("backend-br/vagas", "frontendbr/vagas", "soujava/vagas-java");
        }
    }

    public record AdzunaProperties(
            boolean enabled,
            String baseUrl,
            String appId,
            String appKey,
            List<String> countries,
            String query,
            int resultsPerPage
    ) {
        public AdzunaProperties {
            baseUrl = (baseUrl == null || baseUrl.isBlank()) ? "https://api.adzuna.com" : baseUrl.trim();
            appId = appId == null ? "" : appId.trim();
            appKey = appKey == null ? "" : appKey.trim();
            countries = (countries == null || countries.isEmpty()) ? List.of("br", "us") : List.copyOf(countries);
            query = (query == null || query.isBlank()) ? "software engineer" : query.trim();
            resultsPerPage = resultsPerPage > 0 ? Math.min(resultsPerPage, 50) : 25;
        }

        public boolean hasCredentials() {
            return !appId.isBlank() && !appKey.isBlank();
        }
    }

    public record RemotiveProperties(
            boolean enabled,
            String baseUrl,
            String category,
            int limit
    ) {
        public RemotiveProperties {
            baseUrl = (baseUrl == null || baseUrl.isBlank()) ? "https://remotive.com" : baseUrl.trim();
            category = (category == null || category.isBlank()) ? "software-dev" : category.trim();
            limit = limit > 0 ? limit : 50;
        }
    }

    public record GreenhouseProperties(
            boolean enabled,
            String baseUrl,
            List<GreenhouseBoard> boards
    ) {
        public GreenhouseProperties {
            baseUrl = (baseUrl == null || baseUrl.isBlank()) ? "https://boards-api.greenhouse.io" : baseUrl.trim();
            boards = boards != null ? List.copyOf(boards) : List.of();
        }
    }

    public record GreenhouseBoard(
            String token,
            String company,
            JobMarket market
    ) {
        public GreenhouseBoard {
            token = token == null ? "" : token.trim();
            company = (company == null || company.isBlank()) ? token : company.trim();
            market = market != null ? market : JobMarket.INTERNATIONAL;
        }
    }
}
