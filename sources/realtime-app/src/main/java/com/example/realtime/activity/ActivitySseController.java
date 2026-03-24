package com.example.realtime.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * SSE Controller cho Activity Feed.
 *
 * GET /activities/subscribe → trả về SseEmitter (text/event-stream)
 *
 * Flow:
 *   1. Client gọi GET /activities/subscribe
 *   2. Server trả về SseEmitter — HTTP connection giữ mở
 *   3. Khi có activity event → emitter.send(event) → push tới client
 *   4. Client nhận event qua EventSource API (browser native)
 *
 * SSE vs WebSocket:
 *   - SSE: 1 chiều (server→client), chạy trên HTTP, auto-reconnect
 *   - WebSocket: 2 chiều, cần upgrade protocol, tự implement reconnect
 *   - Activity feed chỉ cần 1 chiều → SSE đủ và đơn giản hơn
 *
 * Reconnect:
 *   - Browser EventSource tự reconnect khi mất kết nối
 *   - Client gửi Last-Event-ID header → server replay missed events
 */
@RestController
public class ActivitySseController {

    private static final Logger log = LoggerFactory.getLogger(ActivitySseController.class);

    /** SSE timeout: 5 phút. Sau đó client tự reconnect. */
    private static final long SSE_TIMEOUT = 5 * 60 * 1000L;

    /**
     * Danh sách emitters đang active.
     *
     * CopyOnWriteArrayList vì:
     * - Read (iterate để send) nhiều hơn write (add/remove)
     * - Thread-safe iterate không cần lock
     * - Write (add/remove) tạo copy → chấp nhận vì không quá thường xuyên
     */
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    /**
     * Event buffer cho reconnect recovery.
     * Giữ N events gần nhất để replay khi client reconnect với Last-Event-ID.
     */
    private final List<ActivityEvent> eventBuffer = new CopyOnWriteArrayList<>();
    private static final int MAX_BUFFER_SIZE = 100;

    /** Auto-increment event ID */
    private final AtomicLong eventIdCounter = new AtomicLong(0);

    /**
     * SSE Subscribe endpoint.
     *
     * GET /activities/subscribe
     * Response: text/event-stream
     *
     * Browser client:
     *   const source = new EventSource('/activities/subscribe');
     *   source.addEventListener('activity', (e) => console.log(JSON.parse(e.data)));
     *
     * @param lastEventId Last-Event-ID header (browser tự gửi khi reconnect)
     * @return SseEmitter — HTTP connection giữ mở, server push events
     */
    @GetMapping(value = "/activities/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);

        // Cleanup callbacks — xóa emitter khỏi list khi done
        emitter.onCompletion(() -> {
            emitters.remove(emitter);
            log.debug("SSE emitter completed (total: {})", emitters.size());
        });
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
            log.debug("SSE emitter timeout (total: {})", emitters.size());
        });
        emitter.onError((ex) -> {
            emitters.remove(emitter);
            log.debug("SSE emitter error: {} (total: {})", ex.getMessage(), emitters.size());
        });

        emitters.add(emitter);
        log.info("SSE client subscribed (total: {})", emitters.size());

        // Replay missed events nếu client reconnect với Last-Event-ID
        if (lastEventId != null && !lastEventId.isBlank()) {
            replayEvents(emitter, lastEventId);
        }

        // Gửi initial event để confirm connection
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data("{\"status\":\"connected\",\"subscribers\":" + emitters.size() + "}"));
        } catch (IOException e) {
            emitters.remove(emitter);
            log.warn("Failed to send initial SSE event");
        }

        return emitter;
    }

    /**
     * Publish activity event tới tất cả subscribers.
     *
     * Gọi từ ActivityService hoặc bất kỳ đâu cần push activity.
     *
     * @param event activity event cần broadcast
     */
    public void publishEvent(ActivityEvent event) {
        // Assign sequential ID
        long id = eventIdCounter.incrementAndGet();
        event.setId(id);

        // Buffer cho reconnect replay
        eventBuffer.add(event);
        if (eventBuffer.size() > MAX_BUFFER_SIZE) {
            eventBuffer.remove(0);
        }

        log.debug("Publishing SSE event #{}: {} (to {} subscribers)",
                id, event.getType(), emitters.size());

        // Broadcast tới tất cả emitters
        List<SseEmitter> deadEmitters = new java.util.ArrayList<>();

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .id(String.valueOf(id))
                        .name("activity")
                        .data(event));
            } catch (IOException e) {
                deadEmitters.add(emitter);
                log.debug("SSE send failed, removing dead emitter");
            }
        }

        // Cleanup dead emitters
        emitters.removeAll(deadEmitters);
    }

    /**
     * Replay missed events sau reconnect.
     *
     * Client gửi Last-Event-ID header → server tìm events sau ID đó → gửi lại.
     * Đây là cơ chế "at-least-once delivery" của SSE.
     */
    private void replayEvents(SseEmitter emitter, String lastEventId) {
        try {
            long lastId = Long.parseLong(lastEventId);
            log.info("Replaying events after ID {} for reconnected client", lastId);

            for (ActivityEvent event : eventBuffer) {
                if (event.getId() > lastId) {
                    try {
                        emitter.send(SseEmitter.event()
                                .id(String.valueOf(event.getId()))
                                .name("activity")
                                .data(event));
                    } catch (IOException e) {
                        log.debug("Failed to replay event #{}", event.getId());
                        break;
                    }
                }
            }
        } catch (NumberFormatException e) {
            log.warn("Invalid Last-Event-ID: {}", lastEventId);
        }
    }

    /**
     * Lấy số lượng subscribers hiện tại.
     */
    public int getSubscriberCount() {
        return emitters.size();
    }
}
