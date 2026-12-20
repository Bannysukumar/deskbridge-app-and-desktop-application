package com.deskbridge.backend.controller;

import java.util.List;
import java.util.Map;
import com.deskbridge.backend.dto.device.DeviceRegisterRequest;
import com.deskbridge.backend.dto.device.DeviceResponse;
import com.deskbridge.backend.dto.device.PairingCompleteRequest;
import com.deskbridge.backend.dto.device.PairingStartResponse;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.DeviceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping("/register")
    public ResponseEntity<DeviceResponse> register(@Valid @RequestBody DeviceRegisterRequest request) {
        return ResponseEntity.ok(deviceService.register(SecurityUtils.currentUserId(), request));
    }

    @GetMapping
    public ResponseEntity<List<DeviceResponse>> list() {
        return ResponseEntity.ok(deviceService.listOwned(SecurityUtils.currentUserId()));
    }

    @GetMapping("/{deviceId}")
    public ResponseEntity<DeviceResponse> get(@PathVariable String deviceId) {
        return ResponseEntity.ok(deviceService.getOwned(SecurityUtils.currentUserId(), deviceId));
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Void> revoke(@PathVariable String deviceId) {
        deviceService.revoke(SecurityUtils.currentUserId(), deviceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pairing/start")
    public ResponseEntity<PairingStartResponse> startPairing() {
        return ResponseEntity.ok(deviceService.startPairing(SecurityUtils.currentUserId()));
    }

    @PostMapping("/pairing/complete")
    public ResponseEntity<DeviceResponse> completePairing(@Valid @RequestBody PairingCompleteRequest request) {
        return ResponseEntity.ok(deviceService.completePairing(request));
    }

    @PostMapping("/{deviceId}/heartbeat")
    public ResponseEntity<DeviceResponse> heartbeat(
            @PathVariable String deviceId,
            @RequestHeader("X-Device-Key") String deviceKey,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(deviceService.heartbeat(deviceId, deviceKey, request.getRemoteAddr()));
    }

    @PostMapping("/{deviceId}/unattended")
    public ResponseEntity<DeviceResponse> setUnattended(
            @PathVariable String deviceId,
            @RequestBody Map<String, Object> body,
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey
    ) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"))
                || "true".equalsIgnoreCase(String.valueOf(body.getOrDefault("enabled", "false")));
        if (deviceKey != null && !deviceKey.isBlank()) {
            return ResponseEntity.ok(deviceService.setUnattendedByDeviceKey(deviceId, deviceKey, enabled));
        }
        return ResponseEntity.ok(deviceService.setUnattended(SecurityUtils.currentUserId(), deviceId, enabled));
    }

    @GetMapping("/{deviceId}/status")
    public ResponseEntity<Map<String, Object>> status(@PathVariable String deviceId) {
        DeviceResponse device = deviceService.getOwned(SecurityUtils.currentUserId(), deviceId);
        return ResponseEntity.ok(Map.of(
                "deviceId", device.getId(),
                "status", device.getStatus(),
                "lastSeenAt", device.getLastSeenAt() == null ? "" : device.getLastSeenAt().toString()
        ));
    }
}
