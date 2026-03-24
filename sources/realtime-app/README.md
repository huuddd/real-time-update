# Real-Time Patterns — Spring Boot Application

Ứng dụng Chat + Activity Feed để học các real-time pattern trong Java.

## Tech Stack

| Thành phần | Công nghệ |
|-----------|----------|
| Framework | Spring Boot 3.2.3 |
| Java | 17+ |
| WebSocket | Spring WebSocket + STOMP |
| Build | Maven |

## Cấu trúc project

```
src/main/java/com/example/realtime/
├── RealtimeApplication.java          ← Main class
├── config/
│   └── WebSocketConfig.java          ← ✅ 1.1 WebSocket + STOMP config
├── chat/
│   ├── ChatMessage.java              ← ✅ 1.2 Message model (type, sender, content, roomId)
│   ├── ChatController.java           ← ✅ 1.2 @MessageMapping — WS broadcast
│   ├── ChatMessageStore.java         ← ✅ 1.2 In-memory message store
│   ├── ChatRestController.java       ← ✅ 1.2 REST fallback + history
│   ├── TypingEvent.java              ← ✅ 1.3 Typing event model
│   └── TypingController.java         ← ✅ 1.3 Typing broadcast + timeout cleanup
├── presence/
│   ├── UserPresence.java             ← ✅ 1.4 Presence model (status, lastSeen)
│   ├── PresenceEvent.java            ← ✅ 1.4 Online/offline broadcast event
│   ├── PresenceService.java          ← ✅ 1.4 Track online users + heartbeat timeout
│   ├── WebSocketEventListener.java   ← ✅ 1.4 Session connect/disconnect detection
│   └── PresenceController.java       ← ✅ 1.4 WS heartbeat + REST fallback
├── activity/
│   ├── ActivityEvent.java            ← ✅ 2.1 Activity event model
│   └── ActivitySseController.java    ← ✅ 2.1 SSE endpoint + event replay
├── metrics/                          ← (3.1) Dashboard metrics
└── pubsub/
    ├── RedisConfig.java              ← ✅ 4.1 Redis Pub/Sub config + listener container
    ├── RedisPublisher.java           ← ✅ 4.1 Publish to Redis channels
    └── RedisSubscriber.java          ← ✅ 4.1 Subscribe + broadcast to local WS clients

src/main/resources/
├── application.yml
└── static/
    └── index.html                    ← ✅ 1.5 Test client (STOMP.js + reconnect + chat UI)
```

## Chạy ứng dụng

```bash
cd sources/realtime-app
./mvnw spring-boot:run        # Unix/Git Bash
mvnw.cmd spring-boot:run      # Windows CMD/PowerShell
```

> **Lưu ý**: Không cần cài Maven. Maven Wrapper (`mvnw`) tự download Maven lần đầu.

Server chạy tại: http://localhost:8080

## WebSocket endpoint (Task 1.1)

- **Connect**: `ws://localhost:8080/ws/chat`
- **SockJS fallback**: `http://localhost:8080/ws/chat`
- **Application prefix**: `/app` — client gửi message tới đây
- **Broker prefixes**: `/topic` (broadcast), `/queue` (point-to-point)
- **Heartbeat**: 10s interval (cả 2 chiều)

## Tiến độ

- [x] 1.1 Spring WebSocket + STOMP config
- [x] 1.2 Chat message handler
- [x] 1.3 Typing indicator
- [x] 1.4 Presence + heartbeat
- [x] 1.5 Reconnect logic
- [x] 2.1 SSE endpoint
- [ ] 2.2 Event streaming
- [ ] 2.3 SSE vs Polling comparison
- [ ] 3.1 Metrics endpoint
- [ ] 3.2 Client polling
- [x] 4.1 Redis setup
- [x] 4.2 Chat Pub/Sub
- [ ] 4.3 Presence Pub/Sub
- [ ] 5.1 Load test
- [ ] 5.2 Benchmark
- [ ] 5.3 REPORT.md
