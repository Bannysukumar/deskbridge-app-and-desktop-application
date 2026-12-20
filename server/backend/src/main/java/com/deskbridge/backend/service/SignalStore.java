package com.deskbridge.backend.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Service;

@Service
public class SignalStore {

    public record SignalEnvelope(long seq, String type, Map<String, Object> payload, Instant at) {
    }

    private final Map<String, CopyOnWriteArrayList<SignalEnvelope>> bySession = new ConcurrentHashMap<>();
    private final Map<String, Long> sequences = new ConcurrentHashMap<>();

    public SignalEnvelope publish(String sessionId, String type, Map<String, Object> payload) {
        long seq = sequences.merge(sessionId, 1L, Long::sum);
        SignalEnvelope envelope = new SignalEnvelope(seq, type, payload, Instant.now());
        bySession.computeIfAbsent(sessionId, key -> new CopyOnWriteArrayList<>()).add(envelope);
        trim(sessionId);
        return envelope;
    }

    public List<SignalEnvelope> poll(String sessionId, long afterSeq) {
        List<SignalEnvelope> all = bySession.getOrDefault(sessionId, new CopyOnWriteArrayList<>());
        List<SignalEnvelope> out = new ArrayList<>();
        for (SignalEnvelope envelope : all) {
            if (envelope.seq() > afterSeq) {
                out.add(envelope);
            }
        }
        return out;
    }

    private void trim(String sessionId) {
        CopyOnWriteArrayList<SignalEnvelope> list = bySession.get(sessionId);
        if (list == null) {
            return;
        }
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(10));
        list.removeIf(item -> item.at().isBefore(cutoff));
        while (list.size() > 200) {
            list.remove(0);
        }
    }
}
