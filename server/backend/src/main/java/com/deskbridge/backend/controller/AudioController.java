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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bidirectional PCM audio for Call mode.
 * Sources: {@code pc-mic} (laptop surroundings → phone), {@code phone-mic} (phone talk → laptop).
 * Payload: raw s16le mono PCM; sampleRate carried in width, channels in height.
 */
@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/audio")
public class AudioController {

    private record LiveSession(String ownerId, String requesterId, SessionStatus status) {
    }

    private final RemoteSessionRepository sessionRepository;
    private final FrameStore frameStore;
    private final ConcurrentHashMap<String, LiveSession> liveCache = new ConcurrentHashMap<>();

    public AudioController(RemoteSessionRepository sessionRepository, FrameStore frameStore) {
        this.sessionRepository = sessionRepository;
        this.frameStore = frameStore;
    }

    @PostMapping(consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Map<String, Object>> publish(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "pc-mic") String source,
            @RequestParam(defaultValue = "16000") int sampleRate,
            @RequestParam(defaultValue = "1") int channels,
            HttpServletRequest request
    ) throws IOException {
        LiveSession live = requireLive(sessionId);
        String normalized = normalizeSource(source);
        byte[] pcm = request.getInputStream().readAllBytes();
        if (pcm.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AUDIO_EMPTY", "pcm body required");
        }
        if (pcm.length > 256_000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AUDIO_TOO_LARGE", "chunk too large");
        }
        FrameStore.Frame frame = frameStore.put(sessionId, normalized, pcm, sampleRate, channels);
        markActive(sessionId, live);
        if ("phone-mic".equals(normalized) && frame.seq() % 10 == 1) {
            org.slf4j.LoggerFactory.getLogger(AudioController.class)
                    .info("phone-mic seq={} bytes={} session={}", frame.seq(), pcm.length, sessionId);
        }
        return ResponseEntity.ok(Map.of("seq", frame.seq()));
    }

    @GetMapping(produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> poll(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "pc-mic") String source,
            @RequestParam(defaultValue = "0") long after,
            @RequestParam(defaultValue = "3") int max
    ) {
        requireLive(sessionId);
        String normalized = normalizeSource(source);
        return frameStore.getBatch(sessionId, normalized, after, max)
                .map(frame -> {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
                    headers.set("X-Audio-Seq", String.valueOf(frame.seq()));
                    headers.set("X-Audio-Sample-Rate", String.valueOf(frame.width()));
                    headers.set("X-Audio-Channels", String.valueOf(Math.max(1, frame.height())));
                    headers.set("X-Audio-Captured-At", String.valueOf(frame.capturedAtMs()));
                    headers.setCacheControl("no-store");
                    return new ResponseEntity<>(frame.jpeg(), headers, HttpStatus.OK);
                })
                .orElseGet(() -> ResponseEntity.noContent().build());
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
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_LIVE", "Session is not approved for audio");
        }
        LiveSession live = new LiveSession(session.getOwnerId(), session.getRequesterUserId(), session.getStatus());
        liveCache.put(sessionId, live);
        return live;
    }

    private static String normalizeSource(String source) {
        if ("phone-mic".equalsIgnoreCase(source) || "phone".equalsIgnoreCase(source)) {
            return "phone-mic";
        }
        return "pc-mic";
    }
}
