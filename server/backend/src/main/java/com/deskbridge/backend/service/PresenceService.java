package com.deskbridge.backend.service;

import java.time.Duration;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class PresenceService {

    private final PresenceStore presenceStore;

    public PresenceService(PresenceStore presenceStore) {
        this.presenceStore = presenceStore;
    }

    public void markOnline(String deviceId) {
        presenceStore.markOnline(deviceId);
    }

    public void markOffline(String deviceId) {
        presenceStore.markOffline(deviceId);
    }

    public boolean isOnline(String deviceId) {
        return presenceStore.isOnline(deviceId);
    }

    public Optional<String> getPairingOwner(String pairingCode) {
        return presenceStore.getPairingOwner(pairingCode);
    }

    public void storePairingCode(String pairingCode, String ownerId, Duration ttl) {
        presenceStore.storePairingCode(pairingCode, ownerId, ttl);
    }

    public void clearPairingCode(String pairingCode) {
        presenceStore.clearPairingCode(pairingCode);
    }
}
