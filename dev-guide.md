# Dev Guide — Real-Time Patterns in Java

> Hướng dẫn chi tiết cách chạy dự án, test từng branch, debug, và các lệnh hữu ích.

---

## Mục lục

1. [Yêu cầu hệ thống](#1-yêu-cầu-hệ-thống)
2. [Khởi chạy nhanh với Docker](#2-khởi-chạy-nhanh-với-docker)
3. [Chạy thủ công (không Docker)](#3-chạy-thủ-công-không-docker)
4. [Hướng dẫn từng Branch](#4-hướng-dẫn-từng-branch)
5. [Test Cases từng Branch](#5-test-cases-từng-branch)
6. [Debug Guide](#6-debug-guide)
7. [Redis Commands](#7-redis-commands)
8. [Load Testing với k6](#8-load-testing-với-k6)
9. [Troubleshooting](#9-troubleshooting)

---

## 1. Yêu cầu hệ thống

| Tool          | Version   | Bắt buộc? | Ghi chú                      |
|---------------|-----------|-----------|-------------------------------|
| Java JDK      | 17+       | ✅        | `java -version`              |
| Maven         | 3.9+      | ❌        | Dùng Maven Wrapper (mvnw)    |
| Docker        | 24+       | ✅        | `docker --version`           |
| Docker Compose| 2.20+     | ✅        | `docker compose version`     |
| Redis         | 7+        | ❌        | Dùng Docker thay thế         |
| k6            | 0.47+     | ❌        | Chỉ cho Phase 5 (load test)  |
| Git           | 2.40+     | ✅        | `git --version`              |

---

## 2. Khởi chạy nhanh với Docker

### Lần đầu tiên

```bash
# Clone repo
git clone https://github.com/huuddd/real-time-update.git
cd real-time-update

# Start app + Redis (build lần đầu mất ~2-3 phút)
docker-compose up -d

# Xem logs
docker-compose logs -f app

# Mở browser
# http://localhost:8080
```

### Các lệnh Docker thường dùng

```bash
# Start
docker-compose up -d                         # app + Redis
docker-compose --profile multi up -d         # 2 app instances + Redis (test Pub/Sub)

# Stop
docker-compose down                          # stop all
docker-compose down -v                       # stop + xóa volumes (Redis data)

# Rebuild (sau khi sửa code)
docker-compose up -d --build                 # rebuild + restart

# Logs
docker-compose logs -f app                   # logs app 1
docker-compose logs -f app2                  # logs app 2 (multi mode)
docker-compose logs -f redis                 # logs Redis

# Shell vào container
docker exec -it realtime-redis redis-cli     # Redis CLI
docker exec -it realtime-app-1 sh            # App shell
```

### Test multi-instance (Phase 4: Redis Pub/Sub)

```bash
# Start 2 instances + Redis
docker-compose --profile multi up -d

# Mở 2 browser tabs:
#   Tab 1: http://localhost:8080    (Server 1)
#   Tab 2: http://localhost:8081    (Server 2)
#
# Login cả 2 tabs, gửi message ở tab 1
# → Tab 2 phải nhận message qua Redis Pub/Sub
```

---

## 3. Chạy thủ công (không Docker)

### Chỉ App (Phase 1-3: không cần Redis)

```bash
cd sources/realtime-app

# Windows
mvnw.cmd spring-boot:run

# macOS/Linux
./mvnw spring-boot:run

# Mở: http://localhost:8080
```

### App + Redis (Phase 4: cần Redis)

```bash
# Terminal 1: Start Redis
docker run -d --name redis -p 6379:6379 redis:7-alpine

# Terminal 2: Start app
cd sources/realtime-app
mvnw.cmd spring-boot:run

# Mở: http://localhost:8080
```

### Chạy 2 instances (test Pub/Sub)

```bash
# Terminal 1: Redis
docker run -d --name redis -p 6379:6379 redis:7-alpine

# Terminal 2: App instance 1 (port 8080)
cd sources/realtime-app
mvnw.cmd spring-boot:run

# Terminal 3: App instance 2 (port 8081)
cd sources/realtime-app
mvnw.cmd spring-boot:run -Dspring-boot.run.arguments="--server.port=8081"
```

---

## 4. Hướng dẫn từng Branch

### Danh sách branches

| Branch                 | Tasks     | Cần Redis? | Mô tả                          |
|-----------------------|-----------|------------|----------------------------------|
| `master`              | 1.1–1.5   | ❌         | WebSocket + STOMP + Presence     |
| `phase/2-sse`         | 2.1–2.3   | ❌         | SSE Activity Feed                |
| `phase/3-polling`     | 3.1–3.2   | ❌         | Dashboard Metrics Polling        |
| `phase/4-redis-pubsub`| 4.1–4.3  | ✅         | Redis Pub/Sub multi-instance     |
| `phase/5-benchmark`   | 5.1–5.3   | ❌         | k6 scripts + Report              |

### Checkout branch

```bash
# Xem tất cả branches
git branch -a

# Checkout branch cụ thể
git checkout master                    # Phase 1: WebSocket
git checkout phase/2-sse               # Phase 2: SSE
git checkout phase/3-polling           # Phase 3: Polling
git checkout phase/4-redis-pubsub      # Phase 4: Redis Pub/Sub
git checkout phase/5-benchmark         # Phase 5: Benchmark

# Rebuild Docker sau khi switch branch
docker-compose up -d --build
```

### Xem diff giữa branch và master

```bash
git diff master..phase/2-sse --stat
git diff master..phase/4-redis-pubsub --name-only
```

---

## 5. Test Cases từng Branch

### Phase 1: WebSocket (branch: `master`)

#### TC1.1 — WebSocket Connect
```
1. Mở http://localhost:8080
2. Nhập username "alice", room "general"
3. Click Login
✅ Expected: Status = "🟢 Connected", log hiện "Connected as alice"
```

#### TC1.2 — Chat Message
```
1. Mở 2 browser tabs, login "alice" và "bob" cùng room "general"
2. Alice gõ "Hello Bob" → Send
✅ Expected: Cả 2 tabs thấy message "Hello Bob" từ alice
✅ Expected: Bob thấy "alice: Hello Bob", Alice thấy message bên phải (own)
```

#### TC1.3 — Typing Indicator
```
1. 2 tabs: alice và bob cùng room
2. Alice bắt đầu gõ (chưa gửi)
✅ Expected: Bob thấy "alice is typing..."
✅ Expected: Alice ngừng gõ 3s → indicator biến mất
```

#### TC1.4 — Presence (Online/Offline)
```
1. Login alice → sidebar hiện "alice" trong Online Users
2. Login bob → sidebar hiện "alice, bob"
3. Bob đóng tab
✅ Expected: Sau vài giây, bob biến mất khỏi Online Users
```

#### TC1.5 — Reconnect
```
1. Login alice
2. Tắt server (Ctrl+C)
✅ Expected: Status = "🟡 Connecting", log hiện "Reconnecting..."
3. Start server lại
✅ Expected: Status = "🟢 Connected", log hiện backoff delays tăng dần
```

### Phase 2: SSE (branch: `phase/2-sse`)

#### TC2.1 — SSE Activity Feed
```
1. Mở browser DevTools → Network tab
2. Login alice
✅ Expected: Request GET /activities/subscribe, Type: eventsource
✅ Expected: Activity Feed panel hiện events khi alice join/send message
```

#### TC2.2 — SSE Reconnect
```
1. Login alice, xem Activity Feed đang nhận events
2. Trong DevTools → Network → Cancel SSE request
✅ Expected: EventSource tự reconnect (xem Console log)
```

#### TC2.3 — Curl test SSE
```bash
# Mở terminal, gửi SSE request
curl -N http://localhost:8080/activities/subscribe

# Mở browser, login và gửi messages
# → Terminal phải hiện events:
#   data:{"type":"USER_JOINED","username":"alice",...}
```

### Phase 3: Polling (branch: `phase/3-polling`)

#### TC3.1 — Metrics Endpoint
```bash
curl http://localhost:8080/metrics

# Expected response:
# {
#   "onlineUsers": 0,
#   "activeRooms": 0,
#   "totalMessages": 0,
#   "messagesPerMinute": 0,
#   "uptimeSeconds": 42,
#   "timestamp": "2024-..."
# }
```

#### TC3.2 — Dashboard Polling
```
1. Login alice
2. Xem Dashboard panel trong sidebar
✅ Expected: Polling Stats hiện "Total polls: 1, 2, 3..." tăng mỗi 5s
3. Gửi vài messages
✅ Expected: Total Messages tăng, Msg/min > 0
✅ Expected: "Wasted" percentage tăng khi data không đổi
```

#### TC3.3 — Cache-Control
```bash
curl -v http://localhost:8080/metrics 2>&1 | grep -i cache
# Expected: Cache-Control: max-age=3
```

### Phase 4: Redis Pub/Sub (branch: `phase/4-redis-pubsub`)

> ⚠️ **Bắt buộc có Redis** — dùng Docker hoặc install local.

#### TC4.1 — Redis Connection
```bash
# Check Redis đang chạy
docker exec -it realtime-redis redis-cli PING
# Expected: PONG

# Xem app logs — phải có Redis connected
docker-compose logs app | grep -i redis
# Expected: "Redis Publisher initialized (SERVER_ID=...)"
```

#### TC4.2 — Chat qua Redis (multi-instance)
```bash
# Start 2 instances
docker-compose --profile multi up -d

# Browser tab 1: http://localhost:8080 → login "alice"
# Browser tab 2: http://localhost:8081 → login "bob"

# Alice gửi message ở tab 1
✅ Expected: Bob nhận message ở tab 2 (qua Redis)

# Monitor Redis:
docker exec -it realtime-redis redis-cli
> SUBSCRIBE chat:room:general
# → Thấy messages khi alice gửi
```

#### TC4.3 — Presence qua Redis
```bash
# 2 instances đang chạy
# Alice login server 1 (8080)
# Bob login server 2 (8081)

# Monitor presence channel:
docker exec -it realtime-redis redis-cli
> SUBSCRIBE presence:events
# → Thấy ONLINE/OFFLINE events

# Alice disconnect → Bob (server 2) thấy alice offline
```

#### TC4.4 — Anti-loop verification
```bash
# Xem logs server 1
docker-compose logs -f app | grep "Skip own message"
# → Khi alice gửi message, server 1 phải skip chính message mình publish
```

### Phase 5: Benchmark (branch: `phase/5-benchmark`)

#### TC5.1 — k6 scripts
```bash
# Cần cài k6: choco install k6 (Windows) / brew install k6 (macOS)

# Test polling
k6 run sources/realtime-app/k6/polling-test.js

# Test WebSocket
k6 run sources/realtime-app/k6/ws-chat-test.js

# Test combined
k6 run sources/realtime-app/k6/combined-test.js
```

---

## 6. Debug Guide

### IntelliJ IDEA / VS Code — Breakpoints

#### Phase 1: WebSocket Chat

| Breakpoint vị trí | Khi nào trigger | Xem gì |
|---|---|---|
| `ChatController.sendMessage()` dòng đầu | Client gửi chat message | `message.sender`, `roomId` |
| `ChatController.joinRoom()` dòng đầu | Client join room | `message.sender`, `roomId` |
| `PresenceService.userConnected()` dòng đầu | WS connect | `username`, `sessionId` |
| `PresenceService.checkHeartbeatTimeout()` | Mỗi 10s (scheduled) | `expired` list |
| `WebSocketEventListener.handleConnect()` | WS session open | STOMP headers |

#### Phase 2: SSE

| Breakpoint vị trí | Khi nào trigger | Xem gì |
|---|---|---|
| `ActivitySseController.subscribe()` | Client GET /activities/subscribe | `lastEventId` |
| `ActivitySseController.broadcast()` | Có activity event | `event`, `emitters` size |
| `ActivityService.publishEvent()` | Chat/presence event | `ActivityEvent` fields |

#### Phase 3: Polling

| Breakpoint vị trí | Khi nào trigger | Xem gì |
|---|---|---|
| `MetricsController.getMetrics()` | Client poll GET /metrics | Mỗi 5s |
| `MetricsService.getMetrics()` | Lấy snapshot | `onlineCount`, `messagesPerMinute` |
| `MetricsService.cleanupExpiredTimestamps()` | Trong getMetrics | `messageTimestamps` queue size |

#### Phase 4: Redis Pub/Sub ⭐

| Breakpoint vị trí | Khi nào trigger | Xem gì |
|---|---|---|
| `RedisPublisher.publishChatMessage()` | Chat message gửi | `roomId`, `messageJson`, `SERVER_ID` |
| `RedisPublisher.wrapMessage()` | Wrap với originServerId | `wrapper` object |
| `RedisSubscriber.onChatMessage()` | Nhận từ Redis | `message`, `channel` |
| `RedisSubscriber.unwrapAndCheck()` ⭐ | Check anti-loop | `originServerId` vs `SERVER_ID` |
| `RedisPublisher.publishPresenceEvent()` | Online/offline | `eventJson` |
| `RedisSubscriber.onPresenceEvent()` | Nhận presence | `message`, `channel` |

**Debug flow Pub/Sub (step-by-step):**

```
1. Đặt breakpoint tại ChatController.sendMessage() dòng 76 (broadcast local)
2. Đặt breakpoint tại ChatController.publishToRedis() dòng 135
3. Đặt breakpoint tại RedisPublisher.wrapMessage() dòng 85
4. Đặt breakpoint tại RedisSubscriber.unwrapAndCheck() dòng 86

Gửi message:
  Hit #1: sendMessage() → xem message object
  Hit #2: publishToRedis() → xem json string
  Hit #3: wrapMessage() → xem wrapper {originServerId, payload}
  Hit #4: unwrapAndCheck() → xem originServerId == SERVER_ID → skip (same server)

Nếu chạy 2 instances:
  Server 1 hit #1-#3, Server 2 hit #4 → originServerId != myId → broadcast
```

### Remote Debug với Docker

```bash
# Thêm vào Dockerfile hoặc docker-compose environment:
JAVA_TOOL_OPTIONS=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005

# docker-compose.yml — thêm port:
ports:
  - "8080:8080"
  - "5005:5005"    # debug port

# IntelliJ: Run → Edit Configurations → Remote JVM Debug → port 5005
```

### Xem STOMP frames

```
Trong browser DevTools → Network → WS → Messages tab:
  ↑ SEND frame (client → server): xem destination, body
  ↓ MESSAGE frame (server → client): xem subscription, body

Hoặc trong application.yml set trace logging:
  logging.level.org.springframework.messaging: TRACE
```

---

## 7. Redis Commands

### Kết nối Redis CLI

```bash
# Qua Docker
docker exec -it realtime-redis redis-cli

# Local Redis
redis-cli -h localhost -p 6379
```

### Monitor tất cả commands (real-time)

```bash
redis-cli MONITOR
# → Hiện MỌI command Redis nhận, bao gồm PUBLISH/SUBSCRIBE
# Ctrl+C để thoát
```

### Subscribe channels (xem messages)

```bash
# Chat messages — tất cả rooms
redis-cli PSUBSCRIBE "chat:room:*"

# Chat messages — room cụ thể
redis-cli SUBSCRIBE "chat:room:general"

# Presence events
redis-cli SUBSCRIBE "presence:events"
```

### Publish test message (simulate)

```bash
# Gửi fake message tới room general
redis-cli PUBLISH "chat:room:general" '{"originServerId":"test","payload":"{\"type\":\"CHAT\",\"sender\":\"test-user\",\"content\":\"Hello from Redis CLI\"}"}'

# Gửi fake presence event
redis-cli PUBLISH "presence:events" '{"originServerId":"test","payload":"{\"username\":\"test-user\",\"eventType\":\"ONLINE\",\"onlineCount\":1}"}'
```

### Check Redis status

```bash
redis-cli INFO server          # server info
redis-cli INFO clients         # connected clients count
redis-cli INFO memory          # memory usage
redis-cli DBSIZE               # số keys
redis-cli CLIENT LIST          # danh sách clients đang connect
redis-cli PUBSUB CHANNELS *   # channels đang có subscriber
redis-cli PUBSUB NUMSUB chat:room:general  # số subscribers cho channel
```

### Debug Redis Pub/Sub flow

```bash
# Terminal 1: Monitor
redis-cli MONITOR

# Terminal 2: Subscribe
redis-cli PSUBSCRIBE "chat:room:*"

# Terminal 3: Mở browser, login, gửi message
# → Terminal 1 thấy PUBLISH command
# → Terminal 2 thấy message content
```

---

## 8. Load Testing với k6

### Cài đặt k6

```bash
# Windows (Chocolatey)
choco install k6

# macOS (Homebrew)
brew install k6

# Docker (không cần cài)
docker run --rm -i --network host grafana/k6 run - < script.js
```

### Chạy từng test

```bash
cd sources/realtime-app

# WebSocket Chat — 500 users
k6 run k6/ws-chat-test.js

# SSE Activity Feed — 500 users
k6 run k6/sse-test.js

# HTTP Polling — 500 users
k6 run k6/polling-test.js

# Combined — 500 users mixed
k6 run k6/combined-test.js
```

### Custom parameters

```bash
# Ít users hơn (laptop yếu)
k6 run --vus 50 --duration 30s k6/polling-test.js

# Nhiều users hơn
k6 run --vus 1000 --duration 120s k6/ws-chat-test.js

# Custom URL (Docker hoặc remote)
k6 run -e BASE_URL=ws://192.168.1.100:8080/ws/chat k6/ws-chat-test.js
k6 run -e BASE_URL=http://192.168.1.100:8080 k6/polling-test.js
```

### Đọc kết quả k6

```
          /\      |‾‾| /‾‾/   /‾‾/
     /\  /  \     |  |/  /   /  /
    /  \/    \    |     (   /   ‾‾\
   /          \   |  |\  \ |  (‾)  |
  / __________ \  |__| \__\ \_____/

     checks.........................: 99.80%  ✓ 4990  ✗ 10
     http_req_duration...............: avg=12ms  min=1ms  p(95)=45ms  max=320ms
  ✅ poll_latency....................: avg=8ms   p(95)=32ms            ← phải < 200ms
     poll_requests...................: 6000
     poll_wasted.....................: 4800 (80%)                      ← wasted polls

Key metrics:
  p(95) < threshold  → ✅ PASS
  p(95) > threshold  → ❌ FAIL — cần optimize
  checks > 99%       → ✅ OK
  checks < 95%       → ❌ — có lỗi
```

---

## 9. Troubleshooting

### Port đã bị dùng

```bash
# Windows — tìm process dùng port 8080
netstat -ano | findstr :8080
taskkill /PID <pid> /F

# Docker — xem containers
docker ps
docker stop realtime-app-1
```

### Redis connection refused

```bash
# Check Redis đang chạy
docker ps | grep redis

# Nếu chưa chạy
docker-compose up -d redis

# Test connection
docker exec -it realtime-redis redis-cli PING
# Expected: PONG
```

### WebSocket không connect được

```
1. Check server đang chạy: curl http://localhost:8080/metrics
2. Check browser console (F12) → errors
3. Check CORS: server và client cùng origin?
4. Check firewall: port 8080 mở?
```

### App không start — Redis required

```
Nếu branch phase/4-redis-pubsub mà không có Redis:
  → App crash: "Cannot connect to Redis"
  
Giải pháp:
  docker run -d --name redis -p 6379:6379 redis:7-alpine
```

### Docker build thất bại

```bash
# Clear Docker cache
docker-compose build --no-cache

# Check Java version trong Dockerfile
docker run --rm eclipse-temurin:17-jre-alpine java -version

# Build thủ công để xem lỗi chi tiết
cd sources/realtime-app
docker build -t realtime-app .
```

### k6 không connect được WebSocket

```bash
# Check server đang chạy
curl http://localhost:8080/metrics

# k6 dùng localhost — nếu app chạy Docker, dùng host network:
docker run --rm -i --network host grafana/k6 run - < k6/ws-chat-test.js

# Hoặc chỉ URL cụ thể
k6 run -e BASE_URL=ws://host.docker.internal:8080/ws/chat k6/ws-chat-test.js
```
