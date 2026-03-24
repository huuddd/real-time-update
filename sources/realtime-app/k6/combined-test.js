import ws from 'k6/ws';
import http from 'k6/http';
import { check, sleep, group } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * k6 Load Test — Combined: WS Chat + SSE + Polling
 *
 * Realistic scenario: tất cả 3 patterns chạy đồng thời.
 *
 * Chạy:
 *   k6 run combined-test.js
 *
 * Scenarios:
 *   - ws_chat: 200 users, WebSocket chat
 *   - sse_feed: 200 users, SSE activity feed
 *   - polling: 100 users, HTTP polling dashboard
 *   → Total: 500 users, mixed workload
 */

// Custom metrics
const wsMsgSent = new Counter('ws_msgs_sent');
const wsMsgReceived = new Counter('ws_msgs_received');
const wsLatency = new Trend('ws_message_latency', true);
const sseConns = new Counter('sse_connections');
const pollReqs = new Counter('poll_requests');
const pollLatency = new Trend('poll_latency', true);

const WS_URL = __ENV.WS_URL || 'ws://localhost:8080/ws/chat';
const HTTP_URL = __ENV.HTTP_URL || 'http://localhost:8080';
const ROOM_ID = 'general';

export const options = {
    scenarios: {
        // Scenario 1: WebSocket Chat — 200 users
        ws_chat: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '10s', target: 50 },
                { duration: '10s', target: 200 },
                { duration: '20s', target: 200 },
                { duration: '10s', target: 0 },
            ],
            exec: 'wsChat',
        },
        // Scenario 2: SSE Activity Feed — 200 users
        sse_feed: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '10s', target: 50 },
                { duration: '10s', target: 200 },
                { duration: '20s', target: 200 },
                { duration: '10s', target: 0 },
            ],
            exec: 'sseFeed',
        },
        // Scenario 3: HTTP Polling — 100 users
        polling: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '10s', target: 25 },
                { duration: '10s', target: 100 },
                { duration: '20s', target: 100 },
                { duration: '10s', target: 0 },
            ],
            exec: 'httpPolling',
        },
    },
    thresholds: {
        'ws_message_latency': ['p(95)<500'],
        'poll_latency': ['p(95)<200'],
    },
};

// ─── Scenario 1: WebSocket Chat ─────────────────────────────────
export function wsChat() {
    const username = `ws_user_${__VU}_${__ITER}`;

    const res = ws.connect(`${WS_URL}/websocket`, {}, function (socket) {
        socket.on('open', function () {
            socket.send('CONNECT\naccept-version:1.2\nheart-beat:0,0\n\n\0');
        });

        let connected = false;

        socket.on('message', function (msg) {
            if (msg.startsWith('CONNECTED')) {
                connected = true;
                socket.send(
                    `SUBSCRIBE\nid:sub-0\ndestination:/topic/room/${ROOM_ID}\n\n\0`
                );
            }
            if (msg.startsWith('MESSAGE')) {
                wsMsgReceived.add(1);
                try {
                    const bodyStart = msg.indexOf('\n\n');
                    if (bodyStart > 0) {
                        const body = msg.substring(bodyStart + 2).replace('\0', '');
                        const parsed = JSON.parse(body);
                        if (parsed.timestamp) {
                            const latency = Date.now() - new Date(parsed.timestamp).getTime();
                            if (latency >= 0 && latency < 30000) {
                                wsLatency.add(latency);
                            }
                        }
                    }
                } catch (e) { /* ignore */ }
            }
        });

        // Send messages
        for (let i = 0; i < 8; i++) {
            sleep(5);
            if (connected) {
                const payload = JSON.stringify({
                    type: 'CHAT',
                    sender: username,
                    content: `Msg ${i} from ${username}`,
                    roomId: ROOM_ID,
                });
                socket.send(
                    `SEND\ndestination:/app/chat.send/${ROOM_ID}\ncontent-type:application/json\n\n${payload}\0`
                );
                wsMsgSent.add(1);
            }
        }

        socket.close();
    });

    check(res, { 'WS connected': (r) => r && r.status === 101 });
}

// ─── Scenario 2: SSE Activity Feed ──────────────────────────────
export function sseFeed() {
    const res = http.get(`${HTTP_URL}/activities/subscribe`, {
        timeout: '45s',
        tags: { name: 'SSE_subscribe' },
    });

    if (res.status === 200) {
        sseConns.add(1);
    }

    check(res, {
        'SSE status 200': (r) => r.status === 200,
    });

    sleep(1);
}

// ─── Scenario 3: HTTP Polling ────────────────────────────────────
export function httpPolling() {
    for (let i = 0; i < 10; i++) {
        const start = Date.now();

        const res = http.get(`${HTTP_URL}/metrics`, {
            tags: { name: 'poll_metrics' },
        });

        pollLatency.add(Date.now() - start);
        pollReqs.add(1);

        check(res, {
            'Poll status 200': (r) => r.status === 200,
        });

        sleep(5);
    }
}
