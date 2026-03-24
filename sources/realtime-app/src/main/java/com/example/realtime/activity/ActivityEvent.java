package com.example.realtime.activity;

import java.time.Instant;

/**
 * Model cho Activity Feed event.
 *
 * Activity events là one-way (server → client):
 * - user_joined, user_left
 * - file_uploaded
 * - admin_action
 * - message_sent (summary)
 *
 * Không persist (in-memory buffer cho reconnect recovery).
 */
public class ActivityEvent {

    public enum EventType {
        USER_JOINED,
        USER_LEFT,
        FILE_UPLOADED,
        ADMIN_ACTION,
        MESSAGE_SENT
    }

    private long id;           // sequential ID cho SSE Last-Event-ID reconnect
    private EventType type;
    private String username;
    private String description;
    private String roomId;
    private Instant timestamp;

    public ActivityEvent() {
    }

    public ActivityEvent(EventType type, String username, String description, String roomId) {
        this.type = type;
        this.username = username;
        this.description = description;
        this.roomId = roomId;
        this.timestamp = Instant.now();
    }

    // --- Getters & Setters ---

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public EventType getType() {
        return type;
    }

    public void setType(EventType type) {
        this.type = type;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getRoomId() {
        return roomId;
    }

    public void setRoomId(String roomId) {
        this.roomId = roomId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "ActivityEvent{" +
                "id=" + id +
                ", type=" + type +
                ", username='" + username + '\'' +
                ", description='" + description + '\'' +
                ", roomId='" + roomId + '\'' +
                '}';
    }
}
