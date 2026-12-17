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

    @Async
    public void sendPasswordResetEmail(String toEmail, String resetLink) {
        String body = "Hello,\n\n" +
                "You requested to reset your password. Click the link below to set a new password:\n\n" +
                resetLink + "\n\n" +
                "This link will expire in 30 minutes.\n\n" +
                "If you didn't request this, you can safely ignore this email.\n\n" +
                "Best,\nCarbonTrack Team";
        DeliveryResult result = dispatchEmail(toEmail, "CarbonTrack - Password Reset Request", body);
        if (!result.sent()) {
            log.warn("Password reset email simulation for {}: {}", toEmail, resetLink);
        }
    }

    @Async
    public void sendNotificationAlertEmail(String toEmail, String subject, String alertMessage) {
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/dashboard";
        String body = "Hello,\n\n" +
                alertMessage + "\n\n" +
                "Log in to your CarbonTrack dashboard to view details and manage your sustainability goals:\n" +
                dashboardUrl + "\n\n" +
                "Best regards,\nCarbonTrack Sustainability Team";
        dispatchEmail(toEmail, "CarbonTrack Alert - " + subject, body);
    }

    public DeliveryResult sendTestEmailSync(String toEmail, String subject, String alertMessage) {
        String dashboardUrl = stripTrailingSlash(frontendUrl) + "/dashboard";
        String body = "Hello,\n\n" +
                alertMessage + "\n\n" +
                "Log in to your CarbonTrack dashboard to view details and manage your sustainability goals:\n" +
                dashboardUrl + "\n\n" +
                "Best regards,\nCarbonTrack Sustainability Team";
        return dispatchEmail(toEmail, "CarbonTrack Alert - " + subject, body);
    }

    private DeliveryResult dispatchEmail(String toEmail, String fullSubject, String textBody) {
        if (toEmail == null || toEmail.isBlank()) {
            return new DeliveryResult(false, "none", "User account has no email address.");
        }

        if (isConfigured(brevoApiKey)) {
            return sendViaBrevo(toEmail, fullSubject, textBody);
        }

        if (isConfigured(resendApiKey)) {
            return sendViaResend(toEmail, fullSubject, textBody);
        }

        if (isConfigured(smtpUsername)) {
            return sendViaSmtp(toEmail, fullSubject, textBody);
        }

        log.warn("No email provider configured (set BREVO_API_KEY, RESEND_API_KEY, or MAIL_USERNAME/MAIL_PASSWORD). Email to {} simulated only.", toEmail);
        return new DeliveryResult(
                false,
                "simulation",
                "Email provider is not configured on the server (set BREVO_API_KEY or RESEND_API_KEY on Render)."
        );
    }

    private DeliveryResult sendViaBrevo(String toEmail, String subject, String textBody) {
        String sender = resolveSender("noreply@carbontrack.org");
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "sender", Map.of("name", "CarbonTrack", "email", sender),
                    "to", List.of(Map.of("email", toEmail)),
                    "subject", subject,
                    "textContent", textBody
            ));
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

    private DeliveryResult sendViaResend(String toEmail, String subject, String textBody) {
        String sender = resolveSender("onboarding@resend.dev");
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "from", "CarbonTrack <" + sender + ">",
                    "to", List.of(toEmail),
                    "subject", subject,
                    "text", textBody
            ));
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

    private boolean isConfigured(String value) {
        return value != null && !value.isBlank();
    }
}
