package com.deskbridge.backend.websocket;

import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class RealtimeEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishToUser(String userId, String event, Object payload) {
        messagingTemplate.convertAndSendToUser(userId, "/queue/events", Map.of(
                "event", event,
                "payload", payload
        ));
    }

    public void publishToDevice(String deviceId, String event, Object payload) {
        messagingTemplate.convertAndSend("/topic/device." + deviceId, Map.of(
                "event", event,
                "payload", payload
        ));
    }

    public void publishSignal(String sessionId, String event, Object payload) {
        messagingTemplate.convertAndSend("/topic/session." + sessionId + ".signal", Map.of(
                "event", event,
                "payload", payload
        ));
    }
}
