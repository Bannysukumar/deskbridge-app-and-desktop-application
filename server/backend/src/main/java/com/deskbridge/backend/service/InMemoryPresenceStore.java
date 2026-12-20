package com.deskbridge.backend.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryPresenceStore implements PresenceStore {

    private final Map<String, Instant> onlineUntil = new ConcurrentHashMap<>();
    private final Map<String, PairingEntry> pairings = new ConcurrentHashMap<>();

    @Override
    public void markOnline(String deviceId) {
        onlineUntil.put(deviceId, Instant.now().plusSeconds(90));
    }

    @Override
    public void markOffline(String deviceId) {
        onlineUntil.remove(deviceId);
    }

    @Override
    public boolean isOnline(String deviceId) {
        Instant until = onlineUntil.get(deviceId);
        return until != null && until.isAfter(Instant.now());
    }

    @Override
    public Optional<String> getPairingOwner(String pairingCode) {
        PairingEntry entry = pairings.get(pairingCode);
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            return Optional.empty();
        }
        return Optional.of(entry.ownerId());
    }

    @Override
    public void storePairingCode(String pairingCode, String ownerId, Duration ttl) {
        pairings.put(pairingCode, new PairingEntry(ownerId, Instant.now().plus(ttl)));
    }

    @Override
    public void clearPairingCode(String pairingCode) {
        pairings.remove(pairingCode);
    }

    private record PairingEntry(String ownerId, Instant expiresAt) {
    }
}
