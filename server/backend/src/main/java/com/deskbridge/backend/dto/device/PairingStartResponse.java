package com.deskbridge.backend.dto.device;

import java.time.Instant;

public class PairingStartResponse {

    private String pairingCode;
    private String qrPayload;
    private Instant expiresAt;

    public PairingStartResponse(String pairingCode, String qrPayload, Instant expiresAt) {
        this.pairingCode = pairingCode;
        this.qrPayload = qrPayload;
        this.expiresAt = expiresAt;
    }

    public String getPairingCode() {
        return pairingCode;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
