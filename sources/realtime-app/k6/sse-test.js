import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * k6 Load Test — SSE Activity Feed
 *
 * Scenario: 500 users connect SSE endpoint, receive events.
 *
 * Chạy:
 *   k6 run --vus 500 --duration 60s sse-test.js
 *
 * Lưu ý: k6 không hỗ trợ SSE natively (EventSource),
 * nên ta dùng HTTP streaming request để simulate.
 * Mỗi VU mở 1 long-lived GET request tới /activities/subscribe.
 *
 * Metrics đo:
 *   - http_req_duration: thời gian response (initial connect)
 *   - sse_connections: số connections thành công
 *   - sse_events_received: số events nhận được
 */

const sseConnections = new Counter('sse_connections');
const sseEvents = new Counter('sse_events_received');
const connectTime = new Trend('sse_connect_time', true);

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export const options = {
    stages: [
        { duration: '10s', target: 100 },
        { duration: '10s', target: 300 },
        { duration: '10s', target: 500 },
        { duration: '20s', target: 500 },
        { duration: '10s', target: 0 },
    ],
    thresholds: {
        'sse_connect_time': ['p(95)<2000'],
    },
};

export default function () {
    const startTime = Date.now();

    // SSE connect — long-lived GET request
    // k6 sẽ đợi server close hoặc timeout
    const res = http.get(`${BASE_URL}/activities/subscribe`, {
        timeout: '55s',  // keep connection open for ~55s
        tags: { name: 'SSE_subscribe' },
    });

    const elapsed = Date.now() - startTime;
    connectTime.add(elapsed);

    check(res, {
        'SSE status 200': (r) => r.status === 200,
        'SSE content-type': (r) =>
            r.headers['Content-Type'] &&
            r.headers['Content-Type'].includes('text/event-stream'),
    });

    if (res.status === 200) {
        sseConnections.add(1);

        // Count events in response body
        if (res.body) {
            const events = res.body.split('\n\n').filter(e => e.startsWith('data:'));
            sseEvents.add(events.length);
        }
    }

    sleep(1);
}
