package com.deskbridge.backend.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.deskbridge.backend.dto.device.DiskMetricsDto;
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
    private Double batteryPercent;
    private Boolean batteryCharging;
    private List<DiskMetricsDto> disks = new ArrayList<>();
    private String networkType;
    private String wifiSsid;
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

    public Double getBatteryPercent() {
        return batteryPercent;
    }

    public void setBatteryPercent(Double batteryPercent) {
        this.batteryPercent = batteryPercent;
    }

    public Boolean getBatteryCharging() {
        return batteryCharging;
    }

    public void setBatteryCharging(Boolean batteryCharging) {
        this.batteryCharging = batteryCharging;
    }

    public List<DiskMetricsDto> getDisks() {
        return disks;
    }

    public void setDisks(List<DiskMetricsDto> disks) {
        this.disks = disks != null ? disks : new ArrayList<>();
    }

    public String getNetworkType() {
        return networkType;
    }

    public void setNetworkType(String networkType) {
        this.networkType = networkType;
    }

    public String getWifiSsid() {
        return wifiSsid;
    }

    public void setWifiSsid(String wifiSsid) {
        this.wifiSsid = wifiSsid;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
