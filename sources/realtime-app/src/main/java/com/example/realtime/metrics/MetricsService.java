package com.example.realtime.metrics;

import com.example.realtime.chat.ChatMessageStore;
import com.example.realtime.presence.PresenceService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service thu thập metrics cho Dashboard.
 *
 * Metrics này được expose qua REST endpoint GET /metrics,
 * client poll mỗi 3-5s để cập nhật dashboard.
 *
 * Tại sao Polling cho Dashboard?
 * - Metrics thay đổi liên tục → poll đều đặn = đủ fresh
 * - Delay 3-5s chấp nhận được cho dashboard
 * - Stateless → dễ scale, load balance
 * - Server không cần giữ connection
 *
 * Data sources:
 * - PresenceService → online user count
 * - ChatMessageStore → active rooms, message count
 * - Internal counters → messages/minute (sliding window)
 */
@Service
public class MetricsService {

    private final PresenceService presenceService;
    private final ChatMessageStore messageStore;

    /** Tổng số messages từ khi server start */
    private final AtomicLong totalMessageCount = new AtomicLong(0);

    /**
     * Sliding window cho messages/minute.
     *
     * Lưu timestamp mỗi message gửi trong 60s gần nhất.
     * messagesPerMinute = queue.size() (sau cleanup)
     *
     * ConcurrentLinkedQueue vì:
     * - Thread-safe add/poll
     * - Không block khi iterate
     * - OK cho high-throughput counter
     */
    private final ConcurrentLinkedQueue<Instant> messageTimestamps = new ConcurrentLinkedQueue<>();

    /** Thời điểm server start — tính uptime */
    private final Instant startTime = Instant.now();

    /** Sliding window size: 60 giây */
    private static final Duration WINDOW_SIZE = Duration.ofSeconds(60);

    public MetricsService(PresenceService presenceService,
                          ChatMessageStore messageStore) {
        this.presenceService = presenceService;
        this.messageStore = messageStore;
    }

    /**
     * Gọi khi có message mới — tăng counter + thêm timestamp.
     *
     * Được gọi từ ChatController hoặc qua hook.
     */
    public void recordMessage() {
        totalMessageCount.incrementAndGet();
        messageTimestamps.add(Instant.now());
    }

    /**
     * Lấy snapshot metrics hiện tại.
     *
     * Gọi từ MetricsController khi client poll GET /metrics.
     */
    public DashboardMetrics getMetrics() {
        // Cleanup expired timestamps (> 60s)
        cleanupExpiredTimestamps();

        DashboardMetrics metrics = new DashboardMetrics();
        metrics.setOnlineUsers(presenceService.getOnlineCount());
        metrics.setActiveRooms(messageStore.getRoomIds().size());
        metrics.setTotalMessages(totalMessageCount.get());
        metrics.setMessagesPerMinute(messageTimestamps.size());
        metrics.setUptimeSeconds(Duration.between(startTime, Instant.now()).getSeconds());
        metrics.setTimestamp(Instant.now());
        return metrics;
    }

    /**
     * Xóa timestamps cũ hơn WINDOW_SIZE (60s).
     *
     * ConcurrentLinkedQueue ordered by insert time → poll từ head.
     */
    private void cleanupExpiredTimestamps() {
        Instant cutoff = Instant.now().minus(WINDOW_SIZE);
        Iterator<Instant> it = messageTimestamps.iterator();
        while (it.hasNext()) {
            if (it.next().isBefore(cutoff)) {
                it.remove();
            } else {
                break;  // queue ordered → phần còn lại đều mới hơn
            }
        }
    }
}
