package com.deskbridge.backend.controller;

import java.util.List;
import java.util.Map;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.model.SessionStatus;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.SignalStore;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/signal")
public class SignalController {

    private final RemoteSessionRepository sessionRepository;
    private final SignalStore signalStore;
    private final RealtimeEventPublisher eventPublisher;

    public SignalController(
            RemoteSessionRepository sessionRepository,
            SignalStore signalStore,
            RealtimeEventPublisher eventPublisher
    ) {
        this.sessionRepository = sessionRepository;
        this.signalStore = signalStore;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> publish(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> body
    ) {
        RemoteSession session = requireParticipant(sessionId);
        if (session.getStatus() != SessionStatus.APPROVED && session.getStatus() != SessionStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_LIVE", "Session is not approved for signaling");
        }
        String type = String.valueOf(body.getOrDefault("type", "unknown"));
        SignalStore.SignalEnvelope envelope = signalStore.publish(sessionId, type, body);
        eventPublisher.publishSignal(sessionId, "webrtc." + type, body);
        if (session.getStatus() == SessionStatus.APPROVED) {
            session.setStatus(SessionStatus.ACTIVE);
            sessionRepository.save(session);
        }
        return ResponseEntity.ok(Map.of(
                "seq", envelope.seq(),
                "type", envelope.type()
        ));
    }

    @GetMapping
    public ResponseEntity<List<SignalStore.SignalEnvelope>> poll(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "0") long after
    ) {
        requireParticipant(sessionId);
        return ResponseEntity.ok(signalStore.poll(sessionId, after));
    }

    private RemoteSession requireParticipant(String sessionId) {
        String userId = SecurityUtils.currentUserId();
        RemoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (!session.getOwnerId().equals(userId) && !session.getRequesterUserId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SESSION_FORBIDDEN", "Not a session participant");
        }
        return session;
    }
}
