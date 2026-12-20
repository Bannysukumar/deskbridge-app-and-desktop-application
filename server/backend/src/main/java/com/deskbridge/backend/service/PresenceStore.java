package com.deskbridge.backend.service;

import java.time.Duration;
import java.util.Optional;

public interface PresenceStore {
    void markOnline(String deviceId);
    void markOffline(String deviceId);
    boolean isOnline(String deviceId);
    Optional<String> getPairingOwner(String pairingCode);
    void storePairingCode(String pairingCode, String ownerId, Duration ttl);
    void clearPairingCode(String pairingCode);
}
