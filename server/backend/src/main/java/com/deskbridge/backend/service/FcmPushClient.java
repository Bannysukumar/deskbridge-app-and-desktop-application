package com.deskbridge.backend.service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * FCM sender via Firebase Admin SDK.
 * Enable by setting {@code FCM_SERVICE_ACCOUNT_JSON} to a service-account JSON path.
 */
@Component
public class FcmPushClient {

    private static final Logger log = LoggerFactory.getLogger(FcmPushClient.class);

    private final Path serviceAccountPath;
    private volatile boolean ready;

    public FcmPushClient(@Value("${deskbridge.fcm.service-account-json:}") String serviceAccountJson) {
        this.serviceAccountPath = (serviceAccountJson == null || serviceAccountJson.isBlank())
                ? null
                : Path.of(serviceAccountJson);
    }

    @PostConstruct
    void init() {
        if (serviceAccountPath == null || !Files.isRegularFile(serviceAccountPath)) {
            log.info("FCM Admin disabled (set FCM_SERVICE_ACCOUNT_JSON to enable)");
            ready = false;
            return;
        }
        try (InputStream in = Files.newInputStream(serviceAccountPath)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build();
            if (FirebaseApp.getApps().isEmpty()) {
                FirebaseApp.initializeApp(options);
            }
            ready = true;
            log.info("FCM Admin enabled from {}", serviceAccountPath);
        } catch (Exception ex) {
            ready = false;
            log.warn("FCM Admin init failed: {}", ex.toString());
        }
    }

    public boolean isEnabled() {
        return ready;
    }

    public void send(String deviceToken, String title, String body) {
        if (!ready) {
            return;
        }
        if (deviceToken == null || deviceToken.isBlank() || deviceToken.startsWith("wm-")) {
            return;
        }
        try {
            Message message = Message.builder()
                    .setToken(deviceToken)
                    .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                    .putData("title", title)
                    .putData("body", body)
                    .build();
            String id = FirebaseMessaging.getInstance().send(message);
            log.debug("FCM sent messageId={}", id);
        } catch (Exception ex) {
            log.warn("FCM send failed: {}", ex.toString());
        }
    }
}
