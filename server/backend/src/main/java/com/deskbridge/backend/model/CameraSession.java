package com.deskbridge.backend.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "camera_sessions")
public class CameraSession {

    @Id
    private String id;

    @Indexed
    private String deviceId;

    @Indexed
    private String remoteSessionId;

    @Indexed
    private String requesterUserId;

    private String status = "REQUESTED"; // REQUESTED, APPROVED, REJECTED, ACTIVE, TERMINATED
    private boolean microphoneRequested;
    private Instant createdAt = Instant.now();
    private Instant decidedAt;
    private Instant endedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public String getRemoteSessionId() {
        return remoteSessionId;
    }

    public void setRemoteSessionId(String remoteSessionId) {
        this.remoteSessionId = remoteSessionId;
    }

    public String getRequesterUserId() {
        return requesterUserId;
    }

    public void setRequesterUserId(String requesterUserId) {
        this.requesterUserId = requesterUserId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isMicrophoneRequested() {
        return microphoneRequested;
    }

    public void setMicrophoneRequested(boolean microphoneRequested) {
        this.microphoneRequested = microphoneRequested;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }
}
