import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * k6 Load Test — HTTP Polling Dashboard Metrics
 *
 * Scenario: 500 users poll GET /metrics mỗi 5s.
 *
 * Chạy:
 *   k6 run --vus 500 --duration 60s polling-test.js
 *
 * Metrics đo:
 *   - http_req_duration: response time (p50/p95/p99)
 *   - poll_requests: tổng requests
 *   - poll_data_changed: requests mà data thay đổi
 *   - poll_wasted: requests mà data không đổi (wasted)
 */

const pollRequests = new Counter('poll_requests');
const pollDataChanged = new Counter('poll_data_changed');
const pollWasted = new Counter('poll_wasted');
const pollLatency = new Trend('poll_latency', true);

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const POLL_INTERVAL = 5; // giây

export const options = {
    stages: [
        { duration: '10s', target: 100 },
        { duration: '10s', target: 300 },
        { duration: '10s', target: 500 },
        { duration: '20s', target: 500 },
        { duration: '10s', target: 0 },
    ],
    thresholds: {
        'http_req_duration{name:poll_metrics}': ['p(95)<200'],  // 95% < 200ms
        'poll_latency': ['p(95)<100'],
    },
};

// Track previous response per VU
let previousBody = {};

export default function () {
    const start = Date.now();

    const res = http.get(`${BASE_URL}/metrics`, {
        tags: { name: 'poll_metrics' },
    });

    const latency = Date.now() - start;
    pollLatency.add(latency);
    pollRequests.add(1);

    check(res, {
        'Metrics status 200': (r) => r.status === 200,
        'Metrics has onlineUsers': (r) => {
            try {
                const body = JSON.parse(r.body);
                return body.onlineUsers !== undefined;
            } catch (e) {
                return false;
            }
        },
        'Metrics has messagesPerMinute': (r) => {
            try {
                const body = JSON.parse(r.body);
                return body.messagesPerMinute !== undefined;
            } catch (e) {
                return false;
            }
        },
    });

    // Track data changes (per VU)
    const vuKey = `vu_${__VU}`;
    if (res.body) {
        if (previousBody[vuKey] === res.body) {
            pollWasted.add(1);
        } else {
            pollDataChanged.add(1);
            previousBody[vuKey] = res.body;
        }
    }

    // Poll interval
    sleep(POLL_INTERVAL);
}
