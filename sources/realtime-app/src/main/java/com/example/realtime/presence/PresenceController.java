package com.example.realtime.presence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Controller cho Presence — cả WebSocket lẫn REST.
 *
 * WebSocket endpoints (qua STOMP):
 *   SEND /app/presence.heartbeat    ← client gửi mỗi 30s
 *   SUBSCRIBE /topic/presence       ← nhận online/offline events
 *
 * REST endpoints (fallback + query):
 *   GET  /presence/online           ← danh sách users online
 *   POST /presence/heartbeat        ← HTTP heartbeat (fallback khi WS mất)
 */
@RestController
public class PresenceController {

    private static final Logger log = LoggerFactory.getLogger(PresenceController.class);

    private final PresenceService presenceService;

    public PresenceController(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    // ─── WebSocket Endpoints ────────────────────────────────────────

    /**
     * Nhận heartbeat qua WebSocket/STOMP.
     *
     * Client gửi mỗi 30s:
     *   SEND /app/presence.heartbeat
     *   {"username":"alice"}
     *
     * Server cập nhật lastSeen timestamp.
     * Nếu không nhận trong 60s → timeout → mark offline.
     */
    @MessageMapping("/presence.heartbeat")
    public void heartbeat(@Payload Map<String, String> payload) {
        String username = payload.get("username");
        if (username != null && !username.isBlank()) {
            presenceService.heartbeat(username);
        }
    }

    // ─── REST Endpoints ─────────────────────────────────────────────

    /**
     * Lấy danh sách users đang online.
     *
     * GET /presence/online
     *
     * Response:
     *   {
     *     "onlineUsers": ["alice", "bob"],
     *     "count": 2
     *   }
     *
     * Dùng khi:
     * - Client mới join → cần biết ai đang online
     * - Client reconnect → cần sync lại presence state
     */
    @GetMapping("/presence/online")
    public ResponseEntity<Map<String, Object>> getOnlineUsers() {
        Set<String> usernames = presenceService.getOnlineUsernames();
        int count = presenceService.getOnlineCount();

        log.debug("GET /presence/online → {} users", count);

        return ResponseEntity.ok(Map.of(
                "onlineUsers", usernames,
                "count", count
        ));
    }

    /**
     * HTTP heartbeat — fallback khi WebSocket bị disconnect.
     *
     * POST /presence/heartbeat
     * Body: {"username":"alice"}
     *
     * Client dùng khi:
     * - WebSocket đang reconnect
     * - Muốn giữ presence alive trong lúc chờ WS reconnect
     */
    @PostMapping("/presence/heartbeat")
    public ResponseEntity<Void> httpHeartbeat(@RequestBody Map<String, String> payload) {
        String username = payload.get("username");
        if (username == null || username.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        presenceService.heartbeat(username);
        log.debug("HTTP heartbeat: {}", username);
        return ResponseEntity.ok().build();
    }

    /**
     * Lấy danh sách chi tiết users online (bao gồm lastSeen, connectedAt).
     *
     * GET /presence/details
     */
    @GetMapping("/presence/details")
    public ResponseEntity<List<UserPresence>> getOnlineUserDetails() {
        return ResponseEntity.ok(presenceService.getOnlineUsers());
    }
}
