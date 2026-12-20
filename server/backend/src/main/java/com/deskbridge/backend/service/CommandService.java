package com.deskbridge.backend.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.CommandType;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DeviceCommand;
import com.deskbridge.backend.model.DeviceStatus;
import com.deskbridge.backend.repository.DeviceCommandRepository;
import com.deskbridge.backend.repository.DeviceRepository;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CommandService {

    private final DeviceCommandRepository commandRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceService deviceService;
    private final AuditService auditService;
    private final RealtimeEventPublisher eventPublisher;

    public CommandService(
            DeviceCommandRepository commandRepository,
            DeviceRepository deviceRepository,
            DeviceService deviceService,
            AuditService auditService,
            RealtimeEventPublisher eventPublisher
    ) {
        this.commandRepository = commandRepository;
        this.deviceRepository = deviceRepository;
        this.deviceService = deviceService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    public DeviceCommand issue(String userId, String deviceId, CommandType type) {
        Device device = deviceService.requireOwned(userId, deviceId);
        if (type == CommandType.WAKE_ON_LAN
                && (device.getWolMacAddress() == null || device.getWolMacAddress().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WOL_NOT_CONFIGURED",
                    "Wake-on-LAN MAC address is not configured for this device");
        }
        DeviceCommand command = new DeviceCommand();
        command.setDeviceId(deviceId);
        command.setRequesterUserId(userId);
        command.setType(type);
        command.setStatus("PENDING");
        command = commandRepository.save(command);
        auditService.record(userId, "COMMAND_ISSUED", "command", command.getId(),
                Map.of("type", type.name(), "deviceId", deviceId));
        eventPublisher.publishToDevice(deviceId, "command.request", Map.of(
                "commandId", command.getId(),
                "type", type.name(),
                "wolMacAddress", device.getWolMacAddress() == null ? "" : device.getWolMacAddress()
        ));
        return command;
    }

    public List<DeviceCommand> pendingForDevice(String deviceId, String deviceKey) {
        requireDeviceKey(deviceId, deviceKey);
        return commandRepository.findByDeviceIdAndStatusOrderByCreatedAtAsc(deviceId, "PENDING");
    }

    public DeviceCommand complete(String deviceId, String deviceKey, String commandId, boolean success, String details) {
        requireDeviceKey(deviceId, deviceKey);
        DeviceCommand command = commandRepository.findById(commandId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMMAND_NOT_FOUND", "Command not found"));
        if (!deviceId.equals(command.getDeviceId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "COMMAND_FORBIDDEN", "Command device mismatch");
        }
        command.setStatus(success ? "COMPLETED" : "FAILED");
        command.setDetails(details);
        command.setCompletedAt(Instant.now());
        return commandRepository.save(command);
    }

    private Device requireDeviceKey(String deviceId, String deviceKey) {
        Device device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND", "Device not found"));
        if (device.getStatus() == DeviceStatus.REVOKED || !device.getDeviceKey().equals(deviceKey)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEVICE_UNAUTHORIZED", "Device credentials invalid");
        }
        return device;
    }
}
