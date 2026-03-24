import ws from 'k6/ws';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * k6 Load Test — WebSocket Chat (STOMP over WebSocket)
 *
 * Scenario: 500 users kết nối WS, subscribe room, gửi messages.
 *
 * Chạy:
 *   k6 run --vus 500 --duration 60s ws-chat-test.js
 *
 * Hoặc dùng stages (ramp-up):
 *   k6 run ws-chat-test.js
 *
 * Metrics đo:
 *   - ws_connecting: thời gian thiết lập WS connection
 *   - ws_msgs_sent: tổng messages gửi
 *   - ws_msgs_received: tổng messages nhận
 *   - message_latency: thời gian từ gửi → nhận broadcast
 */

// Custom metrics
const msgSent = new Counter('ws_msgs_sent');
const msgReceived = new Counter('ws_msgs_received');
const messageLatency = new Trend('message_latency', true);

// Config
const BASE_URL = __ENV.BASE_URL || 'ws://localhost:8080/ws/chat';
const ROOM_ID = __ENV.ROOM_ID || 'general';
const SEND_INTERVAL = 5; // giây giữa mỗi message

export const options = {
    stages: [
        { duration: '10s', target: 100 },  // ramp up to 100
        { duration: '10s', target: 300 },  // ramp up to 300
        { duration: '10s', target: 500 },  // ramp up to 500
        { duration: '20s', target: 500 },  // stay at 500
        { duration: '10s', target: 0 },    // ramp down
    ],
    thresholds: {
        'ws_connecting': ['p(95)<2000'],      // 95% connect < 2s
        'message_latency': ['p(95)<500'],     // 95% latency < 500ms
    },
};

export default function () {
    const username = `user_${__VU}_${__ITER}`;
    const url = `${BASE_URL}/websocket`;

    const res = ws.connect(url, {}, function (socket) {

        // STOMP CONNECT frame
        socket.on('open', function () {
            // Send STOMP CONNECT
            socket.send('CONNECT\naccept-version:1.2\nheart-beat:0,0\n\n\0');
        });

        let connected = false;

        socket.on('message', function (msg) {
            // STOMP CONNECTED response
            if (msg.startsWith('CONNECTED')) {
                connected = true;

                // SUBSCRIBE to room
                socket.send(
                    `SUBSCRIBE\nid:sub-0\ndestination:/topic/room/${ROOM_ID}\n\n\0`
                );

                // Send JOIN event
                const joinPayload = JSON.stringify({
                    type: 'JOIN',
                    sender: username,
                    content: `${username} joined`,
                    roomId: ROOM_ID,
                });
                socket.send(
                    `SEND\ndestination:/app/chat.join/${ROOM_ID}\ncontent-type:application/json\n\n${joinPayload}\0`
                );
            }

            // STOMP MESSAGE frame — nhận broadcast
            if (msg.startsWith('MESSAGE')) {
                msgReceived.add(1);

                // Parse timestamp for latency measurement
                try {
                    const bodyStart = msg.indexOf('\n\n');
                    if (bodyStart > 0) {
                        const body = msg.substring(bodyStart + 2).replace('\0', '');
                        const parsed = JSON.parse(body);
                        if (parsed.timestamp) {
                            const sentTime = new Date(parsed.timestamp).getTime();
                            const now = Date.now();
                            const latency = now - sentTime;
                            if (latency >= 0 && latency < 30000) {
                                messageLatency.add(latency);
                            }
                        }
                    }
                } catch (e) {
                    // ignore parse errors
                }
            }
        });

        // Gửi messages theo interval
        for (let i = 0; i < Math.floor(50 / SEND_INTERVAL); i++) {
            sleep(SEND_INTERVAL);

            if (connected) {
                const chatPayload = JSON.stringify({
                    type: 'CHAT',
                    sender: username,
                    content: `Message ${i} from ${username} at ${Date.now()}`,
                    roomId: ROOM_ID,
                });
                socket.send(
                    `SEND\ndestination:/app/chat.send/${ROOM_ID}\ncontent-type:application/json\n\n${chatPayload}\0`
                );
                msgSent.add(1);
            }
        }

        // Send LEAVE + close
        if (connected) {
            const leavePayload = JSON.stringify({
                type: 'LEAVE',
                sender: username,
                content: `${username} left`,
                roomId: ROOM_ID,
            });
            socket.send(
                `SEND\ndestination:/app/chat.leave/${ROOM_ID}\ncontent-type:application/json\n\n${leavePayload}\0`
            );
        }

        socket.close();
    });

    check(res, {
        'WS connection established': (r) => r && r.status === 101,
    });
}
