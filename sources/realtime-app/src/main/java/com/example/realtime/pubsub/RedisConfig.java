package com.example.realtime.pubsub;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;

/**
 * Redis Pub/Sub Configuration.
 *
 * Tại sao cần Redis Pub/Sub?
 *   Single instance: broadcast tới local clients OK.
 *   Multi instance: client A trên server 1, client B trên server 2.
 *   → Server 1 broadcast chỉ tới server 1 clients.
 *   → Redis Pub/Sub: publish → Redis → tất cả servers subscribe → broadcast local.
 *
 * Channels:
 *   chat:room:{roomId}  — chat messages trong room
 *   presence:events     — online/offline events
 *
 * Components:
 *   StringRedisTemplate           → publish JSON messages
 *   RedisMessageListenerContainer → subscribe channels
 *   MessageListenerAdapter        → delegate tới handler method
 */
@Configuration
public class RedisConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisConfig.class);

    /**
     * StringRedisTemplate — dùng để PUBLISH messages tới Redis.
     *
     * StringRedisTemplate vs RedisTemplate:
     * - StringRedisTemplate: key + value đều String → dễ dùng cho JSON
     * - RedisTemplate: generic, cần config serializer
     *
     * Spring Boot auto-config RedisConnectionFactory từ application.yml.
     */
    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    /**
     * Redis Message Listener Container — quản lý subscriptions.
     *
     * Container này:
     * 1. Kết nối Redis
     * 2. Subscribe các channels/patterns
     * 3. Khi nhận message → dispatch tới MessageListener tương ứng
     * 4. Chạy trên dedicated thread (không block main thread)
     *
     * PatternTopic("chat:room:*"):
     *   Subscribe tất cả rooms bằng pattern matching.
     *   Khi publish tới "chat:room:general" → listener nhận.
     *   Khi publish tới "chat:room:dev" → listener cũng nhận.
     *   → Không cần subscribe từng room riêng.
     */
    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            MessageListenerAdapter chatMessageListener,
            MessageListenerAdapter presenceMessageListener) {

        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);

        // Subscribe chat messages: pattern "chat:room:*"
        container.addMessageListener(chatMessageListener, new PatternTopic("chat:room:*"));

        // Subscribe presence events: topic "presence:events"
        container.addMessageListener(presenceMessageListener, new PatternTopic("presence:events"));

        log.info("Redis Pub/Sub configured: chat:room:*, presence:events");
        return container;
    }

    /**
     * Chat message listener adapter.
     *
     * MessageListenerAdapter wraps một POJO method:
     *   Khi message tới → gọi redisSubscriber.onChatMessage(message, channel)
     *
     * Adapter pattern: không cần implement MessageListener interface.
     */
    @Bean
    public MessageListenerAdapter chatMessageListener(RedisSubscriber redisSubscriber) {
        return new MessageListenerAdapter(redisSubscriber, "onChatMessage");
    }

    /**
     * Presence event listener adapter.
     *
     * Khi message tới channel "presence:events":
     *   → gọi redisSubscriber.onPresenceEvent(message, channel)
     */
    @Bean
    public MessageListenerAdapter presenceMessageListener(RedisSubscriber redisSubscriber) {
        return new MessageListenerAdapter(redisSubscriber, "onPresenceEvent");
    }
}
