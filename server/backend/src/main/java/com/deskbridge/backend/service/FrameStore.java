package com.deskbridge.backend.service;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

/**
 * In-memory frame store for silent streaming (screen + camera) and Call audio.
 * Screen/camera keep latest-only; audio sources keep a short FIFO so speech is not dropped.
 */
@Service
public class FrameStore {

    /** ~0.8–1.2s of audio FIFO — absorbs Wi‑Fi jitter without chopping speech. */
    private static final int MAX_AUDIO_QUEUE = 16;

    public record Frame(long seq, byte[] jpeg, int width, int height, long capturedAtMs) {
    }

    private final Map<String, Frame> latest = new ConcurrentHashMap<>();
    private final Map<String, Deque<Frame>> audioQueues = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    public Frame put(String sessionId, String source, byte[] jpeg, int width, int height) {
        String key = key(sessionId, source);
        long seq = sequences.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        Frame frame = new Frame(seq, jpeg, width, height, System.currentTimeMillis());
        if (isAudioSource(source)) {
            Deque<Frame> queue = audioQueues.computeIfAbsent(key, ignored -> new ArrayDeque<>());
            synchronized (queue) {
                while (queue.size() >= MAX_AUDIO_QUEUE) {
                    queue.pollFirst();
                }
                queue.addLast(frame);
            }
        } else {
            latest.put(key, frame);
        }
        return frame;
    }

    public Optional<Frame> get(String sessionId, String source, long afterSeq) {
        return getBatch(sessionId, source, afterSeq, 1);
    }

    /**
     * Drain up to {@code maxChunks} consecutive audio frames into one PCM blob.
     * Seq / sample-rate headers should use the last frame in the batch.
     */
    public Optional<Frame> getBatch(String sessionId, String source, long afterSeq, int maxChunks) {
        String key = key(sessionId, source);
        int limit = Math.max(1, Math.min(maxChunks, 8));
        if (isAudioSource(source)) {
            Deque<Frame> queue = audioQueues.get(key);
            if (queue == null) {
                return Optional.empty();
            }
            synchronized (queue) {
                while (!queue.isEmpty() && queue.peekFirst().seq() <= afterSeq) {
                    queue.pollFirst();
                }
                // Only skip-ahead when badly behind — avoid chopping mid-speech.
                while (queue.size() > Math.max(limit * 2, 10)) {
                    queue.pollFirst();
                }
                if (queue.isEmpty()) {
                    return Optional.empty();
                }
                ByteArrayOutputStream merged = new ByteArrayOutputStream();
                Frame last = null;
                int taken = 0;
                while (!queue.isEmpty() && taken < limit) {
                    Frame next = queue.pollFirst();
                    if (next == null) {
                        break;
                    }
                    merged.writeBytes(next.jpeg());
                    last = next;
                    taken++;
                }
                if (last == null || merged.size() == 0) {
                    return Optional.empty();
                }
                return Optional.of(new Frame(
                        last.seq(),
                        merged.toByteArray(),
                        last.width(),
                        last.height(),
                        last.capturedAtMs()
                ));
            }
        }
        Frame frame = latest.get(key);
        if (frame == null || frame.seq() <= afterSeq) {
            return Optional.empty();
        }
        return Optional.of(frame);
    }

    public void clear(String sessionId) {
        String prefix = sessionId + ":";
        latest.keySet().removeIf(k -> k.startsWith(prefix));
        audioQueues.keySet().removeIf(k -> k.startsWith(prefix));
        sequences.keySet().removeIf(k -> k.startsWith(prefix));
    }

    private static boolean isAudioSource(String source) {
        if (source == null || source.isBlank()) {
            return false;
        }
        String s = source.toLowerCase();
        return s.contains("mic") || s.equals("audio") || s.equals("pc-mic") || s.equals("phone-mic");
    }

    private static String key(String sessionId, String source) {
        return sessionId + ":" + (source == null || source.isBlank() ? "screen" : source);
    }
}
