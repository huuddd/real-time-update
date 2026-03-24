package com.example.realtime.presence;

import com.example.realtime.pubsub.RedisPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service quản lý Presence — track ai đang online.
 *
 * Có 2 cơ chế detect offline:
 * 1. SessionDisconnectEvent → graceful disconnect → offline ngay
 * 2. Heartbeat timeout → ungraceful disconnect → offline sau 60s
 *
 * Data structure:
 *   onlineUsers: ConcurrentHashMap<username, UserPresence>
 *   sessionToUser: ConcurrentHashMap<sessionId, username>  (reverse lookup)
 */
@Service
public class PresenceService {

    private static final Logger log = LoggerFactory.getLogger(PresenceService.class);

    /** Client gửi heartbeat mỗi 30s, server timeout sau 60s (miss 2 lần = offline) */
    private static final long HEARTBEAT_TIMEOUT_MS = 60_000;

    private final SimpMessagingTemplate messagingTemplate;
    private final RedisPublisher redisPublisher;
    private final ObjectMapper objectMapper;

    /** Track users đang online: username → UserPresence */
    private final Map<String, UserPresence> onlineUsers = new ConcurrentHashMap<>();

    /** Reverse lookup: sessionId → username (để tìm user khi disconnect event chỉ có sessionId) */
    private final Map<String, String> sessionToUser = new ConcurrentHashMap<>();

    public PresenceService(SimpMessagingTemplate messagingTemplate,
                           RedisPublisher redisPublisher,
                           ObjectMapper objectMapper) {
        this.messagingTemplate = messagingTemplate;
        this.redisPublisher = redisPublisher;
        this.objectMapper = objectMapper;
    }

    /**
     * User đã connect — mark online.
     *
     * Gọi từ WebSocketEventListener khi nhận SessionConnectEvent.
     *
     * @param username  tên user (từ STOMP header)
     * @param sessionId WebSocket session ID
     */
    public void userConnected(String username, String sessionId) {
        if (username == null || username.isBlank()) {
            log.warn("Connect without username, sessionId={}", sessionId);
            return;
        }

        UserPresence presence = new UserPresence(username, sessionId);
        onlineUsers.put(username, presence);
        sessionToUser.put(sessionId, username);

        log.info("🟢 ONLINE: {} (session={}, total={})", username, sessionId, onlineUsers.size());

        // Broadcast presence event (local WS)
        broadcastPresenceEvent(username, PresenceEvent.EventType.ONLINE);

        // Publish tới Redis → server khác nhận và broadcast cho clients của nó
        publishPresenceToRedis(username, PresenceEvent.EventType.ONLINE);
    }

    /**
     * User đã disconnect — mark offline.
     *
     * Gọi từ WebSocketEventListener khi nhận SessionDisconnectEvent.
     *
     * @param sessionId WebSocket session ID (disconnect event chỉ có sessionId)
     */
    public void userDisconnected(String sessionId) {
        String username = sessionToUser.remove(sessionId);
        if (username == null) {
            log.debug("Disconnect for unknown session: {}", sessionId);
            return;
        }

        onlineUsers.remove(username);

        log.info("⚫ OFFLINE: {} (session={}, total={})", username, sessionId, onlineUsers.size());

        broadcastPresenceEvent(username, PresenceEvent.EventType.OFFLINE);

        // Publish tới Redis
        publishPresenceToRedis(username, PresenceEvent.EventType.OFFLINE);
    }

    /**
     * Nhận heartbeat từ user — update lastSeen.
     *
     * Client gửi SEND /app/presence.heartbeat mỗi 30s.
     * Server cập nhật timestamp để biết user vẫn alive.
     */
    public void heartbeat(String username) {
        UserPresence presence = onlineUsers.get(username);
        if (presence != null) {
            presence.heartbeat();
            log.debug("💓 Heartbeat: {} (lastSeen={})", username, presence.getLastSeen());
        } else {
            log.warn("Heartbeat from unknown user: {}", username);
        }
    }

    /**
     * Scheduled task — kiểm tra heartbeat timeout mỗi 10s.
     *
     * Nếu user không gửi heartbeat trong 60s → mark offline.
     * Xử lý case: client crash, mất mạng, mobile background.
     */
    @Scheduled(fixedRate = 10_000)
    public void checkHeartbeatTimeout() {
        List<String> expired = new ArrayList<>();

        for (Map.Entry<String, UserPresence> entry : onlineUsers.entrySet()) {
            if (entry.getValue().isExpired(HEARTBEAT_TIMEOUT_MS)) {
                expired.add(entry.getKey());
            }
        }

        for (String username : expired) {
            UserPresence presence = onlineUsers.remove(username);
            if (presence != null) {
                sessionToUser.remove(presence.getSessionId());
                log.info("⏰ TIMEOUT: {} (no heartbeat for {}s)", username, HEARTBEAT_TIMEOUT_MS / 1000);
                broadcastPresenceEvent(username, PresenceEvent.EventType.OFFLINE);

                // Publish timeout offline tới Redis
                publishPresenceToRedis(username, PresenceEvent.EventType.OFFLINE);
            }
        }
    }

    /**
     * Lấy danh sách users đang online.
     */
    public List<UserPresence> getOnlineUsers() {
        return new ArrayList<>(onlineUsers.values());
    }

    /**
     * Đếm số users online.
     */
    public int getOnlineCount() {
        return onlineUsers.size();
    }

    /**
     * Kiểm tra user có online không.
     */
    public boolean isOnline(String username) {
        return onlineUsers.containsKey(username);
    }

    /**
     * Lấy tất cả usernames đang online.
     */
    public Set<String> getOnlineUsernames() {
        return Set.copyOf(onlineUsers.keySet());
    }

    /**
     * Broadcast presence event tới /topic/presence.
     */
    private void broadcastPresenceEvent(String username, PresenceEvent.EventType eventType) {
        PresenceEvent event = new PresenceEvent(username, eventType, onlineUsers.size());
        messagingTemplate.convertAndSend("/topic/presence", event);
    }

    /**
     * Publish presence event tới Redis Pub/Sub.
     *
     * Flow: PresenceEvent → JSON → RedisPublisher → Redis channel "presence:events".
     * Server khác subscribe → nhận → broadcast WS local.
     * Chống loop: RedisSubscriber skip messages có originServerId == SERVER_ID.
     */
    private void publishPresenceToRedis(String username, PresenceEvent.EventType eventType) {
        try {
            PresenceEvent event = new PresenceEvent(username, eventType, onlineUsers.size());
            String json = objectMapper.writeValueAsString(event);
            redisPublisher.publishPresenceEvent(json);
        } catch (Exception e) {
            log.warn("Failed to publish presence event to Redis: {}", e.getMessage());
        }
    }
}
