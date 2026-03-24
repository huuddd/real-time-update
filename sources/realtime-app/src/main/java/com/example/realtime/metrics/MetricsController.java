package com.example.realtime.metrics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * REST Controller cho Dashboard Metrics.
 *
 * GET /metrics — client poll mỗi 3-5s để cập nhật dashboard.
 *
 * Polling pattern:
 *   Client: setInterval(() => fetch('/metrics'), 5000)
 *   Server: trả về snapshot metrics hiện tại (stateless)
 *
 * Tại sao dùng Polling cho Dashboard?
 * 1. Metrics update đều đặn → poll 5s = đủ fresh
 * 2. Delay 3-5s chấp nhận được cho human perception
 * 3. Stateless → server không giữ connection
 * 4. Dễ scale: load balancer round-robin, no sticky session
 * 5. Cache-friendly: Cache-Control header → CDN/proxy cache được
 *
 * Cache strategy:
 *   Cache-Control: max-age=3 → proxy/browser cache 3s
 *   → Giảm server load nếu có nhiều client
 *   → Data vẫn fresh đủ cho dashboard (3-5s delay OK)
 */
@RestController
public class MetricsController {

    private static final Logger log = LoggerFactory.getLogger(MetricsController.class);

    private final MetricsService metricsService;

    public MetricsController(MetricsService metricsService) {
        this.metricsService = metricsService;
    }

    /**
     * GET /metrics — Dashboard metrics endpoint.
     *
     * Response:
     * {
     *   "onlineUsers": 42,
     *   "activeRooms": 5,
     *   "totalMessages": 1247,
     *   "messagesPerMinute": 23,
     *   "uptimeSeconds": 3600,
     *   "timestamp": "2024-01-15T10:30:00Z"
     * }
     *
     * Cache-Control: max-age=3
     *   → Client/proxy cache 3s → giảm requests khi nhiều clients
     */
    @GetMapping("/metrics")
    public ResponseEntity<DashboardMetrics> getMetrics() {
        DashboardMetrics metrics = metricsService.getMetrics();

        log.debug("Metrics poll: online={}, rooms={}, msg/min={}",
                metrics.getOnlineUsers(), metrics.getActiveRooms(), metrics.getMessagesPerMinute());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(3, TimeUnit.SECONDS))
                .body(metrics);
    }
}
