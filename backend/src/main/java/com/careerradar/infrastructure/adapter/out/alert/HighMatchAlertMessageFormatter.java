package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.SalaryRange;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.Locale;

/**
 * Formats high-match alerts consistently across Email (plain text + HTML),
 * WhatsApp, Telegram, and dev Logging fallback.
 */
public final class HighMatchAlertMessageFormatter {

    private HighMatchAlertMessageFormatter() {
    }

    public static String marketBadge(JobMarket market) {
        return market == JobMarket.NATIONAL_BR
                ? "[BR \uD83C\uDDE7\uD83C\uDDF7]"
                : "[INTL \uD83C\uDF0E]";
    }

    public static String formatSubject(String subjectPrefix, JobPosting jobPosting, MatchEvaluation evaluation) {
        String prefix = (subjectPrefix == null || subjectPrefix.isBlank()) ? "[CareerRadar]" : subjectPrefix.trim();
        return "%s %s %d/100 — %s: %s".formatted(
                prefix,
                marketBadge(jobPosting.getMarket()),
                evaluation.getTotalScore().value(),
                jobPosting.getCompany(),
                jobPosting.getTitle()
        );
    }

    public static String format(JobPosting jobPosting, MatchEvaluation evaluation) {
        String badge = marketBadge(jobPosting.getMarket());

        StringBuilder sb = new StringBuilder();
        sb.append(badge)
                .append(' ')
                .append(jobPosting.getCompany())
                .append(" — ")
                .append(jobPosting.getTitle())
                .append('\n');
        sb.append("Score: ").append(evaluation.getTotalScore().value()).append("/100\n");
        sb.append("Regime: ")
                .append(jobPosting.getContractType().name())
                .append(" | ")
                .append(jobPosting.getWorkModel().name())
                .append('\n');
        sb.append("English: ").append(jobPosting.getEnglishRequirement().name()).append('\n');

        SalaryRange salary = jobPosting.getSalaryRange();
        if (salary != null) {
            sb.append("Salary: ").append(formatSalary(salary)).append('\n');
        }

        sb.append("Link: ").append(jobPosting.getSourceUrl());
        return sb.toString();
    }

    public static String formatHtml(JobPosting jobPosting, MatchEvaluation evaluation) {
        String badge = HtmlUtils.htmlEscape(marketBadge(jobPosting.getMarket()));
        String company = HtmlUtils.htmlEscape(jobPosting.getCompany());
        String title = HtmlUtils.htmlEscape(jobPosting.getTitle());
        String contractAndModel = HtmlUtils.htmlEscape(
                jobPosting.getContractType().name() + " | " + jobPosting.getWorkModel().name()
        );
        String english = HtmlUtils.htmlEscape(jobPosting.getEnglishRequirement().name());
        String safeUrl = sanitizeHttpUrl(jobPosting.getSourceUrl());

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><body style=\"font-family:Arial,sans-serif;color:#111827;line-height:1.5;\">");
        html.append("<div style=\"max-width:600px;margin:0 auto;border:1px solid #e5e7eb;border-radius:8px;padding:20px;\">");
        html.append("<p style=\"margin:0 0 8px;font-size:13px;font-weight:bold;color:#2563eb;\">")
                .append(badge)
                .append("</p>");
        html.append("<h2 style=\"margin:0 0 4px;font-size:20px;\">")
                .append(title)
                .append("</h2>");
        html.append("<p style=\"margin:0 0 16px;color:#4b5563;\">")
                .append(company)
                .append("</p>");
        html.append("<p style=\"margin:0 0 12px;font-size:16px;\"><strong>Score: ")
                .append(evaluation.getTotalScore().value())
                .append("/100</strong></p>");

        html.append("<ul style=\"padding-left:18px;margin:0 0 16px;\">");
        html.append("<li><strong>Regime:</strong> ").append(contractAndModel).append("</li>");
        html.append("<li><strong>English:</strong> ").append(english).append("</li>");
        SalaryRange salary = jobPosting.getSalaryRange();
        if (salary != null) {
            html.append("<li><strong>Salary:</strong> ")
                    .append(HtmlUtils.htmlEscape(formatSalary(salary)))
                    .append("</li>");
        }
        html.append("</ul>");

        if (evaluation.getSummary() != null && !evaluation.getSummary().isBlank()) {
            html.append("<p style=\"margin:0 0 12px;\">")
                    .append(HtmlUtils.htmlEscape(evaluation.getSummary()))
                    .append("</p>");
        }

        appendListSection(html, "Matched Skills", evaluation.getMatchedSkills());
        appendListSection(html, "Missing Skills", evaluation.getMissingSkills());
        appendListSection(html, "Red Flags", evaluation.getRedFlags());
        appendListSection(html, "CV Tailoring Suggestions", evaluation.getTailoringSuggestions());

        if (safeUrl != null) {
            String escapedUrl = HtmlUtils.htmlEscape(safeUrl);
            html.append("<p style=\"margin:20px 0 0;\">")
                    .append("<a href=\"").append(escapedUrl)
                    .append("\" style=\"display:inline-block;background:#2563eb;color:#ffffff;text-decoration:none;padding:10px 16px;border-radius:6px;font-weight:bold;\">")
                    .append("View Job Posting</a></p>");
        }

        html.append("</div></body></html>");
        return html.toString();
    }

    private static void appendListSection(StringBuilder html, String heading, List<String> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        html.append("<p style=\"margin:12px 0 4px;\"><strong>")
                .append(HtmlUtils.htmlEscape(heading))
                .append(":</strong></p><ul style=\"padding-left:18px;margin:0 0 8px;\">");
        for (String item : items) {
            html.append("<li>").append(HtmlUtils.htmlEscape(item)).append("</li>");
        }
        html.append("</ul>");
    }

    private static String sanitizeHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return trimmed;
        }
        return null;
    }

    private static String formatSalary(SalaryRange salary) {
        String currency = salary.currency().name();
        if (salary.min() != null && salary.max() != null) {
            return "%s %s - %s".formatted(currency, salary.min().toPlainString(), salary.max().toPlainString());
        }
        if (salary.min() != null) {
            return "%s %s+".formatted(currency, salary.min().toPlainString());
        }
        return "%s up to %s".formatted(currency, salary.max().toPlainString());
    }
}
