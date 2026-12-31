package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.infrastructure.config.AlertProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

/**
 * Sends high-match alerts via SMTP email (multipart plain text + HTML).
 * Defaults to the candidate profile email unless careerradar.alerts.email.to-override is set.
 */
public class EmailAlertAdapter implements AlertNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(EmailAlertAdapter.class);

    private final JavaMailSender mailSender;
    private final AlertProperties.Email properties;

    public EmailAlertAdapter(JavaMailSender mailSender, AlertProperties.Email properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void sendHighMatchAlert(JobPosting jobPosting, MatchEvaluation evaluation, CandidateProfile profile) {
        String recipient = resolveRecipient(profile);
        String subject = HighMatchAlertMessageFormatter.formatSubject(properties.subjectPrefix(), jobPosting, evaluation);
        String plainText = HighMatchAlertMessageFormatter.format(jobPosting, evaluation);
        String htmlBody = HighMatchAlertMessageFormatter.formatHtml(jobPosting, evaluation);

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.from().trim());
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(plainText, htmlBody);

            mailSender.send(mimeMessage);

            log.info("Email high-match alert sent to {} for job {} (score={}, candidate={})",
                    recipient, jobPosting.getId(), evaluation.getTotalScore().value(), profile.getId());
        } catch (MailAuthenticationException | MailParseException | MessagingException ex) {
            throw new IllegalStateException("Non-retryable Email/SMTP error: " + ex.getMessage(), ex);
        } catch (MailException ex) {
            throw new AlertDeliveryException("Transient SMTP error delivering email alert: " + ex.getMessage(), ex);
        }
    }

    private String resolveRecipient(CandidateProfile profile) {
        if (properties.toOverride() != null && !properties.toOverride().isBlank()) {
            return properties.toOverride().trim();
        }
        if (profile != null && profile.getEmail() != null && !profile.getEmail().isBlank()) {
            return profile.getEmail().trim();
        }
        throw new IllegalStateException("No recipient email address available for high-match alert");
    }
}
