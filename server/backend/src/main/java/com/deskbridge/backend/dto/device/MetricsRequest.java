package com.deskbridge.backend.dto.device;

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
}
