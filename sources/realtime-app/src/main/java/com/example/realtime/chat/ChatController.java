package com.example.realtime.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import com.example.realtime.pubsub.RedisPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;

/**
 * WebSocket controller cho Chat.
 *
 * Flow:
 *   1. Client SEND /app/chat.send/room1 {"sender":"alice","content":"Hello"}
 *   2. Method sendMessage() được gọi
 *   3. Set timestamp + roomId
 *   4. Lưu vào in-memory store
 *   5. Broadcast tới /topic/room/room1
 *   6. Tất cả client đã SUBSCRIBE /topic/room/room1 nhận được message
 *
 * Tại sao dùng SimpMessagingTemplate thay vì @SendTo?
 *   - @SendTo("/topic/room/general") → destination cố định
 *   - Template.convertAndSend("/topic/room/" + roomId) → dynamic theo roomId
 */
@Controller
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final SimpMessagingTemplate messagingTemplate;
    private final ChatMessageStore messageStore;
    private final RedisPublisher redisPublisher;
    private final ObjectMapper objectMapper;

    public ChatController(SimpMessagingTemplate messagingTemplate,
                          ChatMessageStore messageStore,
                          RedisPublisher redisPublisher,
                          ObjectMapper objectMapper) {
        this.messagingTemplate = messagingTemplate;
        this.messageStore = messageStore;
        this.redisPublisher = redisPublisher;
        this.objectMapper = objectMapper;
    }

    /**
     * Xử lý tin nhắn chat.
     *
     * Client gửi:  SEND /app/chat.send/{roomId}
     * Server gửi:  MESSAGE /topic/room/{roomId}
     *
     * @param roomId  room mà message thuộc về (từ destination path)
     * @param message nội dung tin nhắn (deserialize từ JSON body)
     */
    @MessageMapping("/chat.send/{roomId}")
    public void sendMessage(@DestinationVariable String roomId,
                            @Payload ChatMessage message) {
        // Set metadata
        message.setRoomId(roomId);
        message.setTimestamp(Instant.now());
        if (message.getType() == null) {
            message.setType(ChatMessage.MessageType.CHAT);
        }

        log.debug("Chat [{}] {}: {}", roomId, message.getSender(), message.getContent());

        // Lưu vào in-memory store
        messageStore.addMessage(roomId, message);

        // Broadcast tới tất cả subscribers trong room (local)
        messagingTemplate.convertAndSend("/topic/room/" + roomId, message);

        // Publish tới Redis → server khác nhận và broadcast cho clients của nó
        publishToRedis(roomId, message);
    }

    /**
     * Xử lý event JOIN room.
     *
     * Client gửi:  SEND /app/chat.join/{roomId}
     * Server gửi:  MESSAGE /topic/room/{roomId} (type=JOIN)
     */
    @MessageMapping("/chat.join/{roomId}")
    public void joinRoom(@DestinationVariable String roomId,
                         @Payload ChatMessage message) {
        message.setRoomId(roomId);
        message.setTimestamp(Instant.now());
        message.setType(ChatMessage.MessageType.JOIN);
        message.setContent(message.getSender() + " joined the room");

        log.info("User {} joined room {}", message.getSender(), roomId);

        messageStore.addMessage(roomId, message);
        messagingTemplate.convertAndSend("/topic/room/" + roomId, message);

        // Publish tới Redis
        publishToRedis(roomId, message);
    }

    /**
     * Xử lý event LEAVE room.
     *
     * Client gửi:  SEND /app/chat.leave/{roomId}
     * Server gửi:  MESSAGE /topic/room/{roomId} (type=LEAVE)
     */
    @MessageMapping("/chat.leave/{roomId}")
    public void leaveRoom(@DestinationVariable String roomId,
                          @Payload ChatMessage message) {
        message.setRoomId(roomId);
        message.setTimestamp(Instant.now());
        message.setType(ChatMessage.MessageType.LEAVE);
        message.setContent(message.getSender() + " left the room");

        log.info("User {} left room {}", message.getSender(), roomId);

        messageStore.addMessage(roomId, message);
        messagingTemplate.convertAndSend("/topic/room/" + roomId, message);

        // Publish tới Redis
        publishToRedis(roomId, message);
    }

    /**
     * Publish chat message tới Redis Pub/Sub.
     *
     * Flow: serialize ChatMessage → JSON → RedisPublisher → Redis channel.
     * Server khác subscribe → nhận → broadcast WS local.
     * Chống loop: RedisSubscriber skip messages có originServerId == SERVER_ID.
     */
    private void publishToRedis(String roomId, ChatMessage message) {
        try {
            String json = objectMapper.writeValueAsString(message);
            redisPublisher.publishChatMessage(roomId, json);
        } catch (Exception e) {
            log.warn("Failed to publish chat message to Redis: {}", e.getMessage());
        }
    }
}
