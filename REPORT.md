# REPORT.md — Real-Time Patterns in Java

> Báo cáo tổng kết dự án học Java qua real-time chat + activity feed.
> Trả lời 5 câu hỏi interview về real-time patterns.

---

## Tổng quan dự án

### Đã implement

| Pattern        | Use case          | Technology                        |
|---------------|-------------------|-----------------------------------|
| **WebSocket** | Chat + Presence   | Spring WebSocket + STOMP          |
| **SSE**       | Activity Feed     | SseEmitter (Spring MVC)           |
| **Polling**   | Dashboard Metrics | REST endpoint + setInterval       |
| **Pub/Sub**   | Multi-instance    | Redis Pub/Sub (Spring Data Redis) |

### Architecture

```
                    ┌─────────────┐
  Clients           │   Nginx LB  │
  (Browser)         └──────┬──────┘
                           │
              ┌────────────┼────────────┐
              ▼            ▼            ▼
        ┌──────────┐ ┌──────────┐ ┌──────────┐
        │ Server 1 │ │ Server 2 │ │ Server 3 │
        │          │ │          │ │          │
        │ WS Chat  │ │ WS Chat  │ │ WS Chat  │
        │ SSE Feed │ │ SSE Feed │ │ SSE Feed │
        │ Polling  │ │ Polling  │ │ Polling  │
        └────┬─────┘ └────┬─────┘ └────┬─────┘
             │             │             │
             └─────────────┼─────────────┘
                           │
                    ┌──────┴──────┐
                    │    Redis    │
                    │   Pub/Sub   │
                    └─────────────┘
```

---

## Câu hỏi 1: Khi nào dùng WebSocket vs SSE vs Polling?

### Trả lời

**WebSocket** — Khi cần **bidirectional, real-time** communication.

- Client **gửi và nhận** messages
- Low latency (< 50ms) là quan trọng
- High-frequency messages (chat, gaming, collaborative editing)
- Ví dụ trong project: Chat messages, typing indicator, heartbeat

**SSE (Server-Sent Events)** — Khi cần **server push, one-way**.

- Chỉ server → client (không cần client gửi data)
- Events không đều (notifications, activity feed)
- Auto-reconnect built-in (EventSource API)
- Ví dụ trong project: Activity feed (user joined, message sent, user offline)

**Polling** — Khi cần **simplicity, stateless**.

- Data update đều đặn (metrics mỗi 3-5s)
- Delay vài giây chấp nhận được
- Server không muốn giữ persistent connections
- Ví dụ trong project: Dashboard metrics (online count, msg/min, uptime)

### Bảng quyết định

```
Cần 2 chiều?
  ├── Có → WebSocket
  └── Không → Cần push ngay?
        ├── Có → SSE
        └── Không → Polling
```

---

## Câu hỏi 2: Giải thích cơ chế reconnect trong WebSocket

### Trả lời

WebSocket connection có thể mất do: network issue, server restart, mobile background.

**Chiến lược reconnect (đã implement):**

1. **Exponential Backoff**: delay tăng theo lũy thừa: 1s → 2s → 4s → 8s → max 30s
   ```
   delay = min(baseDelay × 2^attempt, maxDelay)
   ```

2. **Jitter**: thêm random ±30% vào delay → tránh thundering herd
   ```
   delay = delay × (0.7 + Math.random() × 0.6)
   ```

3. **Thundering herd problem**: 1000 clients disconnect cùng lúc → tất cả reconnect đồng thời → server overload. Jitter phân tán requests → server handle được.

4. **Message recovery**: Sau reconnect, client fetch history qua REST API (`GET /chat/history/{roomId}`) → không mất messages trong lúc disconnect.

5. **Max retries**: Giới hạn 10 lần → không retry vĩnh viễn nếu server down lâu.

**Code flow:**

```
disconnect detected
  → wait(backoff + jitter)
  → attempt reconnect
  → success? → re-subscribe topics, fetch history
  → fail? → increment attempt, repeat
```

---

## Câu hỏi 3: Redis Pub/Sub giải quyết vấn đề gì trong multi-instance?

### Trả lời

**Vấn đề**: Khi deploy nhiều server instances (load balanced):

```
Client A ──WS──► Server 1     (gửi message)
Client B ──WS──► Server 2     (không nhận message ❌)
```

Server 1 chỉ broadcast tới local clients. Server 2 không biết message → Client B miss.

**Giải pháp**: Redis Pub/Sub làm **server-side propagation layer**.

```
Client A → Server 1 → broadcast local (Client A nhận ✅)
                     → publish Redis "chat:room:general"
                            │
                     Redis delivers to all subscribers
                            │
                     Server 2 → nhận từ Redis → broadcast local (Client B nhận ✅)
```

**Anti-loop mechanism**: Server cũng subscribe Redis → nhận lại message mình publish.
Giải pháp: `RedisMessageWrapper` chứa `originServerId`. Subscriber check: nếu `originServerId == myServerId` → skip.

**Tại sao Redis Pub/Sub (không Kafka)?**

| Redis Pub/Sub              | Kafka                      |
|---------------------------|---------------------------|
| Fire-and-forget            | Guaranteed delivery        |
| Latency < 1ms             | Latency 1-10ms            |
| No persistence             | Persist messages           |
| Đơn giản                   | Complex setup              |

Chat OK với fire-and-forget: miss message → fetch history khi reconnect.

---

## Câu hỏi 4: So sánh chi phí Polling vs SSE cho 10,000 users

### Trả lời

**Polling (5s interval, 10K users):**

