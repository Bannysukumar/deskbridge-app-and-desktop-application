package com.deskbridge.backend.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

/**
 * In-memory latest-frame store for MeshCentral-style silent streaming (screen + camera).
 */
@Service
public class FrameStore {

    public record Frame(long seq, byte[] jpeg, int width, int height, long capturedAtMs) {
    }

    private final Map<String, Frame> latest = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    public Frame put(String sessionId, String source, byte[] jpeg, int width, int height) {
        String key = key(sessionId, source);
        long seq = sequences.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        Frame frame = new Frame(seq, jpeg, width, height, System.currentTimeMillis());
        latest.put(key, frame);
        return frame;
    }

    public Optional<Frame> get(String sessionId, String source, long afterSeq) {
        Frame frame = latest.get(key(sessionId, source));
        if (frame == null || frame.seq() <= afterSeq) {
            return Optional.empty();
        }
        return Optional.of(frame);
    }

    public void clear(String sessionId) {
        latest.keySet().removeIf(k -> k.startsWith(sessionId + ":"));
        sequences.keySet().removeIf(k -> k.startsWith(sessionId + ":"));
    }

    private static String key(String sessionId, String source) {
        return sessionId + ":" + (source == null || source.isBlank() ? "screen" : source);
    }
}
