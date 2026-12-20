package com.deskbridge.backend.dto.session;

public class SessionDecisionRequest {

    private boolean allowScreen = true;
    private boolean allowInput = true;
    private boolean allowCamera = false;
    private boolean allowMicrophone = false;
    private String reason;

    public boolean isAllowScreen() {
        return allowScreen;
    }

    public void setAllowScreen(boolean allowScreen) {
        this.allowScreen = allowScreen;
    }

    public boolean isAllowInput() {
        return allowInput;
    }

    public void setAllowInput(boolean allowInput) {
        this.allowInput = allowInput;
    }

    public boolean isAllowCamera() {
        return allowCamera;
    }

    public void setAllowCamera(boolean allowCamera) {
        this.allowCamera = allowCamera;
    }

    public boolean isAllowMicrophone() {
        return allowMicrophone;
    }

    public void setAllowMicrophone(boolean allowMicrophone) {
        this.allowMicrophone = allowMicrophone;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
