package com.deskbridge.backend.dto.session;

import java.time.Instant;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.model.SessionStatus;

public class SessionResponse {

    private String id;
    private String deviceId;
    private String ownerId;
    private String requesterUserId;
    private SessionStatus status;
    private boolean screenAuthorized;
    private boolean inputAuthorized;
    private boolean cameraAuthorized;
    private boolean microphoneAuthorized;
    private Instant createdAt;
    private Instant approvedAt;
    private Instant endedAt;

    public static SessionResponse from(RemoteSession session) {
        SessionResponse response = new SessionResponse();
        response.id = session.getId();
        response.deviceId = session.getDeviceId();
        response.ownerId = session.getOwnerId();
        response.requesterUserId = session.getRequesterUserId();
        response.status = session.getStatus();
        response.screenAuthorized = session.isScreenAuthorized();
        response.inputAuthorized = session.isInputAuthorized();
        response.cameraAuthorized = session.isCameraAuthorized();
        response.microphoneAuthorized = session.isMicrophoneAuthorized();
        response.createdAt = session.getCreatedAt();
        response.approvedAt = session.getApprovedAt();
        response.endedAt = session.getEndedAt();
        return response;
    }

    public String getId() {
        return id;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getRequesterUserId() {
        return requesterUserId;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public boolean isScreenAuthorized() {
        return screenAuthorized;
    }

    public boolean isInputAuthorized() {
        return inputAuthorized;
    }

    public boolean isCameraAuthorized() {
        return cameraAuthorized;
    }

    public boolean isMicrophoneAuthorized() {
        return microphoneAuthorized;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
