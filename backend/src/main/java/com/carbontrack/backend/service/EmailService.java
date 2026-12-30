package com.carbontrack.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final String BREVO_ENDPOINT = "https://api.brevo.com/v3/smtp/email";
    private static final String RESEND_ENDPOINT = "https://api.resend.com/emails";

    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${spring.mail.username:}")
    private String smtpUsername;

    @Value("${email.from:}")
    private String configuredFromEmail;

    @Value("${email.brevo.api-key:}")
    private String brevoApiKey;

    @Value("${email.resend.api-key:}")
    private String resendApiKey;

    @Value("${carbontrack.frontend.url:https://carbontrack-navy.vercel.app}")
    private String frontendUrl;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public record DeliveryResult(boolean sent, String provider, String message) {}

    public boolean isEmailProviderConfigured() {
        return isConfigured(brevoApiKey) || isConfigured(resendApiKey) || isConfigured(smtpUsername);
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String username) {
        sendWelcomeEmail(toEmail, username, "en");
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String username, String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String safeUser = (username != null && !username.isBlank()) ? username : "Eco Champion";
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/dashboard";
        String heading = String.format(c.welcomeHeading(), safeUser);
        String html = buildHtmlTemplate(
                lang,
                c.welcomeTitle(),
                escapeHtml(heading),
                escapeHtml(c.welcomeBody()),
                escapeHtml(c.welcomeTip()),
                c.openDashboard(),
                dashboardUrl
        );
        String text = heading + "\n\n" + c.welcomeBody() + "\n\n" + c.welcomeTip()
                + "\n\n" + c.openDashboard() + ": " + dashboardUrl;
        dispatchEmail(toEmail, c.welcomeSubject(), text, html);
    }

    @Async
    public void sendActivityInsightEmail(String toEmail, String username, String activitySummary, String suggestion) {
        sendActivityInsightEmail(toEmail, username, activitySummary, suggestion, "en");
    }

    @Async
    public void sendActivityInsightEmail(String toEmail, String username, String activitySummary, String suggestion, String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/recommendations";
        String safeTip = (suggestion != null && !suggestion.isBlank())
                ? suggestion
                : c.activityDefaultTip();
        String text = activitySummary + "\n\n" + c.suggestionLabel() + ":\n" + safeTip
                + "\n\n" + c.viewRecommendations() + ": " + dashboardUrl;
        String html = buildHtmlTemplate(
                lang,
                c.activityTitle(),
                escapeHtml(c.activityHeading()),
                escapeHtml(activitySummary),
                escapeHtml(safeTip),
                c.viewRecommendations(),
                dashboardUrl
        );
        dispatchEmail(toEmail, c.activitySubject(), text, html);
    }

    public DeliveryResult sendSuggestionsEmailSync(String toEmail,
                                                   String username,
                                                   double todayEmissions,
                                                   double totalEmissions,
                                                   List<String> tips) {
        return sendSuggestionsEmailSync(toEmail, username, todayEmissions, totalEmissions, tips, "en");
    }

    public DeliveryResult sendSuggestionsEmailSync(String toEmail,
                                                   String username,
                                                   double todayEmissions,
                                                   double totalEmissions,
                                                   List<String> tips,
                                                   String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String safeUser = (username != null && !username.isBlank()) ? username : "there";
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/recommendations";
        StringBuilder textTips = new StringBuilder();
        StringBuilder htmlTips = new StringBuilder("<ul style=\"margin:8px 0 0 18px;padding:0;color:#065f46;\">");
        if (tips == null || tips.isEmpty()) {
            textTips.append("- ").append(c.suggestionsEmptyTip()).append("\n");
            htmlTips.append("<li style=\"margin-bottom:6px;\">").append(escapeHtml(c.suggestionsEmptyTip())).append("</li>");
        } else {
            for (String tip : tips) {
                textTips.append("- ").append(tip).append("\n");
                htmlTips.append("<li style=\"margin-bottom:6px;\">").append(escapeHtml(tip)).append("</li>");
            }
        }
        htmlTips.append("</ul>");

        String summaryText = String.format(c.suggestionsSummary(), todayEmissions, totalEmissions);
        String heading = String.format(c.suggestionsHeading(), safeUser);
        String text = heading + "\n\n" + summaryText + "\n\n"
                + c.suggestionLabel() + ":\n" + textTips + "\n"
                + c.viewRecommendations() + ": " + dashboardUrl;
        String html = buildHtmlTemplateRawTip(
                lang,
                c.suggestionsTitle(),
                escapeHtml(heading),
                escapeHtml(summaryText),
                htmlTips.toString(),
                c.viewRecommendations(),
                dashboardUrl
        );
        return dispatchEmail(toEmail, c.suggestionsSubject(), text, html);
    }

    @Async
    public void sendPasswordResetEmail(String toEmail, String resetLink) {
        sendPasswordResetEmail(toEmail, resetLink, "en");
    }

    @Async
    public void sendPasswordResetEmail(String toEmail, String resetLink, String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String body = c.resetHeading() + "\n\n" + c.resetBody() + "\n\n" + resetLink + "\n\n" + c.resetTip();
        String html = buildHtmlTemplate(
                lang,
                c.resetTitle(),
                escapeHtml(c.resetHeading()),
                escapeHtml(c.resetBody()),
                escapeHtml(c.resetTip()),
                c.resetPasswordBtn(),
                resetLink
        );
        DeliveryResult result = dispatchEmail(toEmail, c.resetSubject(), body, html);
        if (!result.sent()) {
            log.warn("Password reset email delivery unavailable for recipient (provider: {})", result.provider());
        }
    }

    @Async
    public void sendNotificationAlertEmail(String toEmail, String subject, String alertMessage) {
        sendNotificationAlertEmail(toEmail, subject, alertMessage, "en");
    }

    @Async
    public void sendNotificationAlertEmail(String toEmail, String subject, String alertMessage, String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/dashboard";
        String body = alertMessage + "\n\n" + c.alertDefaultTip() + "\n\n" + c.openDashboard() + ": " + dashboardUrl;
        String html = buildHtmlTemplate(
                lang,
                subject,
                escapeHtml(subject),
                escapeHtml(alertMessage),
                escapeHtml(c.alertDefaultTip()),
                c.openDashboard(),
                dashboardUrl
        );
        dispatchEmail(toEmail, c.alertSubjectPrefix() + subject, body, html);
    }

    public DeliveryResult sendTestEmailSync(String toEmail, String subject, String alertMessage) {
        return sendTestEmailSync(toEmail, subject, alertMessage, "en");
    }

    public DeliveryResult sendTestEmailSync(String toEmail, String subject, String alertMessage, String lang) {
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/dashboard";
        String finalSubject = (subject != null && !subject.isBlank()) ? subject : c.testSubject();
        String body = alertMessage + "\n\n" + c.testTip() + "\n\n" + c.openDashboard() + ": " + dashboardUrl;
        String html = buildHtmlTemplate(
                lang,
                finalSubject,
                escapeHtml(finalSubject),
                escapeHtml(alertMessage),
                escapeHtml(c.testTip()),
                c.openDashboard(),
                dashboardUrl
        );
        return dispatchEmail(toEmail, c.alertSubjectPrefix() + finalSubject, body, html);
    }

    private DeliveryResult dispatchEmail(String toEmail, String fullSubject, String textBody, String htmlBody) {
        if (toEmail == null || toEmail.isBlank()) {
            return new DeliveryResult(false, "none", "User account has no email address.");
        }

        if (isConfigured(brevoApiKey)) {
            return sendViaBrevo(toEmail, fullSubject, textBody, htmlBody);
        }

        if (isConfigured(resendApiKey)) {
            return sendViaResend(toEmail, fullSubject, textBody, htmlBody);
        }

        if (isConfigured(smtpUsername)) {
            return sendViaSmtp(toEmail, fullSubject, textBody);
        }

        log.warn("No email provider configured (set BREVO_API_KEY, RESEND_API_KEY, or MAIL_USERNAME/MAIL_PASSWORD). Email to {} simulated only.", toEmail);
        return new DeliveryResult(
                false,
                "simulation",
                "Email provider is not configured on the server (set BREVO_API_KEY and MAIL_FROM on Render for free real-time emails)."
        );
    }

    private DeliveryResult sendViaBrevo(String toEmail, String subject, String textBody, String htmlBody) {
        String sender = resolveSender("noreply@carbontrack.org");
        try {
            Map<String, Object> bodyMap = new java.util.LinkedHashMap<>();
            bodyMap.put("sender", Map.of("name", "CarbonTrack", "email", sender));
            bodyMap.put("to", List.of(Map.of("email", toEmail)));
            bodyMap.put("subject", subject);
            bodyMap.put("textContent", textBody);
            if (htmlBody != null && !htmlBody.isBlank()) {
                bodyMap.put("htmlContent", htmlBody);
            }
            String payload = objectMapper.writeValueAsString(bodyMap);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_ENDPOINT))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", brevoApiKey.trim())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Notification email dispatched via Brevo to {}", toEmail);
                return new DeliveryResult(true, "brevo", "Email sent to " + toEmail);
            }
            String err = "Brevo API returned HTTP " + response.statusCode() + ": " + response.body();
            log.warn("Brevo email failed for {}: {}", toEmail, err);
            return new DeliveryResult(false, "brevo", err);
        } catch (Exception e) {
            log.warn("Brevo request error sending to {}: {}", toEmail, e.getMessage());
            return new DeliveryResult(false, "brevo", "Brevo request failed: " + e.getMessage());
        }
    }

    private DeliveryResult sendViaResend(String toEmail, String subject, String textBody, String htmlBody) {
        String sender = resolveSender("onboarding@resend.dev");
        try {
            Map<String, Object> bodyMap = new java.util.LinkedHashMap<>();
            bodyMap.put("from", "CarbonTrack <" + sender + ">");
            bodyMap.put("to", List.of(toEmail));
            bodyMap.put("subject", subject);
            bodyMap.put("text", textBody);
            if (htmlBody != null && !htmlBody.isBlank()) {
                bodyMap.put("html", htmlBody);
            }
            String payload = objectMapper.writeValueAsString(bodyMap);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(RESEND_ENDPOINT))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Notification email dispatched via Resend to {}", toEmail);
                return new DeliveryResult(true, "resend", "Email sent to " + toEmail);
            }
            String err = "Resend API returned HTTP " + response.statusCode() + ": " + response.body();
            log.warn("Resend email failed for {}: {}", toEmail, err);
            return new DeliveryResult(false, "resend", err);
        } catch (Exception e) {
            log.warn("Resend request error sending to {}: {}", toEmail, e.getMessage());
            return new DeliveryResult(false, "resend", "Resend request failed: " + e.getMessage());
        }
    }

    private DeliveryResult sendViaSmtp(String toEmail, String subject, String textBody) {
        String sender = resolveSender("noreply@carbontrack.com");
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(textBody);

            mailSender.send(message);
            log.info("Notification email dispatched via SMTP to {}", toEmail);
            return new DeliveryResult(true, "smtp", "Email sent to " + toEmail);
        } catch (Exception e) {
            log.warn("SMTP error sending email to {}: {}", toEmail, e.getMessage());
            return new DeliveryResult(false, "smtp", "SMTP error: " + e.getMessage());
        }
    }

    private String resolveSender(String fallback) {
        if (isConfigured(configuredFromEmail)) return configuredFromEmail.trim();
        if (isConfigured(smtpUsername)) return smtpUsername.trim();
        return fallback;
    }

    private String stripTrailingSlash(String url) {
        if (url == null || url.isBlank()) return "https://carbontrack-navy.vercel.app";
        return url.replaceAll("/+$", "");
    }

    private String buildHtmlTemplate(String lang, String title, String heading, String messageHtml, String tipHtml, String ctaLabel, String ctaUrl) {
        return buildHtmlTemplateRawTip(lang, title, heading, messageHtml,
                "<p style=\"margin:0;color:#065f46;font-size:14px;line-height:1.5;\">" + tipHtml + "</p>",
                ctaLabel, ctaUrl);
    }

    private String buildHtmlTemplateRawTip(String lang, String title, String heading, String messageHtml, String tipInnerHtml, String ctaLabel, String ctaUrl) {
        String safeLang = EmailLocalizer.normalize(lang);
        EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(safeLang);
        boolean rtl = EmailLocalizer.isRtl(safeLang);
        String dir = rtl ? "rtl" : "ltr";
        String borderSide = rtl ? "border-right:4px solid #059669;" : "border-left:4px solid #059669;";
        return "<!DOCTYPE html><html lang=\"" + safeLang + "\" dir=\"" + dir + "\"><body style=\"margin:0;padding:24px;background:#f0fdf4;font-family:Segoe UI,Arial,sans-serif;\">"
                + "<div style=\"max-width:560px;margin:0 auto;background:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #d1fae5;\">"
                + "<div style=\"background:linear-gradient(135deg,#047857,#0d9488);padding:20px 24px;color:#ffffff;\">"
                + "<div style=\"font-size:12px;letter-spacing:1px;text-transform:uppercase;opacity:0.9;font-weight:700;\">CarbonTrack</div>"
                + "<h1 style=\"margin:6px 0 0;font-size:20px;\">" + escapeHtml(title) + "</h1></div>"
                + "<div style=\"padding:24px;color:#1e293b;\">"
                + "<h2 style=\"margin:0 0 10px;font-size:17px;color:#0f172a;\">" + heading + "</h2>"
                + "<p style=\"margin:0 0 16px;font-size:14px;line-height:1.6;color:#334155;\">" + messageHtml + "</p>"
                + "<div style=\"background:#ecfdf5;" + borderSide + "padding:12px 16px;border-radius:8px;margin-bottom:20px;\">"
                + "<div style=\"font-size:12px;font-weight:700;color:#047857;text-transform:uppercase;margin-bottom:4px;\">"
                + escapeHtml(c.suggestionLabel()) + "</div>"
                + tipInnerHtml + "</div>"
                + "<a href=\"" + escapeHtml(ctaUrl) + "\" style=\"display:inline-block;background:#059669;color:#ffffff;text-decoration:none;font-weight:700;font-size:14px;padding:11px 20px;border-radius:8px;\">"
                + escapeHtml(ctaLabel) + "</a></div>"
                + "<div style=\"padding:12px 24px;background:#f8fafc;color:#64748b;font-size:12px;text-align:center;\">"
                + escapeHtml(c.footer()) + "</div></div></body></html>";
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private boolean isConfigured(String value) {
        return value != null && !value.isBlank();
    }
}
