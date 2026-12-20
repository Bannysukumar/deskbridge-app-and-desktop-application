package com.deskbridge.backend.controller;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.deskbridge.backend.config.DeskBridgeProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/webrtc")
public class WebrtcController {

    private final DeskBridgeProperties properties;

    public WebrtcController(DeskBridgeProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/ice-servers")
    public ResponseEntity<Map<String, Object>> iceServers() {
        List<String> stun = split(properties.getWebrtc().getStunUrls());
        List<String> turn = split(properties.getWebrtc().getTurnUrls());

        Map<String, Object> stunServer = Map.of("urls", stun);
        Map<String, Object> response = new HashMap<>();
        response.put("iceServers", turn.isEmpty()
                ? List.of(stunServer)
                : List.of(
                        stunServer,
                        Map.of(
                                "urls", turn,
                                "username", properties.getWebrtc().getTurnUsername(),
                                "credential", properties.getWebrtc().getTurnPassword()
                        )
                ));
        return ResponseEntity.ok(response);
    }

    private List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
