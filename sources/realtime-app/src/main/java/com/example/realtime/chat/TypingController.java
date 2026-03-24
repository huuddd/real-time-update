package com.example.realtime.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controller cho Typing Indicator.
 *
 * Flow:
 *   1. Alice gõ → client throttle 500ms → SEND /app/chat.typing/room1 {typing:true}
 *   2. Server nhận → cập nhật typingUsers map → broadcast /topic/room/room1/typing
 *   3. Bob nhận event → hiển thị "Alice is typing..."
 *   4. Alice ngừng gõ → client gửi {typing:false} → Bob ẩn indicator
 *   5. Nếu Alice disconnect → server timeout 3s → tự xóa khỏi typingUsers
 *
 * Tại sao tách kênh /typing riêng?
 *   - Client subscribe selective: mobile có thể bỏ qua typing
 *   - Không trộn lẫn với chat messages
 *   - Typing event không persist, chat message có persist
 */
@Controller
@EnableScheduling
public class TypingController {

    private static final Logger log = LoggerFactory.getLogger(TypingController.class);

    /** Timeout: xóa typing state nếu không nhận event mới sau 3 giây */
    private static final long TYPING_TIMEOUT_MS = 3000;

    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Track ai đang typing trong room nào.
     * Key: "roomId:sender" → Value: timestamp lần cuối nhận typing event
     *
     * Dùng ConcurrentHashMap vì nhiều thread (WebSocket sessions) cùng truy cập.
     */
    private final Map<String, Instant> typingUsers = new ConcurrentHashMap<>();

    public TypingController(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Xử lý typing event từ client.
     *
     * Client gửi:  SEND /app/chat.typing/{roomId}
     * Server gửi:  MESSAGE /topic/room/{roomId}/typing
     *
     * @param roomId room mà user đang gõ
     * @param event  typing event (sender, typing=true/false)
     */
    @MessageMapping("/chat.typing/{roomId}")
    public void handleTyping(@DestinationVariable String roomId,
                             @Payload TypingEvent event) {
        event.setRoomId(roomId);
        event.setTimestamp(Instant.now());

        String key = roomId + ":" + event.getSender();

        if (event.isTyping()) {
            // Cập nhật timestamp — dùng cho timeout cleanup
            typingUsers.put(key, Instant.now());
            log.debug("Typing START [{}] {}", roomId, event.getSender());
        } else {
            // User ngừng gõ → xóa khỏi map
            typingUsers.remove(key);
            log.debug("Typing STOP  [{}] {}", roomId, event.getSender());
        }

        // Broadcast cho tất cả trong room
        // Client-side sẽ filter: bỏ qua event có sender == currentUser
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/typing", event);
    }

    /**
     * Cleanup typing state cho users đã timeout.
     *
     * Chạy mỗi 1 giây, kiểm tra typingUsers map:
     * - Nếu entry cũ hơn TYPING_TIMEOUT_MS → xóa + broadcast typing=false
     *
     * Tại sao cần?
     * - Client disconnect đột ngột → không gửi typing=false
     * - Tránh hiển thị "Alice is typing..." mãi mãi
     */
    @Scheduled(fixedRate = 1000)
    public void cleanupExpiredTyping() {
        Instant cutoff = Instant.now().minusMillis(TYPING_TIMEOUT_MS);

        // Dùng Set copy để tránh ConcurrentModificationException
        Set<Map.Entry<String, Instant>> entries = Set.copyOf(typingUsers.entrySet());

        for (Map.Entry<String, Instant> entry : entries) {
            if (entry.getValue().isBefore(cutoff)) {
                String key = entry.getKey();
                typingUsers.remove(key);

                // Parse roomId và sender từ key "roomId:sender"
                String[] parts = key.split(":", 2);
                String roomId = parts[0];
                String sender = parts[1];

                log.debug("Typing TIMEOUT [{}] {}", roomId, sender);

                // Broadcast typing=false cho room
                TypingEvent stopEvent = new TypingEvent(sender, roomId, false);
                messagingTemplate.convertAndSend(
                        "/topic/room/" + roomId + "/typing", stopEvent);
            }
        }
    }

    /**
     * Lấy danh sách users đang typing trong room.
     * Dùng cho REST API hoặc internal logic.
     */
    public Set<String> getTypingUsers(String roomId) {
        Set<String> result = ConcurrentHashMap.newKeySet();
        String prefix = roomId + ":";

        for (String key : typingUsers.keySet()) {
            if (key.startsWith(prefix)) {
                result.add(key.substring(prefix.length()));
            }
        }
        return result;
    }
}
