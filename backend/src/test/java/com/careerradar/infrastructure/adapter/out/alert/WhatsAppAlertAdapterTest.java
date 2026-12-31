package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.ContractType;
import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.EnglishRequirement;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;
import com.careerradar.domain.model.vo.SalaryRange;
import com.careerradar.domain.model.vo.SeniorityLevel;
import com.careerradar.domain.model.vo.WorkModel;
import com.careerradar.infrastructure.config.AlertProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WhatsAppAlertAdapterTest {

    private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");

    @Test
    void shouldSendFormattedTextMessageToMetaWhatsAppCloudApi() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://graph.facebook.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.WhatsApp props = new AlertProperties.WhatsApp(
                "https://graph.facebook.com",
                "v21.0",
                "EAAG_TEST_TOKEN",
                "1029384756",
                "5511999999999",
                "",
                "pt_BR",
                Duration.ofSeconds(5),
                Duration.ofSeconds(10)
        );
        WhatsAppAlertAdapter adapter = new WhatsAppAlertAdapter(builder.build(), props);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.INTERNATIONAL, ContractType.CONTRACTOR_B2B, EnglishRequirement.B2);
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 91);

        server.expect(requestTo("https://graph.facebook.com/v21.0/1029384756/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer EAAG_TEST_TOKEN"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.messaging_product").value("whatsapp"))
                .andExpect(jsonPath("$.to").value("5511999999999"))
                .andExpect(jsonPath("$.type").value("text"))
                .andExpect(jsonPath("$.text.body", containsString("[INTL \uD83C\uDF0E]")))
                .andExpect(jsonPath("$.text.body", containsString("CloudScale")))
                .andExpect(jsonPath("$.text.body", containsString("91/100")))
                .andExpect(jsonPath("$.text.body", containsString("https://example.com/jobs/1")))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid.123\"}]}", MediaType.APPLICATION_JSON));

        adapter.sendHighMatchAlert(job, evaluation, profile);
        server.verify();
    }

    @Test
    void shouldSendTemplateMessageWhenTemplateNameIsConfigured() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://graph.facebook.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.WhatsApp props = new AlertProperties.WhatsApp(
                "https://graph.facebook.com",
                "v21.0",
                "EAAG_TEST_TOKEN",
                "1029384756",
                "5511999999999",
                "careerradar_high_match",
                "pt_BR",
                Duration.ofSeconds(5),
                Duration.ofSeconds(10)
        );
        WhatsAppAlertAdapter adapter = new WhatsAppAlertAdapter(builder.build(), props);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, ContractType.CLT, EnglishRequirement.NONE_PT_BR);
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 88);

        server.expect(requestTo("https://graph.facebook.com/v21.0/1029384756/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer EAAG_TEST_TOKEN"))
                .andExpect(jsonPath("$.type").value("template"))
                .andExpect(jsonPath("$.template.name").value("careerradar_high_match"))
                .andExpect(jsonPath("$.template.language.code").value("pt_BR"))
                .andExpect(jsonPath("$.template.components[0].type").value("body"))
                .andExpect(jsonPath("$.template.components[0].parameters[0].text").value("[BR \uD83C\uDDE7\uD83C\uDDF7]"))
                .andExpect(jsonPath("$.template.components[0].parameters[1].text").value("CloudScale"))
                .andExpect(jsonPath("$.template.components[0].parameters[3].text").value("88/100"))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid.456\"}]}", MediaType.APPLICATION_JSON));

        adapter.sendHighMatchAlert(job, evaluation, profile);
        server.verify();
    }

    @Test
    void shouldThrowRetryableAlertDeliveryExceptionOnRateLimitOrServerError() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://graph.facebook.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.WhatsApp props = new AlertProperties.WhatsApp(
                "https://graph.facebook.com", "v21.0", "TOKEN", "1029384756", "5511999999999",
                "", "pt_BR", Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        WhatsAppAlertAdapter adapter = new WhatsAppAlertAdapter(builder.build(), props);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, ContractType.CLT, EnglishRequirement.NONE_PT_BR);
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 85);

        server.expect(requestTo("https://graph.facebook.com/v21.0/1029384756/messages"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> adapter.sendHighMatchAlert(job, evaluation, profile))
                .isInstanceOf(AlertDeliveryException.class);
    }

    @Test
    void shouldThrowNonRetryableIllegalStateExceptionOnClientBadRequest() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://graph.facebook.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.WhatsApp props = new AlertProperties.WhatsApp(
                "https://graph.facebook.com", "v21.0", "BAD_TOKEN", "1029384756", "5511999999999",
                "", "pt_BR", Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        WhatsAppAlertAdapter adapter = new WhatsAppAlertAdapter(builder.build(), props);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, ContractType.CLT, EnglishRequirement.NONE_PT_BR);
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 85);

        server.expect(requestTo("https://graph.facebook.com/v21.0/1029384756/messages"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> adapter.sendHighMatchAlert(job, evaluation, profile))
                .isInstanceOf(IllegalStateException.class);
    }

    private static CandidateProfile sampleProfile() {
        return CandidateProfile.create(
                "sub-1", "Felipe", "felipe@careerradar.dev", "Engineer",
                SeniorityLevel.SENIOR, 6, "SP", Set.of("java"),
                Set.of(JobMarket.NATIONAL_BR, JobMarket.INTERNATIONAL),
                Set.of(ContractType.CLT, ContractType.CONTRACTOR_B2B),
                Set.of(WorkModel.REMOTE), EnglishRequirement.B2,
                null, null, 75, NOW
        );
    }

    private static JobPosting sampleJob(JobMarket market, ContractType contractType, EnglishRequirement english) {
        return JobPosting.ingest(
                JobFingerprint.generate("remotive", "CloudScale", "Senior Java Engineer", "1"),
                "remotive", "1", "Senior Java Engineer", "CloudScale", "Remote",
                "Java 21 Spring Boot", "https://example.com/jobs/1",
                market, WorkModel.REMOTE, contractType, english, SeniorityLevel.SENIOR,
                SalaryRange.of(new BigDecimal("6000"), new BigDecimal("8000"), Currency.USD),
                Set.of("java"), NOW, NOW
        );
    }

    private static MatchEvaluation sampleEvaluation(JobPosting job, CandidateProfile profile, int score) {
        return MatchEvaluation.create(
                job.getId(), profile.getId(),
                MatchScore.of(score), MatchScore.of(90), MatchScore.of(85), MatchScore.of(88), MatchScore.of(95),
                List.of("java"), List.of(), List.of(), List.of(), "Summary", "gemini-helium", NOW
        );
    }
}
