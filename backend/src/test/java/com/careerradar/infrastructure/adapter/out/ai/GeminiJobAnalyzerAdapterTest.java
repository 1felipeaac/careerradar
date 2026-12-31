package com.careerradar.infrastructure.adapter.out.ai;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.domain.port.out.AiJobAnalysisResult;
import com.careerradar.infrastructure.config.GeminiProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiJobAnalyzerAdapterTest {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com";

    private ObjectMapper objectMapper;
    private MockRestServiceServer mockServer;
    private GeminiJobAnalyzerAdapter adapter;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        mockServer = MockRestServiceServer.bindTo(builder).build();

        GeminiProperties properties = new GeminiProperties(
                BASE_URL,
                "test-gemini-key",
                "gemini-helium",
                Duration.ofSeconds(5),
                Duration.ofSeconds(15),
                0.1,
                2048
        );
        adapter = new GeminiJobAnalyzerAdapter(builder.build(), properties, objectMapper);
    }

    @Test
    void shouldCallGeminiInteractionsApiWithGeminiHeliumAndParseNationalBrStructuredOutput() throws Exception {
        String structuredPayloadJson = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("market", "NATIONAL_BR"),
                Map.entry("workModel", "REMOTE"),
                Map.entry("contractType", "CLT"),
                Map.entry("requiredEnglishLevel", "TECHNICAL_READING"),
                Map.entry("salaryMin", new BigDecimal("14000.00")),
                Map.entry("salaryMax", new BigDecimal("18500.00")),
                Map.entry("salaryCurrency", "BRL"),
                Map.entry("stackScore", 92),
                Map.entry("seniorityDomainScore", 86),
                Map.entry("eligibilitySalaryScore", 90),
                Map.entry("matchedSkills", java.util.List.of("java", "spring boot", "postgresql", "rabbitmq")),
                Map.entry("missingSkills", java.util.List.of("kubernetes")),
                Map.entry("redFlags", java.util.List.of("Plantão de sobreaviso mensal mencionado na vaga")),
                Map.entry("tailoringSuggestions", java.util.List.of(
                        "Destacar experiência com microsserviços Java 21 + RabbitMQ no topo do CV"
                )),
                Map.entry("summary", "Excelente aderência técnica para backend Java/Spring Boot no mercado BR.")
        ));

        String interactionResponse = objectMapper.writeValueAsString(Map.of(
                "id", "int_br_001",
                "model", "gemini-helium",
                "status", "completed",
                "steps", java.util.List.of(
                        Map.of(
                                "type", "model_output",
                                "content", java.util.List.of(
                                        Map.of("type", "text", "text", structuredPayloadJson)
                                )
                        )
                )
        ));

        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andExpect(jsonPath("$.model").value("gemini-helium"))
                .andExpect(jsonPath("$.store").value(false))
                .andExpect(jsonPath("$.response_format.type").value("text"))
                .andExpect(jsonPath("$.response_format.mime_type").value("application/json"))
                .andExpect(jsonPath("$.response_format.schema.type").value("object"))
                .andExpect(jsonPath("$.response_format.schema.properties.tailoringSuggestions.type").value("array"))
                .andExpect(jsonPath("$.system_instruction").value(org.hamcrest.Matchers.containsString("PT-BR")))
                .andRespond(withSuccess(interactionResponse, MediaType.APPLICATION_JSON));

        AiJobAnalysisResult result = adapter.analyze(sampleJob(JobMarket.NATIONAL_BR), sampleCandidate());

        mockServer.verify();
        assertThat(result.market()).isEqualTo(JobMarket.NATIONAL_BR);
        assertThat(result.workModel()).isEqualTo(WorkModel.REMOTE);
        assertThat(result.contractType()).isEqualTo(ContractType.CLT);
        assertThat(result.requiredEnglishLevel()).isEqualTo(EnglishRequirement.TECHNICAL_READING);
        assertThat(result.salaryRange()).isNotNull();
        assertThat(result.salaryRange().min()).isEqualByComparingTo("14000.00");
        assertThat(result.salaryRange().max()).isEqualByComparingTo("18500.00");
        assertThat(result.salaryRange().currency()).isEqualTo(Currency.BRL);
        assertThat(result.stackScore().value()).isEqualTo(92);
        assertThat(result.seniorityDomainScore().value()).isEqualTo(86);
        assertThat(result.eligibilitySalaryScore().value()).isEqualTo(90);
        assertThat(result.matchedSkills()).containsExactly("java", "spring boot", "postgresql", "rabbitmq");
        assertThat(result.missingSkills()).containsExactly("kubernetes");
        assertThat(result.redFlags()).containsExactly("Plantão de sobreaviso mensal mencionado na vaga");
        assertThat(result.tailoringSuggestions()).hasSize(1);
        assertThat(result.modelUsed()).isEqualTo("gemini-helium");
    }

    @Test
    void shouldParseInternationalStructuredOutputWithEnglishSuggestionsAndUsdSalary() throws Exception {
        String structuredPayloadJson = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("market", "INTERNATIONAL"),
                Map.entry("workModel", "REMOTE"),
                Map.entry("contractType", "CONTRACTOR_B2B"),
                Map.entry("requiredEnglishLevel", "B2"),
                Map.entry("salaryMin", new BigDecimal("6500")),
                Map.entry("salaryMax", new BigDecimal("8500")),
                Map.entry("salaryCurrency", "USD"),
                Map.entry("stackScore", 88),
                Map.entry("seniorityDomainScore", 84),
                Map.entry("eligibilitySalaryScore", 90),
                Map.entry("englishViabilityScore", 95),
                Map.entry("matchedSkills", java.util.List.of("java", "spring boot", "aws", "docker")),
                Map.entry("missingSkills", java.util.List.of("kafka")),
                Map.entry("redFlags", java.util.List.of()),
                Map.entry("tailoringSuggestions", java.util.List.of(
                        "Highlight distributed systems architecture and async messaging experience in English."
                )),
                Map.entry("summary", "Strong LATAM contractor fit with B2 English and solid Java/AWS stack.")
        ));

        String interactionResponse = objectMapper.writeValueAsString(Map.of(
                "id", "int_intl_001",
                "model", "gemini-helium",
                "status", "completed",
                "steps", java.util.List.of(
                        Map.of(
                                "type", "model_output",
                                "content", java.util.List.of(
                                        Map.of("type", "text", "text", structuredPayloadJson)
                                )
                        )
                )
        ));

        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.system_instruction").value(org.hamcrest.Matchers.containsString("English (EN)")))
                .andRespond(withSuccess(interactionResponse, MediaType.APPLICATION_JSON));

        AiJobAnalysisResult result = adapter.analyze(sampleJob(JobMarket.INTERNATIONAL), sampleCandidate());

        mockServer.verify();
        assertThat(result.market()).isEqualTo(JobMarket.INTERNATIONAL);
        assertThat(result.contractType()).isEqualTo(ContractType.CONTRACTOR_B2B);
        assertThat(result.requiredEnglishLevel()).isEqualTo(EnglishRequirement.B2);
        assertThat(result.salaryRange().currency()).isEqualTo(Currency.USD);
        assertThat(result.englishViabilityScore().value()).isEqualTo(95);
        assertThat(result.tailoringSuggestions().getFirst()).contains("English");
    }

    @Test
    void shouldThrowAiTransientExceptionOnServerErrorAndRateLimit() {
        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> adapter.analyze(sampleJob(JobMarket.NATIONAL_BR), sampleCandidate()))
                .isInstanceOf(AiTransientException.class)
                .hasMessageContaining("503");

        mockServer.reset();
        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> adapter.analyze(sampleJob(JobMarket.NATIONAL_BR), sampleCandidate()))
                .isInstanceOf(AiTransientException.class)
                .hasMessageContaining("429");
    }

    @Test
    void shouldThrowAiNonRetryableExceptionOnUnauthorizedOrMissingApiKey() {
        mockServer.expect(requestTo(BASE_URL + "/v1/interactions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> adapter.analyze(sampleJob(JobMarket.NATIONAL_BR), sampleCandidate()))
                .isInstanceOf(AiNonRetryableException.class)
                .hasMessageContaining("401");

        GeminiProperties blankKeyProps = new GeminiProperties(
                BASE_URL, "", "gemini-helium", Duration.ofSeconds(5), Duration.ofSeconds(15), 0.1, 2048
        );
        GeminiJobAnalyzerAdapter noKeyAdapter = new GeminiJobAnalyzerAdapter(
                RestClient.builder().baseUrl(BASE_URL).build(),
                blankKeyProps,
                objectMapper
        );
        assertThatThrownBy(() -> noKeyAdapter.analyze(sampleJob(JobMarket.NATIONAL_BR), sampleCandidate()))
                .isInstanceOf(AiNonRetryableException.class)
                .hasMessageContaining("API key");
    }

    @Test
    void shouldRejectLegacyDeprecatedGeminiModels() {
        assertThatThrownBy(() -> new GeminiProperties(
                BASE_URL, "key", "gemini-2.5-flash", Duration.ofSeconds(5), Duration.ofSeconds(15), 0.1, 2048
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Legacy deprecated Gemini model");

        assertThatThrownBy(() -> new GeminiProperties(
                BASE_URL, "key", "gemini-1.5-pro", Duration.ofSeconds(5), Duration.ofSeconds(15), 0.1, 2048
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private JobPosting sampleJob(JobMarket market) {
        return JobPosting.ingest(
                JobFingerprint.generate("github-br", "FinTech", "Senior Java Engineer", "job-1"),
                "github-br",
                "job-1",
                "Senior Java Engineer",
                "FinTech",
                market == JobMarket.NATIONAL_BR ? "Remoto - Brasil" : "Remote - LATAM",
                "Java 21, Spring Boot, PostgreSQL, RabbitMQ, AWS, Docker",
                "https://example.com/jobs/1",
                market,
                WorkModel.REMOTE,
                market == JobMarket.NATIONAL_BR ? ContractType.CLT : ContractType.CONTRACTOR_B2B,
                market == JobMarket.NATIONAL_BR ? EnglishRequirement.NONE_PT_BR : EnglishRequirement.B2,
                SeniorityLevel.SENIOR,
                null,
                Set.of("java", "spring boot"),
                Instant.parse("2026-03-15T10:00:00Z"),
                Instant.parse("2026-03-15T11:00:00Z")
        );
    }

    private CandidateProfile sampleCandidate() {
        return CandidateProfile.create(
                "sub-test",
                "Felipe Silva",
                "felipe@careerradar.dev",
                "Senior Java & TypeScript Engineer",
                SeniorityLevel.SENIOR,
                6,
                "São Paulo, SP",
                Set.of("java", "spring boot", "postgresql", "rabbitmq", "aws", "docker"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.PJ, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE, WorkModel.HYBRID),
                EnglishRequirement.B2,
                new BigDecimal("14000.00"),
                new BigDecimal("6000.00"),
                75,
                Instant.parse("2026-03-01T10:00:00Z")
        );
    }
}
