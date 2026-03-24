package com.example.realtime.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import com.example.realtime.metrics.MetricsService;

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
    private final MetricsService metricsService;

    public ChatController(SimpMessagingTemplate messagingTemplate,
                          ChatMessageStore messageStore,
                          MetricsService metricsService) {
        this.messagingTemplate = messagingTemplate;
        this.messageStore = messageStore;
        this.metricsService = metricsService;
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

        // Broadcast tới tất cả subscribers trong room
        messagingTemplate.convertAndSend("/topic/room/" + roomId, message);

        // Record message cho metrics (messages/minute sliding window)
        metricsService.recordMessage();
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
    }
}
