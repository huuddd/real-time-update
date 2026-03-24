# Implementation Plan — Real-Time Patterns in Java

## Mục tiêu học tập

Sau dự án này, bạn sẽ:

1. Biết **khi nào dùng Polling / SSE / WebSocket / WebRTC** — chọn đúng pattern cho đúng bài toán
2. Phân biệt rõ **Client → Server protocol** vs **Server-side propagation** (Polling vs Pub/Sub)
3. Hiểu **trade-off latency – complexity – scale** cho từng pattern
4. Biết cách **trả lời interview** về real-time updates một cách tự tin
5. Không còn **over-engineer WebSocket cho mọi thứ**

---

## Pattern Mapping (Task 1 — Trả lời TRƯỚC khi code)

| Feature        | Pattern          | Lý do                                                                 |
|---------------|------------------|-----------------------------------------------------------------------|
| Chat message  | **WebSocket**    | Real-time 2 chiều, client gửi + nhận, latency thấp nhất              |
| Presence      | **WebSocket**    | Tận dụng connection chat đã có, server push trạng thái online/offline |
| Activity feed | **SSE**          | One-way server→client, không cần client gửi ngược, đơn giản hơn WS   |
| Dashboard     | **Short Polling** | Update mỗi 3-5s là đủ, không cần giữ connection, dễ implement nhất   |

---

## Tổng quan kiến trúc

```
┌──────────┐    WebSocket     ┌──────────────┐    Redis Pub/Sub    ┌──────────────┐
│  Client   │◄──────────────►│  Spring Boot  │◄──────────────────►│    Redis      │
│ (Browser) │    (chat+      │    Server     │   (chat, presence) │              │
│           │   presence)     │              │                    └──────────────┘
│           │                │              │
│           │◄── SSE ────────│  /activities  │◄── Event từ DB/Redis
│           │   (activity)   │  /subscribe   │
│           │                │              │
│           │── HTTP GET ───►│  /metrics     │◄── Poll DB mỗi request
│           │   (dashboard)  │              │
└──────────┘  mỗi 5 giây    └──────────────┘
```

---

## Chi tiết Tasks

### Phase 1: WebSocket — Chat & Presence

- [x] **1.1 Spring WebSocket + STOMP config** | S
  - Output: `WebSocketConfig.java` — `@EnableWebSocketMessageBroker`, endpoint `/ws/chat`
  - Doc: Lý thuyết WebSocket handshake, STOMP protocol, so sánh raw WS vs STOMP

- [x] **1.2 Chat message handler — broadcast trong room** | M
  - Output: `ChatController.java`, `ChatMessage.java`
  - `@MessageMapping("/chat.send/{roomId}")` → broadcast `/topic/room/{roomId}`
  - Doc: Message flow, @MessageMapping vs @SendTo, SimpMessagingTemplate

- [x] **1.3 Typing indicator** | S
  - Output: `TypingController.java`
  - Client gửi typing event → broadcast cho room (trừ sender)
  - Doc: Throttle typing events, UX pattern, debounce

- [x] **1.4 Presence — online/offline + heartbeat** | M
  - Output: `PresenceHandler.java`, `PresenceService.java`
  - Detect connect/disconnect qua `SessionConnectEvent` / `SessionDisconnectEvent`
  - Heartbeat: client gửi ping mỗi 30s, server timeout sau 60s
  - Doc: Heartbeat pattern, reconnect strategy, graceful vs ungraceful disconnect

- [x] **1.5 WebSocket reconnect logic** | S
  - Output: Client-side reconnect với exponential backoff
  - Xử lý: mất mạng, server restart, stale session
  - Doc: Reconnect patterns, message recovery sau reconnect

---

### Phase 2: SSE — Activity Feed

- [x] **2.1 SSE endpoint setup** | S
  - Output: `ActivitySseController.java` — `GET /activities/subscribe`
  - Dùng `SseEmitter` với timeout config
  - Doc: SSE protocol, `text/event-stream`, so sánh với WebSocket

- [ ] **2.2 Event streaming — publish activity events** | M
  - Output: `ActivityService.java`, `ActivityEvent.java`
  - Sinh events: user joined, file uploaded, admin action
  - Broadcast tới tất cả SseEmitter đang active
  - Doc: SseEmitter lifecycle, error handling, timeout/completion

- [ ] **2.3 So sánh SSE vs Polling** | S
  - Output: `docs/2.3-sse-vs-polling.md`
  - Benchmark: latency, số request, resource usage
  - Giải thích khi nào SSE tốt hơn, khi nào không

---

### Phase 3: Polling — Dashboard Metrics

