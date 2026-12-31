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
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailAlertAdapterTest {

    private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");

    @Mock
    private JavaMailSender mailSender;

    @Test
    void shouldSendMultipartHtmlAndPlainTextEmailToCandidateProfileEmail() throws Exception {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        AlertProperties.Email emailProps = new AlertProperties.Email(
                "smtp.example.com", 587, "user", "pass", true, true,
                "alerts@careerradar.dev", "", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        EmailAlertAdapter adapter = new EmailAlertAdapter(mailSender, emailProps);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, "https://example.com/jobs/42");
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 89);

        adapter.sendHighMatchAlert(job, evaluation, profile);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());

        MimeMessage sent = captor.getValue();
        assertThat(sent.getFrom()[0].toString()).isEqualTo("alerts@careerradar.dev");
        assertThat(sent.getAllRecipients()[0].toString()).isEqualTo("felipe@careerradar.dev");
        assertThat(sent.getSubject())
                .contains("[CareerRadar]")
                .contains("[BR \uD83C\uDDE7\uD83C\uDDF7]")
                .contains("89/100")
                .contains("Nubank");

        ByteArrayOutputStream rawOut = new ByteArrayOutputStream();
        sent.writeTo(rawOut);
        String unwrappedMime = rawOut.toString(StandardCharsets.UTF_8).replaceAll("=\\r?\\n", "");
        assertThat(unwrappedMime)
                .contains("Content-Type: text/plain")
                .contains("Content-Type: text/html")
                .contains("Senior Java Engineer")
                .contains("Matched Skills")
                .contains("Missing Skills")
                .contains("https://example.com/jobs/42");
    }

    @Test
    void shouldUseToOverrideWhenConfiguredAndEscapeHtmlInBody() throws Exception {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        AlertProperties.Email emailProps = new AlertProperties.Email(
                "smtp.example.com", 587, "", "", false, false,
                "alerts@careerradar.dev", "override@careerradar.dev", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        EmailAlertAdapter adapter = new EmailAlertAdapter(mailSender, emailProps);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.INTERNATIONAL, "javascript:alert(1)");
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 92);

        adapter.sendHighMatchAlert(job, evaluation, profile);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        assertThat(captor.getValue().getAllRecipients()[0].toString()).isEqualTo("override@careerradar.dev");

        String html = HighMatchAlertMessageFormatter.formatHtml(job, evaluation);
        assertThat(html).doesNotContain("href=\"javascript:");
        assertThat(html).contains("&lt;script&gt;");
    }

    @Test
    void shouldThrowRetryableAlertDeliveryExceptionOnTransientMailSendFailure() {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailSendException("SMTP timeout")).when(mailSender).send(any(MimeMessage.class));

        AlertProperties.Email emailProps = new AlertProperties.Email(
                "smtp.example.com", 587, "user", "pass", true, true,
                "alerts@careerradar.dev", "", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        EmailAlertAdapter adapter = new EmailAlertAdapter(mailSender, emailProps);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, "https://example.com/jobs/1");
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 85);

        assertThatThrownBy(() -> adapter.sendHighMatchAlert(job, evaluation, profile))
                .isInstanceOf(AlertDeliveryException.class);
    }

    @Test
    void shouldThrowNonRetryableIllegalStateExceptionOnMailAuthenticationFailure() {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailAuthenticationException("Invalid SMTP credentials"))
                .when(mailSender).send(any(MimeMessage.class));

        AlertProperties.Email emailProps = new AlertProperties.Email(
                "smtp.example.com", 587, "user", "wrong", true, true,
                "alerts@careerradar.dev", "", "[CareerRadar]",
                Duration.ofSeconds(5), Duration.ofSeconds(10)
        );
        EmailAlertAdapter adapter = new EmailAlertAdapter(mailSender, emailProps);

        CandidateProfile profile = sampleProfile();
        JobPosting job = sampleJob(JobMarket.NATIONAL_BR, "https://example.com/jobs/1");
        MatchEvaluation evaluation = sampleEvaluation(job, profile, 85);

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

    private static JobPosting sampleJob(JobMarket market, String url) {
        return JobPosting.ingest(
                JobFingerprint.generate("greenhouse", "Nubank", "Senior Java Engineer", "42"),
                "greenhouse", "42", "Senior Java Engineer", "Nubank", "Remote",
                "Java 21 Spring Boot", url,
                market, WorkModel.REMOTE, ContractType.CLT, EnglishRequirement.NONE_PT_BR, SeniorityLevel.SENIOR,
                SalaryRange.of(new BigDecimal("16000"), new BigDecimal("20000"), Currency.BRL),
                Set.of("java"), NOW, NOW
        );
    }

    private static MatchEvaluation sampleEvaluation(JobPosting job, CandidateProfile profile, int score) {
        return MatchEvaluation.create(
                job.getId(), profile.getId(),
                MatchScore.of(score), MatchScore.of(90), MatchScore.of(85), MatchScore.of(88), MatchScore.of(95),
                List.of("java"), List.of("kafka"), List.of("<script>alert(1)</script>"), List.of("Destacar Spring Boot"),
                "Excelente aderência", "gemini-helium", NOW
        );
    }
}
