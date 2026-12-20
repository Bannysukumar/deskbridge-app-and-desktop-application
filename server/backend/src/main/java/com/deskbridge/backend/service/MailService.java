package com.deskbridge.backend.service;

import com.deskbridge.backend.config.DeskBridgeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Optional SMTP delivery. Active only when {@code spring.mail.host} is non-blank.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;
    private final DeskBridgeProperties properties;
    private final String smtpHost;

    public MailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            DeskBridgeProperties properties,
            @Value("${spring.mail.host:}") String smtpHost
    ) {
        this.smtpHost = smtpHost == null ? "" : smtpHost.trim();
        this.mailSender = this.smtpHost.isEmpty() ? null : mailSenderProvider.getIfAvailable();
        this.properties = properties;
    }

    public boolean isEnabled() {
        return mailSender != null && !smtpHost.isEmpty();
    }

    public void sendPasswordReset(String toEmail, String rawToken) {
        if (!isEnabled()) {
            log.info("SMTP not configured; password reset token held server-side for user={}", mask(toEmail));
            return;
        }
        String base = properties.getMail().getPublicBaseUrl().replaceAll("/$", "");
        String body = """
                You requested a DeskBridge password reset.

                Reset token: %s

                Or open: %s/reset-password?token=%s

                This link expires in 30 minutes. If you did not request this, ignore the email.
                """.formatted(rawToken, base, rawToken);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.getMail().getFrom());
        message.setTo(toEmail);
        message.setSubject("DeskBridge password reset");
        message.setText(body);
        mailSender.send(message);
        log.info("Password reset email sent to {}", mask(toEmail));
    }

    private static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
