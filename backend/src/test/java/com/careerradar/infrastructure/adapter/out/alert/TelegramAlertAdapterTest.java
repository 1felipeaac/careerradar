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
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.infrastructure.config.AlertConfig;
import com.careerradar.infrastructure.config.AlertProperties;
import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TelegramAlertAdapterTest {

    private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");

    @Test
    void shouldSendFormattedInternationalAlertToTelegramBotApi() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.telegram.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.Telegram telegramProps = new AlertProperties.Telegram(
                "https://api.telegram.org",
                "12345:TEST_TOKEN",
                "-100999888",
                Duration.ofSeconds(5),
                Duration.ofSeconds(10)
        );
        TelegramAlertAdapter adapter = new TelegramAlertAdapter(builder.build(), telegramProps);

        CandidateProfile profile = sampleProfile();
        JobPosting intlJob = sampleJob(JobMarket.INTERNATIONAL, ContractType.CONTRACTOR_B2B, EnglishRequirement.B2);
        MatchEvaluation evaluation = sampleEvaluation(intlJob, profile, 91);

        server.expect(requestTo("https://api.telegram.org/bot12345:TEST_TOKEN/sendMessage"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.chat_id").value("-100999888"))
                .andExpect(jsonPath("$.text", containsString("[INTL \uD83C\uDF0E]")))
                .andExpect(jsonPath("$.text", containsString("CloudScale")))
                .andExpect(jsonPath("$.text", containsString("Senior Java Engineer")))
                .andExpect(jsonPath("$.text", containsString("91/100")))
                .andExpect(jsonPath("$.text", containsString("CONTRACTOR_B2B | REMOTE")))
                .andExpect(jsonPath("$.text", containsString("English: B2")))
                .andExpect(jsonPath("$.text", containsString("https://example.com/jobs/1")))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        adapter.sendHighMatchAlert(intlJob, evaluation, profile);
        server.verify();
    }

    @Test
    void shouldFormatBrBadgeCorrectly() {
        CandidateProfile profile = sampleProfile();
        JobPosting brJob = sampleJob(JobMarket.NATIONAL_BR, ContractType.CLT, EnglishRequirement.NONE_PT_BR);
        MatchEvaluation evaluation = sampleEvaluation(brJob, profile, 84);

        String formatted = HighMatchAlertMessageFormatter.format(brJob, evaluation);

        assertThat(formatted)
                .contains("[BR \uD83C\uDDE7\uD83C\uDDF7]")
                .contains("CloudScale")
                .contains("Senior Java Engineer")
                .contains("Score: 84/100")
                .contains("CLT | REMOTE")
                .contains("English: NONE_PT_BR")
                .contains("https://example.com/jobs/1");
    }

    @Test
    void shouldThrowRetryableAlertDeliveryExceptionOnTelegramServerError() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.telegram.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertProperties.Telegram telegramProps = new AlertProperties.Telegram(
                "https://api.telegram.org",
                "12345:TEST_TOKEN",
                "-100999888",
                Duration.ofSeconds(5),
                Duration.ofSeconds(10)
        );
        TelegramAlertAdapter adapter = new TelegramAlertAdapter(builder.build(), telegramProps);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, ContractType.CLT, EnglishRequirement.NONE_PT_BR);
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 85);

        server.expect(requestTo("https://api.telegram.org/bot12345:TEST_TOKEN/sendMessage"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> adapter.sendHighMatchAlert(job, evaluation, profile))
                .isInstanceOf(AlertDeliveryException.class);
    }

    @Test
    void shouldSelectConfiguredProviderOrFallbackToLoggingAdapter() {
        AlertConfig config = new AlertConfig();
        AlertProperties.Consumer consumer = new AlertProperties.Consumer(true, new AlertProperties.Retry(3, 100, 2.0, 1000));
        AlertProperties.Email unconfiguredEmail = new AlertProperties.Email(
                "", 587, "", "", true, true, "no-reply@careerradar.local", "", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        AlertProperties.Email configuredEmail = new AlertProperties.Email(
                "smtp.example.com", 587, "user", "pass", true, true, "alerts@careerradar.dev", "", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        AlertProperties.WhatsApp unconfiguredWhatsApp = new AlertProperties.WhatsApp(
                "https://graph.facebook.com", "v21.0", "", "", "", "", "pt_BR",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        AlertProperties.WhatsApp configuredWhatsApp = new AlertProperties.WhatsApp(
                "https://graph.facebook.com", "v21.0", "wa-token", "123456789", "5511999999999", "", "pt_BR",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        AlertProperties.Telegram unconfiguredTelegram = new AlertProperties.Telegram(
                "https://api.telegram.org", "", "", Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        AlertProperties.Telegram configuredTelegram = new AlertProperties.Telegram(
                "https://api.telegram.org", "bot-token", "chat-id", Duration.ofSeconds(5), Duration.ofSeconds(10)
        );

        // Default (null provider -> EMAIL): falls back to logging when SMTP host missing
        AlertNotificationPort defaultUnconfigured = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(null, consumer, unconfiguredEmail, configuredWhatsApp, configuredTelegram)
        );
        assertThat(defaultUnconfigured).isInstanceOf(LoggingAlertAdapter.class);

        // Default (null or EMAIL) with SMTP configured -> EmailAlertAdapter
        AlertNotificationPort emailPort = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.EMAIL, consumer, configuredEmail, unconfiguredWhatsApp, unconfiguredTelegram)
        );
        assertThat(emailPort).isInstanceOf(EmailAlertAdapter.class);

        // WHATSAPP selected -> WhatsAppAlertAdapter (or logging fallback when missing creds)
        AlertNotificationPort whatsAppPort = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.WHATSAPP, consumer, configuredEmail, configuredWhatsApp, configuredTelegram)
        );
        assertThat(whatsAppPort).isInstanceOf(WhatsAppAlertAdapter.class);

        AlertNotificationPort whatsAppFallback = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.WHATSAPP, consumer, configuredEmail, unconfiguredWhatsApp, configuredTelegram)
        );
        assertThat(whatsAppFallback).isInstanceOf(LoggingAlertAdapter.class);

        // TELEGRAM selected -> TelegramAlertAdapter (or logging fallback when missing creds)
        AlertNotificationPort telegramPort = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.TELEGRAM, consumer, configuredEmail, configuredWhatsApp, configuredTelegram)
        );
        assertThat(telegramPort).isInstanceOf(TelegramAlertAdapter.class);

        AlertNotificationPort telegramFallback = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.TELEGRAM, consumer, configuredEmail, configuredWhatsApp, unconfiguredTelegram)
        );
        assertThat(telegramFallback).isInstanceOf(LoggingAlertAdapter.class);

        // LOG explicitly selected -> LoggingAlertAdapter even when providers are configured
        AlertNotificationPort logPort = config.alertNotificationPort(
                RestClient.builder(),
                new AlertProperties(AlertProperties.AlertProvider.LOG, consumer, configuredEmail, configuredWhatsApp, configuredTelegram)
        );
        assertThat(logPort).isInstanceOf(LoggingAlertAdapter.class);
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