- [ ] **3.1 Metrics endpoint** | S
  - Output: `MetricsController.java` — `GET /metrics`
  - Trả về: số user online, messages/phút, active rooms
  - Doc: REST endpoint design, response format

- [ ] **3.2 Client polling mỗi 5s** | S
  - Output: Client-side polling logic (JavaScript/HTML hoặc test script)
  - Đo: RPS, latency, số request dư thừa khi data không đổi
  - Doc: Short polling pattern, ETag/conditional GET, khi nào polling là best choice

---

### Phase 4: Server-side Propagation — Redis Pub/Sub

- [ ] **4.1 Redis setup + Spring Data Redis config** | S
  - Output: `RedisConfig.java`, `application.yml` (Redis connection)
  - Doc: Redis Pub/Sub model, so sánh với Kafka/NATS

- [ ] **4.2 Chat message Pub/Sub — multi-instance broadcast** | M
  - Output: `ChatMessagePublisher.java`, `ChatMessageSubscriber.java`
  - Khi server A nhận message → publish Redis → server B nhận + broadcast WS
  - Doc: Horizontal scaling pattern, message ordering

- [ ] **4.3 Presence Pub/Sub — online/offline events** | M
  - Output: `PresencePublisher.java`, `PresenceSubscriber.java`
  - Sync presence state giữa multiple server instances
  - Doc: Distributed presence, consistency challenges

---

### Phase 5: Benchmark & Report

- [x] **5.1 Load test 500 users** | L
  - Output: k6 script hoặc JMeter plan
  - Kịch bản: 500 users, 50 rooms, 5000 msg/phút
  - Đo: p50/p95 latency, connections, CPU, RPS

- [x] **5.2 Đo chi tiết polling vs SSE** | M
  - Output: Benchmark results + biểu đồ
  - So sánh: request count, bandwidth, latency

- [x] **5.3 Viết REPORT.md — trả lời 5 câu hỏi interview** | M
  - Output: `REPORT.md` tại root project
  - Bắt buộc trả lời:
    1. Vì sao Activity Feed dùng SSE mà không dùng WebSocket?
    2. Vì sao Dashboard không cần real-time?
    3. Khi nào Polling là lựa chọn tốt nhất?
    4. Nếu có 1 user với 1 triệu follower, design này có ổn không?
    5. Nếu WebSocket server crash, client recover thế nào?

---

## Tech Stack

| Thành phần     | Công nghệ                          |
|---------------|-------------------------------------|
| Framework     | Spring Boot 3.x                     |
| Java version  | Java 17+                            |
| WebSocket     | Spring WebSocket + STOMP             |
| SSE           | SseEmitter (Spring MVC)              |
| Pub/Sub       | Redis (Spring Data Redis)            |
| Build tool    | Maven                                |
| Test          | JUnit 5 + Spring Test                |
| Load test     | k6 hoặc Apache JMeter               |

---

## Thứ tự thực hiện

```
@tech 1.1  →  WebSocket config
@tech 1.2  →  Chat handler
@tech 1.3  →  Typing indicator
@tech 1.4  →  Presence + heartbeat
@tech 1.5  →  Reconnect logic

@tech 2.1  →  SSE endpoint
@tech 2.2  →  Event streaming
@tech 2.3  →  So sánh SSE vs Polling

@tech 3.1  →  Metrics endpoint
@tech 3.2  →  Client polling

@tech 4.1  →  Redis setup
@tech 4.2  →  Chat Pub/Sub
@tech 4.3  →  Presence Pub/Sub

@tech 5.1  →  Load test
@tech 5.2  →  Benchmark polling vs SSE
@tech 5.3  →  REPORT.md
```

---

## API Contract tổng hợp

```http
# Chat (WebSocket/STOMP)
CONNECT     ws://localhost:8080/ws/chat
SEND        /app/chat.send/{roomId}         ← gửi tin nhắn
SUBSCRIBE   /topic/room/{roomId}            ← nhận tin nhắn
SEND        /app/chat.typing/{roomId}       ← typing indicator
SUBSCRIBE   /topic/room/{roomId}/typing     ← nhận typing events

# Presence (WebSocket/STOMP)
SUBSCRIBE   /topic/presence                 ← nhận online/offline events
SEND        /app/presence.heartbeat         ← client heartbeat

# Activity Feed (SSE)
GET         /activities/subscribe           ← SSE stream, text/event-stream

# Dashboard (REST + Polling)
GET         /metrics                        ← JSON, client poll mỗi 5s

# REST APIs
POST        /messages                       ← gửi message qua REST (fallback)
GET         /rooms/{id}/messages            ← lấy lịch sử chat
POST        /presence/heartbeat             ← HTTP heartbeat (fallback)
```
