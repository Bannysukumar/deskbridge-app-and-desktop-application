package com.deskbridge.backend.controller;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.model.SessionStatus;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.FrameStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/frame")
public class FrameController {

    private record LiveSession(String ownerId, String requesterId, SessionStatus status) {
    }

    private final RemoteSessionRepository sessionRepository;
    private final FrameStore frameStore;
    private final ConcurrentHashMap<String, LiveSession> liveCache = new ConcurrentHashMap<>();

    public FrameController(RemoteSessionRepository sessionRepository, FrameStore frameStore) {
        this.sessionRepository = sessionRepository;
        this.frameStore = frameStore;
    }

    @PostMapping(consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.APPLICATION_OCTET_STREAM_VALUE})
    public ResponseEntity<Map<String, Object>> publishBinary(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "screen") String source,
            @RequestParam(defaultValue = "0") int width,
            @RequestParam(defaultValue = "0") int height,
            HttpServletRequest request
    ) throws IOException {
        LiveSession live = requireLive(sessionId);
        byte[] jpeg = request.getInputStream().readAllBytes();
        if (jpeg.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FRAME_EMPTY", "jpeg body required");
        }
        FrameStore.Frame frame = frameStore.put(sessionId, source, jpeg, width, height);
        markActive(sessionId, live);
        return ResponseEntity.ok(Map.of("seq", frame.seq()));
    }

    /** Legacy JSON base64 publish (kept for compatibility). */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> publishJson(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> body
    ) {
        LiveSession live = requireLive(sessionId);
        String jpegB64 = String.valueOf(body.getOrDefault("jpegBase64", ""));
        if (jpegB64.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FRAME_EMPTY", "jpegBase64 required");
        }
        byte[] jpeg;
        try {
            jpeg = java.util.Base64.getDecoder().decode(jpegB64);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FRAME_BAD_BASE64", "Invalid jpegBase64");
        }
        String source = String.valueOf(body.getOrDefault("source", "screen"));
        int width = toInt(body.get("width"), 0);
        int height = toInt(body.get("height"), 0);
        FrameStore.Frame frame = frameStore.put(sessionId, source, jpeg, width, height);
        markActive(sessionId, live);
        return ResponseEntity.ok(Map.of("seq", frame.seq()));
    }

    @GetMapping(produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> pollBinary(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "screen") String source,
            @RequestParam(defaultValue = "0") long after
    ) {
        requireLive(sessionId);
        return frameStore.get(sessionId, source, after)
                .map(frame -> {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.IMAGE_JPEG);
                    headers.set("X-Frame-Seq", String.valueOf(frame.seq()));
                    headers.set("X-Frame-Width", String.valueOf(frame.width()));
                    headers.set("X-Frame-Height", String.valueOf(frame.height()));
                    headers.set("X-Frame-Captured-At", String.valueOf(frame.capturedAtMs()));
                    headers.setCacheControl("no-store");
                    return new ResponseEntity<>(frame.jpeg(), headers, HttpStatus.OK);
                })
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    public void evict(String sessionId) {
        liveCache.remove(sessionId);
    }

    private void markActive(String sessionId, LiveSession live) {
        if (live.status() == SessionStatus.APPROVED) {
            sessionRepository.findById(sessionId).ifPresent(session -> {
                if (session.getStatus() == SessionStatus.APPROVED) {
                    session.setStatus(SessionStatus.ACTIVE);
                    sessionRepository.save(session);
                }
            });
            liveCache.put(sessionId, new LiveSession(live.ownerId(), live.requesterId(), SessionStatus.ACTIVE));
        }
    }

    private LiveSession requireLive(String sessionId) {
        String userId = SecurityUtils.currentUserId();
        LiveSession cached = liveCache.get(sessionId);
        if (cached != null
                && (cached.ownerId().equals(userId) || cached.requesterId().equals(userId))
                && (cached.status() == SessionStatus.APPROVED || cached.status() == SessionStatus.ACTIVE)) {
            return cached;
        }
        RemoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found"));
        if (!session.getOwnerId().equals(userId) && !session.getRequesterUserId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SESSION_FORBIDDEN", "Not a session participant");
        }
        if (session.getStatus() != SessionStatus.APPROVED && session.getStatus() != SessionStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_LIVE", "Session is not approved for frames");
        }
        LiveSession live = new LiveSession(session.getOwnerId(), session.getRequesterUserId(), session.getStatus());
        liveCache.put(sessionId, live);
        return live;
    }

    private static int toInt(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            return fallback;
        }
    }
}
