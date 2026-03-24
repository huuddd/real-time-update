package com.example.realtime.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * REST controller cho Chat — fallback + history.
 *
 * Tại sao cần REST ngoài WebSocket?
 * 1. GET /rooms/{id}/messages → lấy lịch sử khi vào room
 * 2. POST /messages → fallback khi WebSocket bị disconnect
 *
 * REST dễ test hơn (curl, Postman) so với WebSocket.
 */
@RestController
@RequestMapping
public class ChatRestController {

    private static final Logger log = LoggerFactory.getLogger(ChatRestController.class);

    private final ChatMessageStore messageStore;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatRestController(ChatMessageStore messageStore,
                              SimpMessagingTemplate messagingTemplate) {
        this.messageStore = messageStore;
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Lấy lịch sử chat trong room.
     *
     * GET /rooms/{roomId}/messages?limit=50
     *
     * Dùng khi:
     * - User mới join room → cần xem messages trước đó
     * - User reconnect → cần messages bị miss
     */
    @GetMapping("/rooms/{roomId}/messages")
    public ResponseEntity<List<ChatMessage>> getMessages(
            @PathVariable String roomId,
            @RequestParam(defaultValue = "50") int limit) {

        List<ChatMessage> messages = messageStore.getMessages(roomId, limit);
        log.debug("GET /rooms/{}/messages → {} messages", roomId, messages.size());
        return ResponseEntity.ok(messages);
    }

    /**
     * Gửi message qua REST (fallback).
     *
     * POST /messages
     * Body: {"sender":"alice","content":"Hello","roomId":"room1"}
     *
     * Flow:
     * 1. Nhận message qua HTTP POST
     * 2. Lưu vào store
     * 3. Broadcast qua WebSocket (SimpMessagingTemplate)
     *
     * Dùng khi WebSocket bị disconnect nhưng vẫn muốn gửi message.
     */
    @PostMapping("/messages")
    public ResponseEntity<ChatMessage> sendMessage(@RequestBody ChatMessage message) {
        if (message.getRoomId() == null || message.getRoomId().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        message.setTimestamp(Instant.now());
        if (message.getType() == null) {
            message.setType(ChatMessage.MessageType.CHAT);
        }

        log.info("REST POST /messages [{}] {}: {}",
                message.getRoomId(), message.getSender(), message.getContent());

        // Lưu vào store
        messageStore.addMessage(message.getRoomId(), message);

        // Broadcast qua WebSocket cho clients đang connect
        messagingTemplate.convertAndSend(
                "/topic/room/" + message.getRoomId(), message);

        return ResponseEntity.ok(message);
    }
}
