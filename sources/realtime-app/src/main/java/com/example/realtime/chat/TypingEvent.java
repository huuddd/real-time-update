package com.example.realtime.chat;

import java.time.Instant;

/**
 * Model cho typing indicator event.
 *
 * Ephemeral event — không lưu vào store.
 * Chỉ có ý nghĩa tại thời điểm hiện tại.
 *
 * Client gửi:  SEND /app/chat.typing/{roomId}
 * Server gửi:  MESSAGE /topic/room/{roomId}/typing
 */
public class TypingEvent {

    private String sender;
    private String roomId;
    private boolean typing;    // true = đang gõ, false = ngừng gõ
    private Instant timestamp;

    public TypingEvent() {
    }

    public TypingEvent(String sender, String roomId, boolean typing) {
        this.sender = sender;
        this.roomId = roomId;
        this.typing = typing;
        this.timestamp = Instant.now();
    }

    // --- Getters & Setters ---

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getRoomId() {
        return roomId;
    }

    public void setRoomId(String roomId) {
        this.roomId = roomId;
    }

    public boolean isTyping() {
        return typing;
    }

    public void setTyping(boolean typing) {
        this.typing = typing;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "TypingEvent{" +
                "sender='" + sender + '\'' +
                ", roomId='" + roomId + '\'' +
                ", typing=" + typing +
                ", timestamp=" + timestamp +
                '}';
    }
}
