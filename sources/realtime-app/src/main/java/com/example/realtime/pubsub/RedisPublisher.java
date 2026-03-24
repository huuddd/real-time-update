package com.example.realtime.pubsub;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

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

    private final StringRedisTemplate redisTemplate;

    public RedisPublisher(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Publish chat message tới Redis channel.
     *
     * @param roomId  room ID (channel = "chat:room:{roomId}")
     * @param messageJson JSON string của ChatMessage
     */
    public void publishChatMessage(String roomId, String messageJson) {
        String channel = CHAT_CHANNEL_PREFIX + roomId;
        redisTemplate.convertAndSend(channel, messageJson);
        log.debug("Redis PUBLISH [{}]: {}", channel, messageJson);
    }

    /**
     * Publish presence event tới Redis channel.
     *
     * @param eventJson JSON string của PresenceEvent
     */
    public void publishPresenceEvent(String eventJson) {
        redisTemplate.convertAndSend(PRESENCE_CHANNEL, eventJson);
        log.debug("Redis PUBLISH [{}]: {}", PRESENCE_CHANNEL, eventJson);
    }
}
