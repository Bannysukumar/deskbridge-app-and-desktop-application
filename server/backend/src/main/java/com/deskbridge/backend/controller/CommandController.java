package com.deskbridge.backend.controller;

import java.util.List;
import java.util.Map;
import com.deskbridge.backend.model.CommandType;
import com.deskbridge.backend.model.DeviceCommand;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.CommandService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/devices/{deviceId}/commands")
public class CommandController {

    private final CommandService commandService;

    public CommandController(CommandService commandService) {
        this.commandService = commandService;
    }

    @PostMapping("/lock")
    public ResponseEntity<Map<String, Object>> lock(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.LOCK));
    }

    @PostMapping("/shutdown")
    public ResponseEntity<Map<String, Object>> shutdown(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.SHUTDOWN));
    }

    @PostMapping("/restart")
    public ResponseEntity<Map<String, Object>> restart(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.RESTART));
    }

    @PostMapping("/sleep")
    public ResponseEntity<Map<String, Object>> sleep(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.SLEEP));
    }

    @PostMapping("/hibernate")
    public ResponseEntity<Map<String, Object>> hibernate(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.HIBERNATE));
    }

    @PostMapping("/wol")
    public ResponseEntity<Map<String, Object>> wol(@PathVariable String deviceId) {
        return ok(commandService.issue(SecurityUtils.currentUserId(), deviceId, CommandType.WAKE_ON_LAN));
    }

    @PostMapping("/keyboard-backlight-on")
    public ResponseEntity<Map<String, Object>> keyboardBacklightOn(@PathVariable String deviceId) {
        return ok(commandService.issue(
                SecurityUtils.currentUserId(),
                deviceId,
                CommandType.KEYBOARD_BACKLIGHT_ON
        ));
    }

    @GetMapping("/pending")
    public ResponseEntity<List<DeviceCommand>> pending(
            @PathVariable String deviceId,
            @RequestHeader("X-Device-Key") String deviceKey
    ) {
        return ResponseEntity.ok(commandService.pendingForDevice(deviceId, deviceKey));
    }

    @PostMapping("/{commandId}/complete")
    public ResponseEntity<DeviceCommand> complete(
            @PathVariable String deviceId,
            @PathVariable String commandId,
            @RequestHeader("X-Device-Key") String deviceKey,
            @RequestBody Map<String, Object> body
    ) {
        boolean success = !Boolean.FALSE.equals(body.get("success"));
        String details = String.valueOf(body.getOrDefault("details", ""));
        return ResponseEntity.ok(commandService.complete(deviceId, deviceKey, commandId, success, details));
    }

    private ResponseEntity<Map<String, Object>> ok(DeviceCommand command) {
        return ResponseEntity.ok(Map.of(
                "commandId", command.getId(),
                "type", command.getType().name(),
                "status", command.getStatus()
        ));
    }
}
