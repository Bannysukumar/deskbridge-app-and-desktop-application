package com.deskbridge.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "deskbridge")
public class DeskBridgeProperties {

    private final Jwt jwt = new Jwt();
    private final Cors cors = new Cors();
    private final Webrtc webrtc = new Webrtc();
    private final Admin admin = new Admin();
    private final Files files = new Files();
    private final Mail mail = new Mail();

    public Jwt getJwt() {
        return jwt;
    }

    public Cors getCors() {
        return cors;
    }

    public Webrtc getWebrtc() {
        return webrtc;
    }

    public Admin getAdmin() {
        return admin;
    }

    public Files getFiles() {
        return files;
    }

    public Mail getMail() {
        return mail;
    }

    public static class Jwt {
        private String accessSecret;
        private String refreshSecret;
        private long accessTtlMinutes = 15;
        private long refreshTtlDays = 30;

        public String getAccessSecret() {
            return accessSecret;
        }

        public void setAccessSecret(String accessSecret) {
            this.accessSecret = accessSecret;
        }

        public String getRefreshSecret() {
            return refreshSecret;
        }

        public void setRefreshSecret(String refreshSecret) {
            this.refreshSecret = refreshSecret;
        }

        public long getAccessTtlMinutes() {
            return accessTtlMinutes;
        }

        public void setAccessTtlMinutes(long accessTtlMinutes) {
            this.accessTtlMinutes = accessTtlMinutes;
        }

        public long getRefreshTtlDays() {
            return refreshTtlDays;
        }

        public void setRefreshTtlDays(long refreshTtlDays) {
            this.refreshTtlDays = refreshTtlDays;
        }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Webrtc {
        private String stunUrls = "stun:stun.l.google.com:19302";
        private String turnUrls = "";
        private String turnUsername = "";
        private String turnPassword = "";

        public String getStunUrls() {
            return stunUrls;
        }

        public void setStunUrls(String stunUrls) {
            this.stunUrls = stunUrls;
        }

        public String getTurnUrls() {
            return turnUrls;
        }

        public void setTurnUrls(String turnUrls) {
            this.turnUrls = turnUrls;
        }

        public String getTurnUsername() {
            return turnUsername;
        }

        public void setTurnUsername(String turnUsername) {
            this.turnUsername = turnUsername;
        }

        public String getTurnPassword() {
            return turnPassword;
        }

        public void setTurnPassword(String turnPassword) {
            this.turnPassword = turnPassword;
        }
    }

    public static class Admin {
        private String bootstrapEmail = "";
        private String bootstrapPassword = "";

        public String getBootstrapEmail() {
            return bootstrapEmail;
        }

        public void setBootstrapEmail(String bootstrapEmail) {
            this.bootstrapEmail = bootstrapEmail;
        }

        public String getBootstrapPassword() {
            return bootstrapPassword;
        }

        public void setBootstrapPassword(String bootstrapPassword) {
            this.bootstrapPassword = bootstrapPassword;
        }
    }

    public static class Files {
        private String tempDir = System.getProperty("java.io.tmpdir") + "/deskbridge-transfers";
        private long maxUploadBytes = 104857600L;

        public String getTempDir() {
            return tempDir;
        }

        public void setTempDir(String tempDir) {
            this.tempDir = tempDir;
        }

        public long getMaxUploadBytes() {
            return maxUploadBytes;
        }

        public void setMaxUploadBytes(long maxUploadBytes) {
            this.maxUploadBytes = maxUploadBytes;
        }
    }

    public static class Mail {
        private String from = "noreply@deskbridge.local";
        private String publicBaseUrl = "http://localhost:8080";

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }

        public String getPublicBaseUrl() {
            return publicBaseUrl;
        }

        public void setPublicBaseUrl(String publicBaseUrl) {
            this.publicBaseUrl = publicBaseUrl;
        }
    }
}
