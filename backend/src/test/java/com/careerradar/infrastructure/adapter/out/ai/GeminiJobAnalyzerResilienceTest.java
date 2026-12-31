package com.careerradar.infrastructure.adapter.out.ai;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.domain.port.out.AiJobAnalyzerPort;
import com.careerradar.infrastructure.config.GeminiProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.ratelimiter.autoconfigure.RateLimiterAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest(classes = {
        AopAutoConfiguration.class,
        JacksonAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class,
        RetryAutoConfiguration.class,
        RateLimiterAutoConfiguration.class,
        GeminiJobAnalyzerResilienceTest.TestConfig.class,
        GeminiJobAnalyzerAdapter.class
})
@TestPropertySource(properties = {
        "resilience4j.retry.retry-aspect-order=1",
        "resilience4j.retry.instances.geminiJobAnalyzer.max-attempts=3",
        "resilience4j.retry.instances.geminiJobAnalyzer.wait-duration=10ms",
        "resilience4j.retry.instances.geminiJobAnalyzer.retry-exceptions[0]=com.careerradar.infrastructure.adapter.out.ai.AiTransientException",
        "resilience4j.retry.instances.geminiJobAnalyzer.ignore-exceptions[0]=com.careerradar.infrastructure.adapter.out.ai.AiNonRetryableException",
        "resilience4j.retry.instances.geminiJobAnalyzer.ignore-exceptions[1]=io.github.resilience4j.circuitbreaker.CallNotPermittedException",
        "resilience4j.circuitbreaker.circuit-breaker-aspect-order=2",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.sliding-window-type=COUNT_BASED",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.sliding-window-size=4",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.minimum-number-of-calls=4",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.failure-rate-threshold=50",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.wait-duration-in-open-state=30s",
        "resilience4j.circuitbreaker.instances.geminiJobAnalyzer.record-exceptions[0]=com.careerradar.infrastructure.adapter.out.ai.AiTransientException",
        "resilience4j.ratelimiter.rate-limiter-aspect-order=3",
        "resilience4j.ratelimiter.instances.geminiJobAnalyzer.limit-for-period=50",
        "resilience4j.ratelimiter.instances.geminiJobAnalyzer.limit-refresh-period=1s",
        "resilience4j.ratelimiter.instances.geminiJobAnalyzer.timeout-duration=1s"
})
class GeminiJobAnalyzerResilienceTest {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com";

    @Autowired
    private AiJobAnalyzerPort aiJobAnalyzerPort;

    @Autowired
    private MockRestServiceServer mockServer;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockServer.reset();
        circuitBreakerRegistry.circuitBreaker("geminiJobAnalyzer").reset();
    }

    @Test
    void shouldRetryTransientFailuresAndRecoverOnThirdAttempt() throws Exception {
        String validJson = objectMapper.writeValueAsString(Map.of(
                "id", "int_retry_ok",
                "model", "gemini-helium",
                "status", "completed",
                "steps", List.of(Map.of(
                        "type", "model_output",
                        "content", List.of(Map.of(
                                "type", "text",
                                "text", objectMapper.writeValueAsString(Map.ofEntries(
                                        Map.entry("market", "NATIONAL_BR"),
                                        Map.entry("workModel", "REMOTE"),
                                        Map.entry("contractType", "CLT"),
                                        Map.entry("requiredEnglishLevel", "NONE_PT_BR"),
                                        Map.entry("stackScore", 85),
                                        Map.entry("seniorityDomainScore", 80),
                                        Map.entry("eligibilitySalaryScore", 85),
                                        Map.entry("matchedSkills", List.of("java", "spring boot")),
                                        Map.entry("missingSkills", List.of()),
                                        Map.entry("redFlags", List.of()),
                                        Map.entry("tailoringSuggestions", List.of("Destacar Java 21")),
                                        Map.entry("summary", "Bom match.")
                                ))
                        ))
                ))
        ));

        mockServer.expect(times(2), requestTo(BASE_URL + "/v1/interactions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(validJson, MediaType.APPLICATION_JSON));

        AiJobAnalysisResult result = aiJobAnalyzerPort.analyze(sampleJob(), sampleCandidate());

        mockServer.verify();
        assertThat(result.stackScore().value()).isEqualTo(85);
        assertThat(circuitBreakerRegistry.circuitBreaker("geminiJobAnalyzer").getState())
                .isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void shouldOpenCircuitBreakerAfterRepeatedTransientFailuresAndShortCircuitFurtherCalls() {
        // 4 failed HTTP calls satisfy minimum-number-of-calls=4 with 100% failure rate -> CB trips OPEN.
        // Call 1 triggers 3 attempts (Retry max-attempts=3) -> 3 failures recorded in CB.
        // Call 2 attempt 1 triggers 4th failure -> CB trips OPEN -> Retry ignores CallNotPermittedException!
        mockServer.expect(times(4), requestTo(BASE_URL + "/v1/interactions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> aiJobAnalyzerPort.analyze(sampleJob(), sampleCandidate()))
                .isInstanceOf(AiTransientException.class);

        assertThatThrownBy(() -> aiJobAnalyzerPort.analyze(sampleJob(), sampleCandidate()))
                .isInstanceOf(CallNotPermittedException.class);

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("geminiJobAnalyzer");
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        // Next call must fail fast with CallNotPermittedException without issuing any HTTP request
        assertThatThrownBy(() -> aiJobAnalyzerPort.analyze(sampleJob(), sampleCandidate()))
                .isInstanceOf(CallNotPermittedException.class);

        mockServer.verify();
    }

    private JobPosting sampleJob() {
        return JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech", "Java Engineer", "job-cb"),
                "github-br",
                "job-cb",
                "Java Engineer",
                "FinTech",
                "Remoto",
                "Java 21 and Spring Boot",
                "https://example.com/jobs/cb",
                JobMarket.NATIONAL_BR,
                WorkModel.REMOTE,
                ContractType.CLT,
                EnglishRequirement.NONE_PT_BR,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot"),
                Instant.now(),
                Instant.now()
        );
    }

    private CandidateProfile sampleCandidate() {
        return CandidateProfile.create(
                "sub-cb",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java Engineer",
                SeniorityLevel.SENIOR,
                6,
                "São Paulo, SP",
                Set.of("java", "spring boot"),
                Set.of(JobMarket.NATIONAL_BR),
                Set.of(ContractType.CLT),
                Set.of(WorkModel.REMOTE),
                EnglishRequirement.B2,
                new BigDecimal("14000.00"),
                null,
                75,
                Instant.now()
        );
    }

    @Configuration
    static class TestConfig {

        @Bean
        RestClient.Builder geminiRestClientBuilder() {
            return RestClient.builder().baseUrl(BASE_URL);
        }

        @Bean
        MockRestServiceServer mockRestServiceServer(RestClient.Builder geminiRestClientBuilder) {
            return MockRestServiceServer.bindTo(geminiRestClientBuilder).build();
        }

        @Bean("geminiRestClient")
        RestClient geminiRestClient(RestClient.Builder geminiRestClientBuilder, MockRestServiceServer ignored) {
            return geminiRestClientBuilder.build();
        }

        @Bean
        GeminiProperties geminiProperties() {
            return new GeminiProperties(
                    BASE_URL,
                    "test-gemini-key",
                    "gemini-helium",
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(15),
                    0.1,
                    2048
            );
        }
    }
}
