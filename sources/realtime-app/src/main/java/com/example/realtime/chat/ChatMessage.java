package com.example.realtime.chat;

import java.time.Instant;

/**
 * Model cho tin nhắn chat.
 *
 * MessageType giúp client phân biệt cách render:
 * - CHAT: tin nhắn bình thường → hiển thị nội dung
 * - JOIN: user vào room → "Alice joined the room"
 * - LEAVE: user rời room → "Alice left the room"
 */
public class ChatMessage {

    public enum MessageType {
        CHAT, JOIN, LEAVE
    }

    private MessageType type;
    private String sender;
    private String content;
    private String roomId;
    private Instant timestamp;

    public ChatMessage() {
    }

    public ChatMessage(MessageType type, String sender, String content, String roomId) {
        this.type = type;
        this.sender = sender;
        this.content = content;
        this.roomId = roomId;
        this.timestamp = Instant.now();
    }

    // --- Getters & Setters ---

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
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
        return "ChatMessage{" +
                "type=" + type +
                ", sender='" + sender + '\'' +
                ", content='" + content + '\'' +
                ", roomId='" + roomId + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
}
