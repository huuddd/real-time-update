package com.example.realtime.pubsub;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Redis Publisher — publish messages tới Redis channels.
 *
 * Gọi từ ChatController, PresenceService khi cần
 * propagate events tới các server instances khác.
 *
 * Channels:
 *   chat:room:{roomId}  — chat messages
 *   presence:events     — online/offline events
 *
 * Flow:
 *   ChatController.sendMessage()
 *     ├── local broadcast (SimpMessagingTemplate)
 *     └── redisPublisher.publishChatMessage(roomId, json)
 *           └── StringRedisTemplate.convertAndSend("chat:room:general", json)
 *                 └── Redis PUBLISH → tất cả subscribers nhận
 */
@Component
public class RedisPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisPublisher.class);

    private static final String CHAT_CHANNEL_PREFIX = "chat:room:";
    private static final String PRESENCE_CHANNEL = "presence:events";

    /**
     * Unique ID cho server instance này.
     *
     * Mỗi lần server start → UUID mới.
     * Dùng để chống loop: subscriber check originServerId == SERVER_ID → skip.
     */
    public static final String SERVER_ID = UUID.randomUUID().toString().substring(0, 8);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisPublisher(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        log.info("Redis Publisher initialized (SERVER_ID={})", SERVER_ID);
    }

    /**
     * Publish chat message tới Redis channel.
     *
     * @param roomId  room ID (channel = "chat:room:{roomId}")
     * @param messageJson JSON string của ChatMessage
     */
    public void publishChatMessage(String roomId, String messageJson) {
        String channel = CHAT_CHANNEL_PREFIX + roomId;
        String wrappedJson = wrapMessage(messageJson);
        if (wrappedJson != null) {
            redisTemplate.convertAndSend(channel, wrappedJson);
            log.debug("Redis PUBLISH [{}]: {}", channel, wrappedJson);
        }
    }

    /**
     * Publish presence event tới Redis channel.
     *
     * @param eventJson JSON string của PresenceEvent
     */
    public void publishPresenceEvent(String eventJson) {
        String wrappedJson = wrapMessage(eventJson);
        if (wrappedJson != null) {
            redisTemplate.convertAndSend(PRESENCE_CHANNEL, wrappedJson);
            log.debug("Redis PUBLISH [{}]: {}", PRESENCE_CHANNEL, wrappedJson);
        }
    }

    /**
     * Wrap payload với originServerId để chống loop.
     */
    private String wrapMessage(String payload) {
        try {
            RedisMessageWrapper wrapper = new RedisMessageWrapper(SERVER_ID, payload);
            return objectMapper.writeValueAsString(wrapper);
        } catch (JsonProcessingException e) {
            log.error("Failed to wrap Redis message", e);
            return null;
        }
    }
}
