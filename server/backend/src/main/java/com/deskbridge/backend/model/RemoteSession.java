package com.deskbridge.backend.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "remote_sessions")
@CompoundIndex(name = "user_created_idx", def = "{'requesterUserId': 1, 'createdAt': -1}")
public class RemoteSession {

    @Id
    private String id;

    @Indexed
    private String deviceId;

    @Indexed
    private String ownerId;

    @Indexed
    private String requesterUserId;

    private SessionStatus status = SessionStatus.REQUESTED;
    private boolean screenAuthorized = false;
    private boolean inputAuthorized = false;
    private boolean cameraAuthorized = false;
    private boolean microphoneAuthorized = false;
    private String terminateReason;
    private Instant createdAt = Instant.now();
    private Instant approvedAt;
    private Instant startedAt;
    private Instant endedAt;
    private Instant expiresAt;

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

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getRequesterUserId() {
        return requesterUserId;
    }

    public void setRequesterUserId(String requesterUserId) {
        this.requesterUserId = requesterUserId;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
    }

    public boolean isScreenAuthorized() {
        return screenAuthorized;
    }

    public void setScreenAuthorized(boolean screenAuthorized) {
        this.screenAuthorized = screenAuthorized;
    }

    public boolean isInputAuthorized() {
        return inputAuthorized;
    }

    public void setInputAuthorized(boolean inputAuthorized) {
        this.inputAuthorized = inputAuthorized;
    }

    public boolean isCameraAuthorized() {
        return cameraAuthorized;
    }

    public void setCameraAuthorized(boolean cameraAuthorized) {
        this.cameraAuthorized = cameraAuthorized;
    }

    public boolean isMicrophoneAuthorized() {
        return microphoneAuthorized;
    }

    public void setMicrophoneAuthorized(boolean microphoneAuthorized) {
        this.microphoneAuthorized = microphoneAuthorized;
    }

    public String getTerminateReason() {
        return terminateReason;
    }

    public void setTerminateReason(String terminateReason) {
        this.terminateReason = terminateReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
