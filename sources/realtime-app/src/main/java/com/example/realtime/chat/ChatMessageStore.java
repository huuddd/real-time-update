package com.example.realtime.chat;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store cho chat messages.
 *
 * Dùng ConcurrentHashMap để thread-safe:
 * - Key: roomId
 * - Value: List<ChatMessage> (synchronized list)
 *
 * Lưu ý:
 * - Data mất khi server restart (in-memory only)
 * - Production cần database (MongoDB, PostgreSQL...)
 * - Giới hạn 1000 messages/room để tránh OOM
 */
@Component
public class ChatMessageStore {

    private static final int MAX_MESSAGES_PER_ROOM = 1000;

    private final Map<String, List<ChatMessage>> store = new ConcurrentHashMap<>();

    /**
     * Thêm message vào room.
     * Nếu room đã có >= MAX_MESSAGES_PER_ROOM, xóa message cũ nhất.
     */
    public void addMessage(String roomId, ChatMessage message) {
        store.computeIfAbsent(roomId, k -> Collections.synchronizedList(new ArrayList<>()));
        List<ChatMessage> messages = store.get(roomId);

        synchronized (messages) {
            if (messages.size() >= MAX_MESSAGES_PER_ROOM) {
                messages.remove(0);  // xóa message cũ nhất
            }
            messages.add(message);
        }
    }

    /**
     * Lấy N messages gần nhất trong room.
     *
     * @param roomId room cần lấy
     * @param limit  số message tối đa
     * @return danh sách messages (mới nhất ở cuối)
     */
    public List<ChatMessage> getMessages(String roomId, int limit) {
        List<ChatMessage> messages = store.getOrDefault(roomId, Collections.emptyList());
        synchronized (messages) {
            int size = messages.size();
            int from = Math.max(0, size - limit);
            return new ArrayList<>(messages.subList(from, size));
        }
    }

    /**
     * Lấy tất cả messages trong room.
     */
    public List<ChatMessage> getAllMessages(String roomId) {
        return getMessages(roomId, MAX_MESSAGES_PER_ROOM);
    }

    /**
     * Đếm số message trong room.
     */
    public int getMessageCount(String roomId) {
        return store.getOrDefault(roomId, Collections.emptyList()).size();
    }

    /**
     * Lấy danh sách tất cả room IDs.
     */
    public List<String> getRoomIds() {
        return new ArrayList<>(store.keySet());
    }
}
