package com.deskbridge.backend.dto.device;

import java.util.ArrayList;
import java.util.List;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class MetricsRequest {

    @Min(0)
    @Max(100)
    private double cpuPercent;

    @Min(0)
    @Max(100)
    private double ramUsedPercent;

    @Min(0)
    @Max(100)
    private double diskUsedPercent;

    @Min(0)
    private double networkSendMbps;

    @Min(0)
    private double networkRecvMbps;

    private Double batteryPercent;
    private Boolean batteryCharging;
    private List<DiskMetricsDto> disks = new ArrayList<>();
    private String networkType;
    private String wifiSsid;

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
}
