package com.example.realtime.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Service trung gian cho Activity Feed.
 *
 * Nhận events từ các module (chat, presence, file...) và delegate
 * tới ActivitySseController để broadcast qua SSE.
 *
 * Tại sao cần service riêng thay vì gọi controller trực tiếp?
 * 1. Single point — tất cả activity events đi qua đây
 * 2. Có thể thêm logic: filter, aggregate, rate limit
 * 3. Dễ thêm persistence sau này (lưu DB trước khi push)
 * 4. Dễ test (mock service, không cần mock SSE)
 */
@Service
public class ActivityService {

    private static final Logger log = LoggerFactory.getLogger(ActivityService.class);

    private final ActivitySseController sseController;

    public ActivityService(ActivitySseController sseController) {
        this.sseController = sseController;
    }

    // ─── Helper methods cho từng event type ─────────────────────────

    /**
     * User joined room.
     * Gọi từ ChatController.joinRoom()
     */
    public void userJoinedRoom(String username, String roomId) {
        publishActivity(
                ActivityEvent.EventType.USER_JOINED,
                username,
                username + " joined #" + roomId,
                roomId
        );
    }

    /**
     * User left room.
     * Gọi từ ChatController.leaveRoom()
     */
    public void userLeftRoom(String username, String roomId) {
        publishActivity(
                ActivityEvent.EventType.USER_LEFT,
                username,
                username + " left #" + roomId,
                roomId
        );
    }

    /**
     * File uploaded.
     * Gọi từ FileController (future task) hoặc REST endpoint.
     */
    public void fileUploaded(String username, String fileName, String roomId) {
        publishActivity(
                ActivityEvent.EventType.FILE_UPLOADED,
                username,
                username + " uploaded " + fileName + " in #" + roomId,
                roomId
        );
    }

    /**
     * Admin action.
     * Gọi từ AdminController (future task).
     */
    public void adminAction(String username, String action) {
        publishActivity(
                ActivityEvent.EventType.ADMIN_ACTION,
                username,
                "Admin " + username + ": " + action,
                null
        );
    }

    /**
     * Message activity summary.
     * Có thể gọi định kỳ hoặc khi có message mới.
     */
    public void messageSent(String username, String roomId) {
        publishActivity(
                ActivityEvent.EventType.MESSAGE_SENT,
                username,
                username + " sent a message in #" + roomId,
                roomId
        );
    }

    /**
     * User đi online.
     * Gọi từ PresenceService.userConnected()
     */
    public void userOnline(String username) {
        publishActivity(
                ActivityEvent.EventType.USER_JOINED,
                username,
                username + " is now online",
                null
        );
    }

    /**
     * User đi offline.
     * Gọi từ PresenceService.userDisconnected()
     */
    public void userOffline(String username) {
        publishActivity(
                ActivityEvent.EventType.USER_LEFT,
                username,
                username + " went offline",
                null
        );
    }

    // ─── Core publish method ────────────────────────────────────────

    /**
     * Publish activity event tới SSE subscribers.
     *
     * @param type        event type
     * @param username    user liên quan
     * @param description mô tả event (human-readable)
     * @param roomId      room liên quan (nullable)
     */
    public void publishActivity(ActivityEvent.EventType type,
                                String username,
                                String description,
                                String roomId) {
        ActivityEvent event = new ActivityEvent(type, username, description, roomId);

        log.info("Activity: [{}] {} — {}", type, username, description);

        sseController.publishEvent(event);
    }
}
