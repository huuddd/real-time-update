# 🤖 AGENTS.md — Real-Time Patterns in Java

> Tài liệu hướng dẫn Windsurf Cascade cách vận hành hệ thống multi-agent
> cho dự án học Java qua bài tập Chat + Activity Feed.

---

## 🎯 Mục tiêu dự án

Học Java thông qua việc xây dựng ứng dụng Chat + Activity Feed workspace.
Nắm vững các real-time pattern: **WebSocket / SSE / Polling / Pub-Sub**.

---

## 🗺️ Sơ đồ hoạt động

```
Lần đầu:
  Bạn gõ: @plan
       │
       ▼
  [PLAN AGENT]
  - Đọc bài tập
  - Tạo docs/plan.md
  - Chia task: 1.1, 1.2, 2.1...
       │
       ▼
  "Gọi @tech 1.1 để bắt đầu"

Các lần sau:
  Bạn gõ: @tech 1.1
       │
       ▼
  [TECH AGENT]
  - Tạo docs/1.1-<tên>.md   ← lý thuyết + trade-off
  - Implement source/...     ← Java code
  - Cập nhật source/README
       │
       ▼
  "Hoàn thành 1.1 → gọi @tech 1.2"

  Bạn gõ: @tech 1.2
       │
       ▼  (lặp lại...)
```

---

## 🧠 PLAN AGENT — Chi tiết

### Vai trò
Project Planner — chuyển bài tập phức tạp thành checklist học tập rõ ràng.

### Khi nào gọi
Chỉ cần gọi **một lần duy nhất** ở đầu dự án: `@plan`

### Cách dùng trong Windsurf
```
Bạn: @plan
     Đây là bài tập của tôi: [paste nội dung bài tập]

Cascade: [PLAN AGENT]
         Đã tạo docs/plan.md với N task...
```

### Output mong đợi
File `docs/plan.md` với cấu trúc:
- Tổng quan mục tiêu học tập
- Các task đánh số 1.1, 1.2, 2.1...
- Mỗi task có: tên + mục tiêu + output + độ khó (S/M/L)

### Ví dụ plan.md

```markdown
# Implementation Plan

## Mục tiêu học tập
- Hiểu khi nào dùng WebSocket vs SSE vs Polling
- Làm quen Spring Boot 3.x, Java 17
- Biết trả lời interview về real-time patterns

## 1. WebSocket — Chat & Presence
- [ ] 1.1 Spring WebSocket config | S | Output: config class + endpoint
- [ ] 1.2 Chat message handler | M | Output: broadcast trong room
- [ ] 1.3 Typing indicator | S | Output: event handler
- [ ] 1.4 Presence + heartbeat | M | Output: ping/pong + reconnect
- [ ] 1.5 Redis Pub/Sub cho chat | L | Output: multi-instance broadcast

## 2. SSE — Activity Feed
- [ ] 2.1 SSE endpoint setup | S | Output: GET /activities/subscribe
- [ ] 2.2 Event streaming | M | Output: SseEmitter + events
- [ ] 2.3 So sánh SSE vs Polling | S | Output: benchmark + lý giải

## 3. Polling — Dashboard Metrics
- [ ] 3.1 Metrics endpoint | S | Output: GET /metrics
- [ ] 3.2 Client polling 5s | S | Output: scheduled fetch
- [ ] 3.3 Đo RPS và latency | M | Output: benchmark report

## 4. Pub/Sub với Redis
- [ ] 4.1 Redis setup | S | Output: config + connection
- [ ] 4.2 Message pub/sub | M | Output: publish + subscribe
- [ ] 4.3 Presence pub/sub | M | Output: online/offline events

## 5. Benchmark & Report
- [ ] 5.1 Load test 500 users | L | Output: k6/JMeter script
- [ ] 5.2 Đo p50/p95 latency | M | Output: kết quả + biểu đồ
- [ ] 5.3 Viết REPORT.md | M | Output: trả lời 5 câu hỏi interview
```

---

## 💻 TECH AGENT — Chi tiết

### Vai trò
Technical Specialist — implement từng task: tạo doc lý thuyết + viết Java code.

### Khi nào gọi
Sau khi có `docs/plan.md`, gọi từng task: `@tech 1.1`, `@tech 1.2`...

### Cách dùng trong Windsurf

