package com.example.realtime.pubsub;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis Subscriber — nhận messages từ Redis channels và broadcast qua WebSocket.
 *
 * Khi Redis nhận message từ publisher (server khác):
 * 1. RedisMessageListenerContainer dispatch tới method tương ứng
 * 2. Method parse channel name → extract roomId
 * 3. Broadcast qua SimpMessagingTemplate → WebSocket clients local
 *
 * Lưu ý QUAN TRỌNG — Tránh loop:
 *   Server 1 nhận WS message → publish Redis → Server 2 nhận Redis → broadcast WS local
 *   Nhưng Server 1 cũng subscribe Redis → nhận lại chính message mình publish!
 *   → Cần mechanism chống loop (xem ChatController task 4.2)
 *
 * Methods:
 *   onChatMessage(String message, String channel)     — từ chat:room:*
 *   onPresenceEvent(String message, String channel)   — từ presence:events
 */
@Component
public class RedisSubscriber {

    private static final Logger log = LoggerFactory.getLogger(RedisSubscriber.class);

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public RedisSubscriber(SimpMessagingTemplate messagingTemplate, ObjectMapper objectMapper) {
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Handle chat message từ Redis.
     *
     * Được gọi bởi MessageListenerAdapter khi nhận message từ pattern "chat:room:*".
     *
     * @param message JSON string của ChatMessage
     * @param channel Redis channel name, e.g. "chat:room:general"
     */
    public void onChatMessage(String message, String channel) {
        // Extract roomId từ channel: "chat:room:general" → "general"
        String roomId = channel.replace("chat:room:", "");

        log.debug("Redis SUBSCRIBE [{}]: {}", channel, message);

        // Unwrap để check originServerId — chống loop
        String payload = unwrapAndCheck(message);
        if (payload == null) return;  // message từ chính server này → skip

        // Broadcast tới WebSocket subscribers local
        messagingTemplate.convertAndSend("/topic/room/" + roomId, payload);
    }

    /**
     * Handle presence event từ Redis.
     *
     * Được gọi bởi MessageListenerAdapter khi nhận message từ "presence:events".
     *
     * @param message JSON string của PresenceEvent
     * @param channel Redis channel name: "presence:events"
     */
    public void onPresenceEvent(String message, String channel) {
        log.debug("Redis SUBSCRIBE [{}]: {}", channel, message);

        // Unwrap để check originServerId — chống loop
        String payload = unwrapAndCheck(message);
        if (payload == null) return;  // message từ chính server này → skip

        // Broadcast tới WebSocket subscribers local
        messagingTemplate.convertAndSend("/topic/presence", payload);
    }

    /**
     * Unwrap RedisMessageWrapper và check origin server.
     *
     * @param wrappedJson JSON của RedisMessageWrapper
     * @return payload nếu message từ server khác, null nếu từ chính server này (skip)
     */
    private String unwrapAndCheck(String wrappedJson) {
        try {
            RedisMessageWrapper wrapper = objectMapper.readValue(wrappedJson, RedisMessageWrapper.class);

            // Chống loop: skip message từ chính server này
            if (RedisPublisher.SERVER_ID.equals(wrapper.getOriginServerId())) {
                log.debug("Skip own message (serverId={})", wrapper.getOriginServerId());
                return null;
            }

            log.debug("Received from server={}, payload={}", wrapper.getOriginServerId(), wrapper.getPayload());
            return wrapper.getPayload();
        } catch (Exception e) {
            log.warn("Failed to unwrap Redis message, broadcasting raw: {}", e.getMessage());
            return wrappedJson;  // fallback: broadcast raw message
        }
    }
}
