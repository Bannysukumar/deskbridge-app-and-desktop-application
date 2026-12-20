package com.deskbridge.backend.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "device_metrics")
public class DeviceMetrics {

    @Id
    private String id;

    @Indexed
    private String deviceId;

    private double cpuPercent;
    private double ramUsedPercent;
    private double diskUsedPercent;
    private double networkSendMbps;
    private double networkRecvMbps;
    private Instant createdAt = Instant.now();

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

    public double getCpuPercent() {
        return cpuPercent;
    }

    public void setCpuPercent(double cpuPercent) {
        this.cpuPercent = cpuPercent;
    }

    public double getRamUsedPercent() {
        return ramUsedPercent;
    }

    public void setRamUsedPercent(double ramUsedPercent) {
        this.ramUsedPercent = ramUsedPercent;
    }

    public double getDiskUsedPercent() {
        return diskUsedPercent;
    }

    public void setDiskUsedPercent(double diskUsedPercent) {
        this.diskUsedPercent = diskUsedPercent;
    }

    public double getNetworkSendMbps() {
        return networkSendMbps;
    }

    public void setNetworkSendMbps(double networkSendMbps) {
        this.networkSendMbps = networkSendMbps;
    }

    public double getNetworkRecvMbps() {
        return networkRecvMbps;
    }

    public void setNetworkRecvMbps(double networkRecvMbps) {
        this.networkRecvMbps = networkRecvMbps;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