```
Bạn: @tech 1.1

Cascade: [TECH AGENT — Task 1.1: Spring WebSocket config]

         📚 Tạo docs/1.1-websocket-setup.md...
         💻 Tạo source/.../WebSocketConfig.java...
         📖 Cập nhật source/README.md...

         ✅ Task 1.1 hoàn thành
         💡 Tiếp theo: @tech 1.2
```

### Cấu trúc doc tạo ra (`docs/1.1-websocket-setup.md`)

```markdown
# 1.1 — Spring WebSocket Setup

## Mục tiêu học tập
Hiểu cách cấu hình WebSocket trong Spring Boot,
sự khác biệt giữa STOMP và raw WebSocket.

## Lý thuyết
WebSocket là giao thức full-duplex...
[giải thích chi tiết]

## Trade-offs
| Ưu điểm              | Nhược điểm              |
|----------------------|------------------------|
| Real-time 2 chiều    | Tốn connection         |
| Thích hợp cho chat   | Khó scale hơn HTTP     |

## Flow
Client → WS Handshake → Server
Server → broadcast → tất cả clients trong room

## API Contract
ws://localhost:8080/ws/chat
STOMP endpoint: /app/message
Subscribe: /topic/room/{roomId}

## Spring Boot Implementation
Cần dùng:
- @EnableWebSocketMessageBroker
- WebSocketMessageBrokerConfigurer
- @MessageMapping
- SimpMessagingTemplate
```

### Cấu trúc code tạo ra

```
source/realtime-app/
├── pom.xml
├── README.md                         ← luôn cập nhật
└── src/main/java/com/example/realtime/
    ├── config/
    │   └── WebSocketConfig.java      ← 1.1
    ├── chat/
    │   ├── ChatController.java       ← 1.2
    │   └── ChatMessage.java          ← 1.2
    ├── presence/
    │   └── PresenceHandler.java      ← 1.4
    ├── activity/
    │   └── ActivitySseController.java ← 2.1
    ├── metrics/
    │   └── MetricsController.java    ← 3.1
    └── pubsub/
        └── RedisPubSubConfig.java    ← 4.1
```

---

## 📋 THỨ TỰ THỰC HIỆN KHUYẾN NGHỊ

```
Bước 0: @plan           ← làm một lần duy nhất

Bước 1: @tech 1.1       ← WebSocket config
Bước 2: @tech 1.2       ← Chat handler
Bước 3: @tech 1.3       ← Typing indicator
Bước 4: @tech 1.4       ← Presence + heartbeat

Bước 5: @tech 2.1       ← SSE endpoint
Bước 6: @tech 2.2       ← Event streaming
Bước 7: @tech 2.3       ← So sánh SSE vs Polling

Bước 8: @tech 3.1       ← Metrics endpoint
Bước 9: @tech 3.2       ← Client polling

Bước 10: @tech 4.1      ← Redis setup
Bước 11: @tech 4.2      ← Message pub/sub

Bước 12: @tech 5.1      ← Benchmark
Bước 13: @tech 5.3      ← REPORT.md (interview answers)
```

---

## 🔍 MẸO SỬ DỤNG WINDSURF HIỆU QUẢ

### Lần đầu dùng
```
1. Copy file .windsurfrules vào root project
2. Copy file AGENTS.md vào root project
3. Tạo thư mục docs/ và source/ trống
4. Mở Windsurf, gõ: @plan [paste nội dung bài tập]
```

### Khi implement từng task
```
@tech 1.1
```
Cascade sẽ tự động:
- Đọc `docs/plan.md` để hiểu context
- Tạo doc trong `docs/`
- Implement code trong `source/`
- Cập nhật `source/README.md`

### Khi muốn giải thích thêm
```
Giải thích kỹ hơn phần heartbeat trong task 1.4
```

### Khi muốn xem tiến độ
```
@status
```

---

## 📚 TECH STACK CHO DỰ ÁN

| Thành phần | Công nghệ |
|-----------|----------|
| Framework | Spring Boot 3.x |
| Java version | Java 17+ |
| WebSocket | Spring WebSocket + STOMP |
| SSE | SseEmitter (Spring MVC) |
| Pub/Sub | Redis (Spring Data Redis) |
| Build tool | Maven |
| Test | JUnit 5 + Spring Test |
| Load test | k6 hoặc Apache JMeter |
