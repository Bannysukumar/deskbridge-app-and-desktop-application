package com.deskbridge.backend.dto.session;

import jakarta.validation.constraints.NotBlank;

public class CreateSessionRequest {

    @NotBlank
    private String deviceId;

    private boolean requestScreen = true;
    private boolean requestInput = true;
    private boolean requestCamera = false;
    private boolean requestMicrophone = false;

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public boolean isRequestScreen() {
        return requestScreen;
    }

    public void setRequestScreen(boolean requestScreen) {
        this.requestScreen = requestScreen;
    }

    public boolean isRequestInput() {
        return requestInput;
    }

    public void setRequestInput(boolean requestInput) {
        this.requestInput = requestInput;
    }

    public boolean isRequestCamera() {
        return requestCamera;
    }

    public void setRequestCamera(boolean requestCamera) {
        this.requestCamera = requestCamera;
    }

    public boolean isRequestMicrophone() {
        return requestMicrophone;
    }

    public void setRequestMicrophone(boolean requestMicrophone) {
        this.requestMicrophone = requestMicrophone;
    }
}
