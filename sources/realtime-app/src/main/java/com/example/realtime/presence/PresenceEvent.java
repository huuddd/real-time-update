package com.example.realtime.presence;

import java.time.Instant;

/**
 * Event broadcast khi user online/offline.
 *
 * Gửi tới: /topic/presence
 * Tất cả client subscribe /topic/presence sẽ nhận được.
 */
public class PresenceEvent {

    public enum EventType {
        ONLINE, OFFLINE
    }

    private String username;
    private EventType eventType;
    private Instant timestamp;
    private int onlineCount;   // tổng số user online hiện tại

    public PresenceEvent() {
    }

    public PresenceEvent(String username, EventType eventType, int onlineCount) {
        this.username = username;
        this.eventType = eventType;
        this.timestamp = Instant.now();
        this.onlineCount = onlineCount;
    }

    // --- Getters & Setters ---

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public EventType getEventType() {
        return eventType;
    }

    public void setEventType(EventType eventType) {
        this.eventType = eventType;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public int getOnlineCount() {
        return onlineCount;
    }

    public void setOnlineCount(int onlineCount) {
        this.onlineCount = onlineCount;
    }

    @Override
    public String toString() {
        return "PresenceEvent{" +
                "username='" + username + '\'' +
                ", eventType=" + eventType +
                ", onlineCount=" + onlineCount +
                '}';
    }
}