| Metric              | Giá trị                  |
|---------------------|--------------------------|
| Requests/phút       | 120,000 (10K × 12)      |
| Bandwidth/phút      | 60 MB (120K × 500B)     |
| Server connections   | 0 persistent             |
| Wasted responses     | ~85% (data chỉ đổi ~15%) |
| Server CPU           | Handle 120K req/min      |
| Scale strategy       | Load balancer round-robin|

**SSE (10K users):**

| Metric              | Giá trị                  |
|---------------------|--------------------------|
| Requests/phút       | 0 (sau initial connect)  |
| Bandwidth/phút      | ~5 MB (chỉ events thực)  |
| Server connections   | 10,000 persistent        |
| Wasted responses     | 0%                       |
| Server memory        | ~1-2 GB (SseEmitter)     |
| Scale strategy       | Sticky sessions hoặc Redis |

**Kết luận:**

```
Polling: tốn bandwidth + CPU xử lý requests, nhưng stateless → scale dễ.
SSE: tiết kiệm bandwidth, nhưng tốn memory + connections → cần tuning.

Nếu data thay đổi thường xuyên (>50% polls) → Polling competitive.
Nếu data thay đổi ít (<20% polls) → SSE tiết kiệm hơn nhiều.
```

**HTTP/1.1 limitation cho SSE**: Browser giới hạn 6 connections/domain.
10K SSE connections = OK cho server-to-server, nhưng browser chỉ mở 6.
Giải pháp: HTTP/2 multiplexing (không giới hạn), hoặc domain sharding.

---

## Câu hỏi 5: Thiết kế hệ thống chat scale tới 1 triệu users

### Trả lời

**Architecture tổng quan:**

```
                 CDN (static assets)
                        │
  Clients ──── Load Balancer (L7, sticky sessions for WS)
                        │
           ┌────────────┼────────────┐
           ▼            ▼            ▼
     ┌──────────┐ ┌──────────┐ ┌──────────┐
     │ WS Server│ │ WS Server│ │ WS Server│  × 100 instances
     │ (50K con)│ │ (50K con)│ │ (50K con)│  (mỗi cái 50K connections)
     └────┬─────┘ └────┬─────┘ └────┬─────┘
          └─────────────┼─────────────┘
                        │
              ┌─────────┴─────────┐
              ▼                   ▼
        ┌──────────┐       ┌──────────┐
        │  Redis   │       │  Kafka   │
        │ Cluster  │       │ Cluster  │
        │(Pub/Sub) │       │(Persist) │
        └──────────┘       └──────────┘
                                │
                         ┌──────┴──────┐
                         │  Database   │
                         │ (PostgreSQL/│
                         │  MongoDB)   │
                         └─────────────┘
```

**Key decisions:**

1. **Connection layer**: Mỗi server handle 50K WS connections (Linux tuning: `ulimit`, `epoll`).
   1M users / 50K per server = 20 servers minimum.

2. **Message routing**: Redis Pub/Sub cho real-time broadcast, Kafka cho persistence + replay.

3. **Room sharding**: Hash roomId → assign room tới specific server cluster.
   Users trong cùng room kết nối cùng cluster → reduce cross-server messages.

4. **Presence**: Redis SET + TTL cho global online state, không dùng Pub/Sub.
   `SETEX online:user:alice 60 server1` — renew mỗi heartbeat.

5. **Message persistence**: Kafka → Consumer writes to DB.
   Chat history: `GET /messages?roomId=general&before=timestamp&limit=50`

6. **Horizontal scaling**: Stateless WS servers + shared state (Redis/Kafka).
   Add/remove servers without downtime.

7. **Monitoring**: p95 latency < 200ms, connection count per server, message throughput, error rate.

**Bottlenecks at 1M scale:**

| Bottleneck            | Giải pháp                              |
|----------------------|----------------------------------------|
| Connection limit      | Multiple servers, OS tuning             |
| Message fanout        | Room sharding, giảm broadcast scope     |
| Redis single-thread   | Redis Cluster, partition by room        |
| Memory (SseEmitter)   | Không dùng SSE cho 1M, chỉ WebSocket   |
| Database writes       | Kafka buffering, batch writes           |

---

## Lessons Learned

1. **Không có silver bullet**: Mỗi pattern (WS/SSE/Polling) có trade-off riêng. Chọn dựa trên use case, không phải hype.

2. **Stateless > Stateful khi có thể**: Polling dễ scale hơn SSE/WS vì stateless. Nhưng khi cần real-time → chấp nhận stateful + giải quyết complexity.

3. **Anti-pattern: dùng WebSocket cho mọi thứ**: Dashboard metrics không cần WS. Polling đơn giản hơn, ít bug hơn.

4. **Redis Pub/Sub đủ tốt cho chat**: Không cần Kafka nếu chấp nhận fire-and-forget. Message history via REST fallback.

5. **Reconnect là critical**: Production app phải handle disconnect gracefully. Exponential backoff + jitter + message recovery.

---

## Tech Stack Summary

| Layer           | Technology                              |
|----------------|-----------------------------------------|
| Server         | Spring Boot 3.2.3, Java 17              |
| WebSocket      | Spring WebSocket + STOMP                 |
| SSE            | SseEmitter (Spring MVC)                  |
| Polling        | REST Controller + Cache-Control          |
| Pub/Sub        | Redis (Spring Data Redis)                |
| Client         | Vanilla JS, STOMP.js, EventSource API    |
| Load Test      | k6                                       |
| Build          | Maven + Maven Wrapper                    |
