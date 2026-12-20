package com.deskbridge.backend.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.CameraSession;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.repository.CameraSessionRepository;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.AuditService;
import com.deskbridge.backend.service.DeviceService;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CameraController {

    private final CameraSessionRepository cameraSessionRepository;
    private final RemoteSessionRepository remoteSessionRepository;
    private final DeviceService deviceService;
    private final AuditService auditService;
    private final RealtimeEventPublisher eventPublisher;

    public CameraController(
            CameraSessionRepository cameraSessionRepository,
            RemoteSessionRepository remoteSessionRepository,
            DeviceService deviceService,
            AuditService auditService,
            RealtimeEventPublisher eventPublisher
    ) {
        this.cameraSessionRepository = cameraSessionRepository;
        this.remoteSessionRepository = remoteSessionRepository;
        this.deviceService = deviceService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/sessions/{sessionId}/camera/request")
    public ResponseEntity<CameraSession> request(
            @PathVariable String sessionId,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String userId = SecurityUtils.currentUserId();
        RemoteSession session = remoteSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (!session.getRequesterUserId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SESSION_FORBIDDEN", "Only the session requester can ask for camera");
        }
        boolean mic = body != null && Boolean.TRUE.equals(body.get("microphone"));
        CameraSession camera = new CameraSession();
        camera.setDeviceId(session.getDeviceId());
        camera.setRemoteSessionId(sessionId);
        camera.setRequesterUserId(userId);
        camera.setMicrophoneRequested(mic);
        camera.setStatus("REQUESTED");
        camera = cameraSessionRepository.save(camera);
        auditService.record(userId, "CAMERA_REQUESTED", "camera_session", camera.getId(),
                Map.of("microphone", mic));
        eventPublisher.publishToUser(session.getOwnerId(), "camera.request", camera);
        eventPublisher.publishToDevice(session.getDeviceId(), "camera.request", camera);
        return ResponseEntity.ok(camera);
    }

    @PostMapping("/camera/{cameraSessionId}/approve")
    public ResponseEntity<CameraSession> approve(@PathVariable String cameraSessionId) {
        return decide(cameraSessionId, true);
    }

    @PostMapping("/camera/{cameraSessionId}/reject")
    public ResponseEntity<CameraSession> reject(@PathVariable String cameraSessionId) {
        return decide(cameraSessionId, false);
    }

    @GetMapping("/devices/{deviceId}/camera/pending")
    public ResponseEntity<List<CameraSession>> pending(@PathVariable String deviceId) {
        deviceService.requireOwned(SecurityUtils.currentUserId(), deviceId);
        return ResponseEntity.ok(cameraSessionRepository.findByDeviceIdAndStatusOrderByCreatedAtDesc(deviceId, "REQUESTED"));
    }

    private ResponseEntity<CameraSession> decide(String cameraSessionId, boolean approve) {
        String userId = SecurityUtils.currentUserId();
        CameraSession camera = cameraSessionRepository.findById(cameraSessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMERA_NOT_FOUND", "Camera session not found"));
        deviceService.requireOwned(userId, camera.getDeviceId());
        if (!"REQUESTED".equals(camera.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "CAMERA_INVALID_STATE", "Camera session already decided");
        }
        camera.setStatus(approve ? "APPROVED" : "REJECTED");
        camera.setDecidedAt(Instant.now());
        camera = cameraSessionRepository.save(camera);
        auditService.record(userId, approve ? "CAMERA_APPROVED" : "CAMERA_REJECTED",
                "camera_session", camera.getId(), Map.of());
        eventPublisher.publishToUser(camera.getRequesterUserId(),
                approve ? "camera.approved" : "camera.rejected", camera);
        return ResponseEntity.ok(camera);
    }
}
