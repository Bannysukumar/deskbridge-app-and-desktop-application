package com.deskbridge.backend.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.deskbridge.backend.dto.device.DeviceRegisterRequest;
import com.deskbridge.backend.dto.device.DeviceResponse;
import com.deskbridge.backend.dto.device.PairingCompleteRequest;
import com.deskbridge.backend.dto.device.PairingStartResponse;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DevicePairing;
import com.deskbridge.backend.model.DeviceStatus;
import com.deskbridge.backend.repository.DevicePairingRepository;
import com.deskbridge.backend.repository.DeviceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class DeviceService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final DeviceRepository deviceRepository;
    private final DevicePairingRepository pairingRepository;
    private final PresenceService presenceService;
    private final AuditService auditService;

    public DeviceService(
            DeviceRepository deviceRepository,
            DevicePairingRepository pairingRepository,
            PresenceService presenceService,
            AuditService auditService
    ) {
        this.deviceRepository = deviceRepository;
        this.pairingRepository = pairingRepository;
        this.presenceService = presenceService;
        this.auditService = auditService;
    }

    public DeviceResponse register(String ownerId, DeviceRegisterRequest request) {
        Device device = new Device();
        device.setOwnerId(ownerId);
        device.setDeviceKey(UUID.randomUUID().toString());
        device.setName(request.getName().trim());
        device.setHostname(request.getHostname());
        device.setOsVersion(request.getOsVersion());
        device.setAgentVersion(request.getAgentVersion());
        device.setWolMacAddress(request.getWolMacAddress());
        device.setStatus(DeviceStatus.OFFLINE);
        device = deviceRepository.save(device);
        auditService.record(ownerId, "DEVICE_REGISTERED", "device", device.getId(), Map.of("name", device.getName()));
        return DeviceResponse.from(device, true);
    }

    public List<DeviceResponse> listOwned(String ownerId) {
        return deviceRepository.findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(ownerId, DeviceStatus.REVOKED)
                .stream()
                .map(device -> {
                    if (presenceService.isOnline(device.getId()) && device.getStatus() != DeviceStatus.REVOKED) {
                        device.setStatus(DeviceStatus.ONLINE);
                    } else if (device.getStatus() != DeviceStatus.REVOKED) {
                        device.setStatus(DeviceStatus.OFFLINE);
                    }
                    return DeviceResponse.from(device);
                })
                .toList();
    }

    public DeviceResponse getOwned(String ownerId, String deviceId) {
        Device device = requireOwned(ownerId, deviceId);
        if (device.getStatus() != DeviceStatus.REVOKED) {
            device.setStatus(presenceService.isOnline(device.getId()) ? DeviceStatus.ONLINE : DeviceStatus.OFFLINE);
        }
        return DeviceResponse.from(device);
    }

    public void revoke(String ownerId, String deviceId) {
        Device device = requireOwned(ownerId, deviceId);
        device.setStatus(DeviceStatus.REVOKED);
        device.setUpdatedAt(Instant.now());
        deviceRepository.save(device);
        presenceService.markOffline(deviceId);
        auditService.record(ownerId, "DEVICE_REVOKED", "device", deviceId, Map.of());
    }

    public PairingStartResponse startPairing(String ownerId) {
        String code = randomPairingCode();
        Instant expiresAt = Instant.now().plus(Duration.ofMinutes(10));
        DevicePairing pairing = new DevicePairing();
        pairing.setOwnerId(ownerId);
        pairing.setPairingCode(code);
        pairing.setExpiresAt(expiresAt);
        pairingRepository.save(pairing);
        presenceService.storePairingCode(code, ownerId, Duration.ofMinutes(10));
        String qrPayload = "deskbridge://pair?code=" + code;
        auditService.record(ownerId, "PAIRING_STARTED", "pairing", pairing.getId(), Map.of("code", code));
        return new PairingStartResponse(code, qrPayload, expiresAt);
    }

    public DeviceResponse completePairing(PairingCompleteRequest request) {
        String code = request.getPairingCode().trim().toUpperCase(Locale.ROOT);
        DevicePairing pairing = pairingRepository.findByPairingCode(code)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PAIRING_NOT_FOUND", "Pairing code not found"));
        if (pairing.isCompleted() || pairing.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.GONE, "PAIRING_EXPIRED", "Pairing code expired or already used");
        }
        String ownerId = presenceService.getPairingOwner(code).orElse(pairing.getOwnerId());

        // Replace prior agents for the same hostname so the phone does not show duplicates.
        String hostname = request.getHostname() == null ? "" : request.getHostname().trim();
        if (!hostname.isBlank()) {
            for (Device existing : deviceRepository.findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(ownerId, DeviceStatus.REVOKED)) {
                if (hostname.equalsIgnoreCase(String.valueOf(existing.getHostname()))) {
                    existing.setStatus(DeviceStatus.REVOKED);
                    existing.setUpdatedAt(Instant.now());
                    deviceRepository.save(existing);
                    presenceService.markOffline(existing.getId());
                }
            }
        }

        Device device = new Device();
        device.setOwnerId(ownerId);
        device.setDeviceKey(UUID.randomUUID().toString());
        device.setName(request.getName().trim());
        device.setHostname(request.getHostname());
        device.setOsVersion(request.getOsVersion());
        device.setAgentVersion(request.getAgentVersion());
        device.setWolMacAddress(request.getWolMacAddress());
        // Owner's phone can start screen/input sessions without per-request desktop approve.
        device.setUnattendedAccessEnabled(true);
        device.setStatus(DeviceStatus.ONLINE);
        device.setLastSeenAt(Instant.now());
        device = deviceRepository.save(device);

        pairing.setCompleted(true);
        pairing.setCompletedAt(Instant.now());
        pairing.setDeviceId(device.getId());
        pairingRepository.save(pairing);
        presenceService.clearPairingCode(code);
        presenceService.markOnline(device.getId());
        auditService.record(ownerId, "PAIRING_COMPLETED", "device", device.getId(), Map.of("code", code));
        return DeviceResponse.from(device, true);
    }

    public DeviceResponse heartbeat(String deviceId, String deviceKey, String ip) {
        Device device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND", "Device not found"));
        if (device.getStatus() == DeviceStatus.REVOKED || !device.getDeviceKey().equals(deviceKey)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEVICE_UNAUTHORIZED", "Device credentials invalid");
        }
        device.setStatus(DeviceStatus.ONLINE);
        device.setLastSeenAt(Instant.now());
        device.setLastIp(ip);
        device.setUpdatedAt(Instant.now());
        deviceRepository.save(device);
        presenceService.markOnline(deviceId);
        return DeviceResponse.from(device);
    }

    public Device requireOwned(String ownerId, String deviceId) {
        return deviceRepository.findByIdAndOwnerId(deviceId, ownerId)
                .filter(device -> device.getStatus() != DeviceStatus.REVOKED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND", "Device not found"));
    }

    public DeviceResponse setUnattended(String ownerId, String deviceId, boolean enabled) {
        Device device = requireOwned(ownerId, deviceId);
        device.setUnattendedAccessEnabled(enabled);
        device.setUpdatedAt(Instant.now());
        deviceRepository.save(device);
        auditService.record(ownerId, enabled ? "UNATTENDED_ENABLED" : "UNATTENDED_DISABLED",
                "device", deviceId, Map.of());
        return DeviceResponse.from(device);
    }

    public DeviceResponse setUnattendedByDeviceKey(String deviceId, String deviceKey, boolean enabled) {
        Device device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND", "Device not found"));
        if (device.getStatus() == DeviceStatus.REVOKED || !device.getDeviceKey().equals(deviceKey)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEVICE_UNAUTHORIZED", "Device credentials invalid");
        }
        device.setUnattendedAccessEnabled(enabled);
        device.setUpdatedAt(Instant.now());
        deviceRepository.save(device);
        return DeviceResponse.from(device);
    }

    private String randomPairingCode() {
        int value = 100000 + RANDOM.nextInt(900000);
        return String.valueOf(value);
    }
}
