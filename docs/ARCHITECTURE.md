# Krikbuzz Live — Architecture & Engineering Notes

## System Overview

- **Backend:** Java 21, Spring Boot 4.2.1, Spring Security (JWT + RBAC), Spring Data JPA (MySQL), Spring WebSocket, Spring Data Redis (Pub/Sub).
- **Frontend:** React + Vite (mobile-first, real-time WebSocket client with automatic exponential backoff and replay).
- **AI Layer:** Asynchronous Gemini API integration for ball commentary, grounded match Q&A ("Ask the Match"), chat moderation, and innings summaries.
- **Source of Truth:** MySQL stores all matches, innings, sequenced deliveries (`balls.seq`), predictions, and moderated chat messages.

---

## Walkthrough Q&A

### 1. How does reconnect replay work without missing or duplicating balls?

- Every delivery persisted to MySQL is assigned a strictly monotonic sequence number (`seq`) per match.
- The React client (`useMatchSocket`) tracks the highest `seq` it has processed in a ref (`lastSeqRef`).
- When a socket drops, the client reconnects with exponential backoff (`2s -> 4s -> 8s`) and passes `?matchId=demo&since=<lastSeq>`.
- On `afterConnectionEstablished`, `MatchWebSocketHandler` synchronizes on the session, registers it in the match room, queries `GET balls WHERE seq > since ORDER BY seq ASC`, and streams missed balls in order.
- Both server (`LAST_SEQUENCE` session attribute) and client (`prev.some(b => b.seq === incoming.seq)`) deduplicate by `seq`, guaranteeing **at-least-once delivery with exactly-once UI rendering** even if a live Redis Pub/Sub event races with the replay query.

### 2. How do we prevent AI hallucinations in "Ask the Match" and commentary?

- **Strict Grounding:** Before calling Gemini, `AiMatchService` aggregates verified stats directly from MySQL (`balls` table)—total runs, wickets, overs, boundaries, batter-by-batter runs/balls, and bowler figures—into a structured context block.
- **Prompt Guardrails:** The prompt explicitly instructs the model to answer _only_ from the provided verified data and to state when data is unavailable rather than guessing.
- **Non-Blocking Async Execution:** Ball commentary and innings summaries run on `@Async` threads so a slow or failing Gemini call never blocks ball persistence, prediction scoring, or WebSocket fan-out.
- **Deterministic Fallback:** If the Gemini API key is missing, rate-limited, or times out, deterministic template fallbacks ensure commentary and summaries still deliver cleanly.

### 3. What breaks first at 100,000 concurrent fans, and how do we scale it?

1. **Single-JVM WebSocket Connections & File Descriptors (breaks first):**
   - A single Tomcat node hits OS file descriptor limits and GC/memory pressure well before 100k open sockets.
   - _Solution:_ Horizontal WebSocket gateway nodes behind an L4/L7 load balancer, coordinated via **Redis Pub/Sub** (implemented in G1) or Redis Streams/Kafka for fan-out.
2. **Reconnect Storms on MySQL (`seq > since`):**
   - If a gateway node restarts, 20k fans reconnecting simultaneously will hammer MySQL with `SELECT * FROM balls WHERE seq > ?` queries.
   - _Solution:_ Cache the match's recent ball log (e.g., last 300 balls) in a **Redis Sorted Set (`ZSET` scored by `seq`)** and serve reconnect replays from Redis (`ZRANGEBYSCORE`), falling back to MySQL only on cache miss.
3. **Synchronous Chat Moderation & Rate Limiting:**
   - In-memory rate limiters don't share state across instances, and synchronous LLM moderation per chat message becomes a bottleneck under heavy chat load.
   - _Solution:_ Move rate limiting to **Redis (`INCR` + `EXPIRE` sliding window)**, run a fast local profanity/regex filter synchronously, and offload deep AI moderation to an async worker queue.
