package com.example.realtime.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Cấu hình WebSocket + STOMP Message Broker.
 *
 * Kiến trúc:
 *   Client ──STOMP──► /app/**      → @MessageMapping (Controller xử lý)
 *   Client ◄─STOMP── /topic/**    → Simple Broker (broadcast)
 *   Client ◄─STOMP── /queue/**    → Simple Broker (point-to-point)
 *
 * Endpoint:
 *   ws://localhost:8080/ws/chat    → WebSocket connection
 *   http://localhost:8080/ws/chat  → SockJS fallback (long-polling, xhr-streaming)
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /**
     * Đăng ký STOMP endpoint.
     *
     * - /ws/chat: endpoint để client connect WebSocket
     * - withSockJS(): fallback cho browser cũ không hỗ trợ WebSocket
     *   (tự động dùng xhr-streaming hoặc long-polling)
     * - setAllowedOriginPatterns("*"): cho phép mọi origin (dev only!)
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Endpoint chính — pure WebSocket
        registry.addEndpoint("/ws/chat")
                .setAllowedOriginPatterns("*");

        // Endpoint với SockJS fallback — cho browser cũ
        registry.addEndpoint("/ws/chat")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }

    /**
     * Cấu hình Message Broker.
     *
     * 1. enableSimpleBroker("/topic", "/queue"):
     *    - Dùng in-memory broker (SimpleBroker) của Spring
     *    - /topic = broadcast tới nhiều subscribers (chat room)
     *    - /queue = gửi cho 1 user cụ thể (private message)
     *    - Heartbeat: server gửi ping mỗi 10s, expect client pong mỗi 10s
     *
     * 2. setApplicationDestinationPrefixes("/app"):
     *    - Message gửi tới /app/... sẽ được route tới @MessageMapping
     *    - Ví dụ: client SEND /app/chat.send/room1
     *             → @MessageMapping("/chat.send/{roomId}")
     *
     * 3. setUserDestinationPrefix("/user"):
     *    - Cho phép gửi message tới user cụ thể
     *    - Ví dụ: /user/{username}/queue/notifications
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(new long[]{10000, 10000})  // server-to-client, client-to-server (ms)
                .setTaskScheduler(createTaskScheduler());

        registry.setApplicationDestinationPrefixes("/app");

        registry.setUserDestinationPrefix("/user");
    }

    /**
     * TaskScheduler cần thiết cho heartbeat.
     * SimpleBroker cần scheduler để gửi heartbeat frames định kỳ.
     */
    private org.springframework.scheduling.TaskScheduler createTaskScheduler() {
        org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler scheduler =
                new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("ws-heartbeat-");
        scheduler.initialize();
        return scheduler;
    }
}
