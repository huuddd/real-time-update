package com.example.realtime.metrics;

import java.time.Instant;

/**
 * DTO cho Dashboard metrics response.
 *
 * Trả về từ GET /metrics — client poll mỗi 5s.
 *
 * Các metrics:
 * - onlineUsers: số user đang online (từ PresenceService)
 * - activeRooms: số room có messages (từ ChatMessageStore)
 * - totalMessages: tổng messages từ khi start (AtomicLong counter)
 * - messagesPerMinute: messages trong 60s gần nhất (sliding window)
 * - uptimeSeconds: thời gian server đã chạy
 * - timestamp: thời điểm lấy metrics
 */
public class DashboardMetrics {

    private int onlineUsers;
    private int activeRooms;
    private long totalMessages;
    private int messagesPerMinute;
    private long uptimeSeconds;
    private Instant timestamp;

    public DashboardMetrics() {
    }

    // --- Getters & Setters ---

    public int getOnlineUsers() {
        return onlineUsers;
    }

    public void setOnlineUsers(int onlineUsers) {
        this.onlineUsers = onlineUsers;
    }

    public int getActiveRooms() {
        return activeRooms;
    }

    public void setActiveRooms(int activeRooms) {
        this.activeRooms = activeRooms;
    }

    public long getTotalMessages() {
        return totalMessages;
    }

    public void setTotalMessages(long totalMessages) {
        this.totalMessages = totalMessages;
    }

    public int getMessagesPerMinute() {
        return messagesPerMinute;
    }

    public void setMessagesPerMinute(int messagesPerMinute) {
        this.messagesPerMinute = messagesPerMinute;
    }

    public long getUptimeSeconds() {
        return uptimeSeconds;
    }

    public void setUptimeSeconds(long uptimeSeconds) {
        this.uptimeSeconds = uptimeSeconds;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }
}
