package com.deskbridge.backend.dto.device;

import java.time.Instant;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DeviceStatus;

public class DeviceResponse {

    private String id;
    private String name;
    private String hostname;
    private String osVersion;
    private String agentVersion;
    private DeviceStatus status;
    private boolean unattendedAccessEnabled;
    private String wolMacAddress;
    private Instant lastSeenAt;
    private Instant createdAt;
    /** Returned only on register/pairing complete — store securely on the agent. */
    private String deviceKey;

    public static DeviceResponse from(Device device) {
        return from(device, false);
    }

    public static DeviceResponse from(Device device, boolean includeDeviceKey) {
        DeviceResponse response = new DeviceResponse();
        response.id = device.getId();
        response.name = device.getName();
        response.hostname = device.getHostname();
        response.osVersion = device.getOsVersion();
        response.agentVersion = device.getAgentVersion();
        response.status = device.getStatus();
        response.unattendedAccessEnabled = device.isUnattendedAccessEnabled();
        response.wolMacAddress = device.getWolMacAddress();
        response.lastSeenAt = device.getLastSeenAt();
        response.createdAt = device.getCreatedAt();
        if (includeDeviceKey) {
            response.deviceKey = device.getDeviceKey();
        }
        return response;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getHostname() {
        return hostname;
    }

    public String getOsVersion() {
        return osVersion;
    }

    public String getAgentVersion() {
        return agentVersion;
    }

    public DeviceStatus getStatus() {
        return status;
    }

    public boolean isUnattendedAccessEnabled() {
        return unattendedAccessEnabled;
    }

    public String getWolMacAddress() {
        return wolMacAddress;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getDeviceKey() {
        return deviceKey;
    }
}
