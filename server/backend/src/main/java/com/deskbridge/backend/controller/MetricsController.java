package com.deskbridge.backend.controller;

import java.util.Map;
import com.deskbridge.backend.dto.device.MetricsRequest;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DeviceMetrics;
import com.deskbridge.backend.model.DeviceStatus;
import com.deskbridge.backend.repository.DeviceMetricsRepository;
import com.deskbridge.backend.repository.DeviceRepository;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.DeviceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/devices/{deviceId}/metrics")
public class MetricsController {

    private final DeviceMetricsRepository metricsRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceService deviceService;

    public MetricsController(
            DeviceMetricsRepository metricsRepository,
            DeviceRepository deviceRepository,
            DeviceService deviceService
    ) {
        this.metricsRepository = metricsRepository;
        this.deviceRepository = deviceRepository;
        this.deviceService = deviceService;
    }

    @PostMapping
    public ResponseEntity<DeviceMetrics> publish(
            @PathVariable String deviceId,
            @RequestHeader("X-Device-Key") String deviceKey,
            @Valid @RequestBody MetricsRequest request
    ) {
        Device device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND", "Device not found"));
        if (device.getStatus() == DeviceStatus.REVOKED || !device.getDeviceKey().equals(deviceKey)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEVICE_UNAUTHORIZED", "Device credentials invalid");
        }
        DeviceMetrics metrics = new DeviceMetrics();
        metrics.setDeviceId(deviceId);
        metrics.setCpuPercent(request.getCpuPercent());
        metrics.setRamUsedPercent(request.getRamUsedPercent());
        metrics.setDiskUsedPercent(request.getDiskUsedPercent());
        metrics.setNetworkSendMbps(request.getNetworkSendMbps());
        metrics.setNetworkRecvMbps(request.getNetworkRecvMbps());
        metrics.setBatteryPercent(request.getBatteryPercent());
        metrics.setBatteryCharging(request.getBatteryCharging());
        metrics.setDisks(request.getDisks());
        metrics.setNetworkType(request.getNetworkType());
        metrics.setWifiSsid(request.getWifiSsid());
        return ResponseEntity.ok(metricsRepository.save(metrics));
    }

    @GetMapping("/latest")
    public ResponseEntity<?> latest(@PathVariable String deviceId) {
        deviceService.requireOwned(SecurityUtils.currentUserId(), deviceId);
        return metricsRepository.findFirstByDeviceIdOrderByCreatedAtDesc(deviceId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(Map.of("deviceId", deviceId, "status", "NO_DATA")));
    }
}
