package com.deskbridge.backend.dto.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class PairingCompleteRequest {

    @NotBlank
    @Size(min = 6, max = 12)
    private String pairingCode;

    @NotBlank
    @Size(max = 80)
    private String name;

    @Size(max = 120)
    private String hostname;

    @Size(max = 80)
    private String osVersion;

    @Size(max = 40)
    private String agentVersion;

    @Size(max = 32)
    private String wolMacAddress;

    public String getPairingCode() {
        return pairingCode;
    }

    public void setPairingCode(String pairingCode) {
        this.pairingCode = pairingCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getHostname() {
        return hostname;
    }

    public void setHostname(String hostname) {
        this.hostname = hostname;
    }

    public String getOsVersion() {
        return osVersion;
    }

    public void setOsVersion(String osVersion) {
        this.osVersion = osVersion;
    }

    public String getAgentVersion() {
        return agentVersion;
    }

    public void setAgentVersion(String agentVersion) {
        this.agentVersion = agentVersion;
    }

    public String getWolMacAddress() {
        return wolMacAddress;
    }

    public void setWolMacAddress(String wolMacAddress) {
        this.wolMacAddress = wolMacAddress;
    }
}
