package com.deskbridge.backend.controller;

import java.util.List;
import java.util.Map;
import com.deskbridge.backend.model.AuditLog;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DeviceStatus;
import com.deskbridge.backend.model.SessionStatus;
import com.deskbridge.backend.model.User;
import com.deskbridge.backend.repository.AuditLogRepository;
import com.deskbridge.backend.repository.DeviceRepository;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepository userRepository;
    private final DeviceRepository deviceRepository;
    private final RemoteSessionRepository sessionRepository;
    private final AuditLogRepository auditLogRepository;

    public AdminController(
            UserRepository userRepository,
            DeviceRepository deviceRepository,
            RemoteSessionRepository sessionRepository,
            AuditLogRepository auditLogRepository
    ) {
        this.userRepository = userRepository;
        this.deviceRepository = deviceRepository;
        this.sessionRepository = sessionRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        long users = userRepository.count();
        long devices = deviceRepository.count();
        long online = deviceRepository.countByStatus(DeviceStatus.ONLINE);
        long activeSessions = sessionRepository.countByStatusIn(
                List.of(SessionStatus.ACTIVE, SessionStatus.APPROVED, SessionStatus.REQUESTED)
        );
        return ResponseEntity.ok(Map.of(
                "totalUsers", users,
                "registeredComputers", devices,
                "onlineDevices", online,
                "activeSessions", activeSessions
        ));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AuditLog>> auditLogs() {
        return ResponseEntity.ok(auditLogRepository.findTop50ByOrderByCreatedAtDesc());
    }

    @GetMapping("/users")
    public ResponseEntity<List<Map<String, Object>>> users() {
        List<Map<String, Object>> rows = userRepository.findAll().stream()
                .map(this::userRow)
                .toList();
        return ResponseEntity.ok(rows);
    }

    @GetMapping("/devices")
    public ResponseEntity<List<Device>> devices() {
        return ResponseEntity.ok(deviceRepository.findAll());
    }

    private Map<String, Object> userRow(User user) {
        return Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "displayName", user.getDisplayName() == null ? "" : user.getDisplayName(),
                "roles", user.getRoles(),
                "enabled", user.isEnabled(),
                "createdAt", user.getCreatedAt() == null ? "" : user.getCreatedAt().toString()
        );
    }
}
