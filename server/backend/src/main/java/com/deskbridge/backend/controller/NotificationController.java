package com.deskbridge.backend.controller;

import java.util.List;
import java.util.Map;
import com.deskbridge.backend.model.AppNotification;
import com.deskbridge.backend.model.MobileDevice;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<List<AppNotification>> list() {
        return ResponseEntity.ok(notificationService.list(SecurityUtils.currentUserId()));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable String id) {
        notificationService.markRead(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/push-token")
    public ResponseEntity<MobileDevice> registerToken(@RequestBody Map<String, String> body) {
        String token = body.getOrDefault("token", "");
        String platform = body.getOrDefault("platform", "ANDROID");
        return ResponseEntity.ok(notificationService.registerPushToken(SecurityUtils.currentUserId(), token, platform));
    }
}
