package com.deskbridge.backend.websocket;

import java.util.Map;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

@Controller
public class SignalingController {

    private final RealtimeEventPublisher eventPublisher;

    public SignalingController(RealtimeEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @MessageMapping("/sessions/{sessionId}/signal")
    public void signal(@DestinationVariable String sessionId, @Payload Map<String, Object> message) {
        String type = String.valueOf(message.getOrDefault("type", "unknown"));
        eventPublisher.publishSignal(sessionId, "webrtc." + type, message);
    }
}
