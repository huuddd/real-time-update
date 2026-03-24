package com.example.realtime.presence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * Listener cho WebSocket session events.
 *
 * Detect khi user connect/disconnect qua STOMP:
 *
 * 1. SessionConnectEvent:
 *    - Client gửi CONNECT frame với header "username"
 *    - Extract username → gọi presenceService.userConnected()
 *
 * 2. SessionDisconnectEvent:
 *    - Client gửi DISCONNECT frame hoặc TCP connection đóng
 *    - Extract sessionId → gọi presenceService.userDisconnected()
 *
 * Lưu ý:
 * - SessionDisconnectEvent chỉ fire khi Spring detect connection đóng
 * - Ungraceful disconnect (mất mạng) → event fire SAU KHI TCP timeout
 * - Vì vậy cần thêm application-level heartbeat (xem PresenceService)
 *
 * Client CONNECT frame ví dụ:
 *   CONNECT
 *   accept-version:1.2
 *   host:localhost
 *   username:alice      ← custom native header
 */
@Component
public class WebSocketEventListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEventListener.class);

    private final PresenceService presenceService;

    public WebSocketEventListener(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    /**
     * Xử lý khi client CONNECT thành công.
     *
     * Extract username từ STOMP native header "username".
     * Trong production, sẽ lấy từ authentication principal thay vì header.
     */
    @EventListener
    public void handleSessionConnect(SessionConnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();

        // Lấy username từ native STOMP header
        String username = accessor.getFirstNativeHeader("username");

        if (username != null && !username.isBlank()) {
            log.info("WebSocket CONNECT: username={}, session={}", username, sessionId);
            presenceService.userConnected(username, sessionId);
        } else {
            log.warn("WebSocket CONNECT without username header, session={}", sessionId);
        }
    }

    /**
     * Xử lý khi client DISCONNECT.
     *
     * Có 2 case:
     * 1. Graceful: client gửi DISCONNECT frame → event fire ngay
     * 2. TCP close: connection đóng bất ngờ → event fire sau TCP timeout
     *
     * Cả 2 case đều fire SessionDisconnectEvent, chỉ khác timing.
     */
    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();

        log.info("WebSocket DISCONNECT: session={}", sessionId);
        presenceService.userDisconnected(sessionId);
    }
}
