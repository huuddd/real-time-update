package com.example.realtime.presence;

import java.time.Instant;

/**
 * Model cho trạng thái presence của 1 user.
 *
 * Status:
 *   ONLINE  — user đang active, heartbeat đều đặn
 *   OFFLINE — user disconnect hoặc heartbeat timeout
 */
public class UserPresence {

    public enum Status {
        ONLINE, OFFLINE
    }

    private String username;
    private String sessionId;
    private Status status;
    private Instant connectedAt;
    private Instant lastSeen;

    public UserPresence() {
    }

    public UserPresence(String username, String sessionId) {
        this.username = username;
        this.sessionId = sessionId;
        this.status = Status.ONLINE;
        this.connectedAt = Instant.now();
        this.lastSeen = Instant.now();
    }

    /**
     * Cập nhật lastSeen khi nhận heartbeat.
     */
    public void heartbeat() {
        this.lastSeen = Instant.now();
    }

    /**
     * Kiểm tra user có bị timeout chưa.
     *
     * @param timeoutMs thời gian timeout (mặc định 60000ms = 60s)
     * @return true nếu lastSeen cũ hơn timeoutMs
     */
    public boolean isExpired(long timeoutMs) {
        return Instant.now().toEpochMilli() - lastSeen.toEpochMilli() > timeoutMs;
    }

    // --- Getters & Setters ---

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Instant getConnectedAt() {
        return connectedAt;
    }

    public void setConnectedAt(Instant connectedAt) {
        this.connectedAt = connectedAt;
    }

    public Instant getLastSeen() {
        return lastSeen;
    }

    public void setLastSeen(Instant lastSeen) {
        this.lastSeen = lastSeen;
    }

    @Override
    public String toString() {
        return "UserPresence{" +
                "username='" + username + '\'' +
                ", status=" + status +
                ", lastSeen=" + lastSeen +
                '}';
    }
}
