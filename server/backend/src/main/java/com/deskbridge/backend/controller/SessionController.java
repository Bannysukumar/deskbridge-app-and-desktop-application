package com.deskbridge.backend.controller;

import java.util.List;
import com.deskbridge.backend.dto.session.CreateSessionRequest;
import com.deskbridge.backend.dto.session.SessionDecisionRequest;
import com.deskbridge.backend.dto.session.SessionResponse;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.SessionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> create(@Valid @RequestBody CreateSessionRequest request) {
        return ResponseEntity.ok(sessionService.create(SecurityUtils.currentUserId(), request));
    }

    @GetMapping
    public ResponseEntity<List<SessionResponse>> history() {
        return ResponseEntity.ok(sessionService.historyForUser(SecurityUtils.currentUserId()));
    }

    @PostMapping("/{sessionId}/approve")
    public ResponseEntity<SessionResponse> approve(
            @PathVariable String sessionId,
            @RequestBody(required = false) SessionDecisionRequest decision
    ) {
        SessionDecisionRequest body = decision == null ? new SessionDecisionRequest() : decision;
        return ResponseEntity.ok(sessionService.approve(SecurityUtils.currentUserId(), sessionId, body));
    }

    @PostMapping("/{sessionId}/reject")
    public ResponseEntity<SessionResponse> reject(
            @PathVariable String sessionId,
            @RequestBody(required = false) SessionDecisionRequest decision
    ) {
        SessionDecisionRequest body = decision == null ? new SessionDecisionRequest() : decision;
        return ResponseEntity.ok(sessionService.reject(SecurityUtils.currentUserId(), sessionId, body));
    }

    @PostMapping("/{sessionId}/terminate")
    public ResponseEntity<SessionResponse> terminate(
            @PathVariable String sessionId,
            @RequestBody(required = false) SessionDecisionRequest decision
    ) {
        String reason = decision == null ? "terminated" : decision.getReason();
        return ResponseEntity.ok(sessionService.terminate(SecurityUtils.currentUserId(), sessionId, reason));
    }
}
