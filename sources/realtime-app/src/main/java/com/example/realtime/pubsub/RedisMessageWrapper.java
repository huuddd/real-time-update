package com.example.realtime.pubsub;

/**
 * Wrapper cho messages gửi qua Redis Pub/Sub.
 *
 * Tại sao cần wrapper?
 * 1. Thêm originServerId để chống loop (server không broadcast lại message của chính nó)
 * 2. Không ô nhiễm domain model (ChatMessage, PresenceEvent thuần business logic)
 * 3. Client không thấy originServerId — chỉ server dùng
 * 4. Reuse cho nhiều loại message (chat, presence, activity)
 *
 * Format JSON qua Redis:
 * {
 *   "originServerId": "abc-123-def",
 *   "payload": "{\"type\":\"CHAT\",\"sender\":\"alice\",\"content\":\"Hello\",...}"
 * }
 */
public class RedisMessageWrapper {

    private String originServerId;
    private String payload;

    public RedisMessageWrapper() {
    }

    public RedisMessageWrapper(String originServerId, String payload) {
        this.originServerId = originServerId;
        this.payload = payload;
    }

    public String getOriginServerId() {
        return originServerId;
    }

    public void setOriginServerId(String originServerId) {
        this.originServerId = originServerId;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }
}
