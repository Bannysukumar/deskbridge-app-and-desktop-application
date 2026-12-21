package com.deskbridge.backend.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.deskbridge.backend.dto.session.CreateSessionRequest;
import com.deskbridge.backend.dto.session.SessionDecisionRequest;
import com.deskbridge.backend.dto.session.SessionResponse;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.model.SessionStatus;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class SessionService {

    private final RemoteSessionRepository sessionRepository;
    private final DeviceService deviceService;
    private final AuditService auditService;
    private final RealtimeEventPublisher eventPublisher;
    private final NotificationService notificationService;
    private final FrameStore frameStore;

    public SessionService(
            RemoteSessionRepository sessionRepository,
            DeviceService deviceService,
            AuditService auditService,
            RealtimeEventPublisher eventPublisher,
            NotificationService notificationService,
            FrameStore frameStore
    ) {
        this.sessionRepository = sessionRepository;
        this.deviceService = deviceService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.notificationService = notificationService;
        this.frameStore = frameStore;
    }

    public SessionResponse create(String requesterUserId, CreateSessionRequest request) {
        Device device = deviceService.requireOwned(requesterUserId, request.getDeviceId());
        RemoteSession session = new RemoteSession();
        session.setDeviceId(device.getId());
        session.setOwnerId(device.getOwnerId());
        session.setRequesterUserId(requesterUserId);
        session.setExpiresAt(Instant.now().plusSeconds(3600));

        if (device.isUnattendedAccessEnabled()) {
            // MeshCentral-style: unattended grants screen/input/camera/mic with no desktop prompt.
            session.setStatus(SessionStatus.APPROVED);
            session.setApprovedAt(Instant.now());
            session.setScreenAuthorized(request.isRequestScreen());
            session.setInputAuthorized(request.isRequestInput());
            session.setCameraAuthorized(request.isRequestCamera());
            session.setMicrophoneAuthorized(request.isRequestMicrophone());
        } else {
            session.setStatus(SessionStatus.REQUESTED);
            session.setScreenAuthorized(false);
            session.setInputAuthorized(false);
            session.setCameraAuthorized(false);
            session.setMicrophoneAuthorized(false);
        }

        session = sessionRepository.save(session);
        auditService.record(requesterUserId, "SESSION_CREATED", "session", session.getId(),
                Map.of("deviceId", device.getId(), "status", session.getStatus().name()));
        eventPublisher.publishToUser(device.getOwnerId(), "session.request", SessionResponse.from(session));
        notificationService.notifyUser(
                device.getOwnerId(),
                "Remote session request",
                "A DeskBridge client requested access to " + device.getName(),
                "SESSION"
        );
        return SessionResponse.from(session);
    }

    public SessionResponse approve(String ownerId, String sessionId, SessionDecisionRequest decision) {
        RemoteSession session = sessionRepository.findByIdAndOwnerId(sessionId, ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (session.getStatus() != SessionStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_INVALID_STATE", "Session cannot be approved");
        }
        // Camera/mic always require explicit allow flags — never auto-grant
        session.setScreenAuthorized(decision.isAllowScreen());
        session.setInputAuthorized(decision.isAllowInput());
        session.setCameraAuthorized(decision.isAllowCamera());
        session.setMicrophoneAuthorized(decision.isAllowMicrophone());
        session.setStatus(SessionStatus.APPROVED);
        session.setApprovedAt(Instant.now());
        session = sessionRepository.save(session);
        auditService.record(ownerId, "SESSION_APPROVED", "session", sessionId, Map.of(
                "camera", decision.isAllowCamera(),
                "microphone", decision.isAllowMicrophone()
        ));
        SessionResponse response = SessionResponse.from(session);
        eventPublisher.publishToUser(session.getRequesterUserId(), "session.approved", response);
        return response;
    }

    public SessionResponse reject(String ownerId, String sessionId, SessionDecisionRequest decision) {
        RemoteSession session = sessionRepository.findByIdAndOwnerId(sessionId, ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (session.getStatus() != SessionStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_INVALID_STATE", "Session cannot be rejected");
        }
        session.setStatus(SessionStatus.REJECTED);
        session.setTerminateReason(decision.getReason());
        session.setEndedAt(Instant.now());
        session = sessionRepository.save(session);
        auditService.record(ownerId, "SESSION_REJECTED", "session", sessionId, Map.of());
        SessionResponse response = SessionResponse.from(session);
        eventPublisher.publishToUser(session.getRequesterUserId(), "session.rejected", response);
        return response;
    }

    public SessionResponse terminate(String userId, String sessionId, String reason) {
        RemoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (!session.getOwnerId().equals(userId) && !session.getRequesterUserId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SESSION_FORBIDDEN", "Not allowed to terminate session");
        }
        session.setStatus(SessionStatus.TERMINATED);
        session.setTerminateReason(reason);
        session.setEndedAt(Instant.now());
        session = sessionRepository.save(session);
        frameStore.clear(sessionId);
        // Frame auth cache lives on the controller bean; clear via store key is enough for frames.
        auditService.record(userId, "SESSION_TERMINATED", "session", sessionId, Map.of());
        SessionResponse response = SessionResponse.from(session);
        eventPublisher.publishToUser(session.getOwnerId(), "session.terminated", response);
        eventPublisher.publishToUser(session.getRequesterUserId(), "session.terminated", response);
        // Tell the Windows agent immediately so camera/screen capture stop when the phone leaves.
        eventPublisher.publishToDevice(session.getDeviceId(), "session.terminated", response);
        return response;
    }

    public List<SessionResponse> historyForUser(String userId) {
        List<SessionResponse> asRequester = sessionRepository.findByRequesterUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(SessionResponse::from)
                .toList();
        List<SessionResponse> asOwner = sessionRepository.findByOwnerIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(SessionResponse::from)
                .toList();
        java.util.LinkedHashMap<String, SessionResponse> merged = new java.util.LinkedHashMap<>();
        for (SessionResponse item : asOwner) {
            merged.put(item.getId(), item);
        }
        for (SessionResponse item : asRequester) {
            merged.putIfAbsent(item.getId(), item);
        }
        return merged.values().stream().toList();
    }
}
