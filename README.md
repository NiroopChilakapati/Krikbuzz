# Krikbuzz

A real-time cricket match broadcasting and fan engagement platform built with **Spring Boot**, **React (Vite)**, **MySQL**, **Redis Pub/Sub**, **WebSockets**, and **Gemini AI**.

Krikbuzz simulates and broadcasts a live 2-innings IND vs AUS T20 match end-to-end—complete with automated ball-by-ball generation, live scoreboard updates, AI commentary and innings summaries, match Q&A, over-by-over fan predictions with a leaderboard, and moderated real-time fan chat.

---

## Key Features

- **Auto-Looping 2-Innings Match Simulator (`MatchSimulatorServiceImpl`)**
  - Automatically starts the `demo` match on application startup (`ApplicationReadyEvent`).
  - Simulates a full IND vs AUS T20 match (up to 120 legal deliveries / 20 overs per innings), generating one delivery every 3 seconds with realistic runs, extras, wickets, strike rotation, bowler rotation, and target chasing (`innings1Runs + 1`).
  - Rebuilds live match state from persisted balls in MySQL if the backend restarts mid-match.
  - Triggers a clean 30-second cooldown after match completion, then performs a **full reset** of balls, innings, and fan chat before starting a fresh match loop.
- **Real-Time WebSocket Broadcasting & Redis Pub/Sub**
  - Pushes live `BallEvent`, `ChatEvent`, `CommentaryEvent`, and `InningsSummaryEvent` updates over WebSockets (`MatchWebSocketHandler`).
  - Uses Redis Pub/Sub (`RedisEventPublisher`, `RedisEventSubscriber`) to fan out match events across instances.
- **Gemini AI Integration (`AiMatchService`, `AskController`)**
  - Generates asynchronous ball-by-ball commentary and end-of-innings summaries.
  - Supports interactive AI Q&A about the live match.
- **Moderated & Rate-Limited Fan Chat (`ChatController`, `ChatService`)**
  - Real-time chat synced with WebSockets, guarded by `ChatModerationService` and `ChatRateLimiter`.
  - Automatically cleared when a completed match resets for a new simulation loop.
- **Over-by-Over Predictions & Leaderboard (`PredictionController`, `PredictionService`)**
  - Fans predict over outcomes using `PredictionBucket` categories.
  - Automatically scores completed overs during simulation and updates the leaderboard.
- **JWT Authentication & Security (`SecurityConfig`, `JwtService`)**
  - Stateless JWT authentication with role-based access (`Role` enum), BCrypt password hashing (`PasswordConfig`), and bootstrap admin initialization (`AdminUserInitializer`).

---

## Tech Stack

| Layer                   | Technology                                                              |
| ----------------------- | ----------------------------------------------------------------------- |
| **Backend**             | Spring Boot (Maven), Spring Security (JWT), Spring Data JPA, WebSockets |
| **Frontend**            | React, Vite, Custom WebSocket Hook (`useMatchSocket.js`)                |
| **Database**            | MySQL (`krikbuzz_db`)                                                   |
| **Messaging / Scaling** | Redis Pub/Sub                                                           |
| **AI**                  | Gemini API (`gemini-3.5-flash-lite` by default)                         |

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the system design overview.

---

## Project Structure

```text
Krikbuzz/
├── docs/
│   └── ARCHITECTURE.md
├── frontend/
│   ├── index.html
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── api/
│       │   └── client.js
│       ├── hooks/
│       │   └── useMatchSocket.js
│       ├── App.jsx
│       ├── App.css
│       ├── index.css
│       └── main.jsx
├── krikbuzz-backend/
│   ├── mvnw / mvnw.cmd
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/krikbuzz/
│       │   │   ├── config/          # Security, WebSocket, Redis Pub/Sub, Admin & Demo initializers
│       │   │   ├── controller/      # REST API controllers
│       │   │   ├── dto/             # Request/response records & DTOs
│       │   │   ├── entity/          # JPA entities (Match, Innings, Ball, ChatMessage, Prediction, User)
│       │   │   ├── enums/           # MatchStatus, PredictionBucket, Role
│       │   │   ├── exception/       # GlobalExceptionHandler
│       │   │   ├── repository/      # Spring Data JPA repositories (incl. innings reset query)
│       │   │   ├── security/        # JWT filter, service & CustomUserDetailsService
│       │   │   ├── service/         # Domain interfaces, AI, chat moderation & rate limiter
│       │   │   │   └── impl/        # Service implementations (incl. MatchSimulatorServiceImpl)
│       │   │   └── websocket/       # Event models, WebSocket handler & Redis pub/sub bridge
│       │   └── resources/
│       │       └── application.properties.example   # Tracked config template
│       └── test/java/com/krikbuzz/
│           ├── KrikbuzzBackendApplicationTests.java
│           └── KrikbuzzCoreTests.java
├── .gitignore
└── README.md
```

> `krikbuzz-backend/src/main/resources/application.properties`, `.env*`, and `postman/` are intentionally excluded via `.gitignore` so local secrets and workspace tokens are never committed.

---

## Backend Modules

| Controller             | Responsibility                                              |
| ---------------------- | ----------------------------------------------------------- |
| `HealthController`     | Application health check                                    |
| `AuthController`       | User signup and login (JWT issuance)                        |
| `MatchController`      | Match details and lifecycle operations                      |
| `ScoreboardController` | Live scoreboard state and innings summaries                 |
| `BallController`       | Ball delivery recording and ball-by-ball feed               |
| `SimulatorController`  | Start, stop, and check status of the `demo` match simulator |
| `ChatController`       | Live fan chat messages                                      |
| `PredictionController` | Submit over predictions and fetch leaderboard               |
| `AskController`        | AI-powered match Q&A                                        |

---

## Getting Started (Local Setup)

### Prerequisites

- **Java JDK** (matching the version configured in `krikbuzz-backend/pom.xml`)
- **Node.js & npm** (for the React/Vite frontend)
- **MySQL** running locally with a database named `krikbuzz_db`
- **Redis** running locally on port `6379`
- **Gemini API key** (for commentary, summaries, and match Q&A)

### 1. Clone the repository

```bash
git clone [https://github.com/NiroopChilakapati/Krikbuzz.git](https://github.com/NiroopChilakapati/Krikbuzz.git)
cd Krikbuzz
```

### 2. Configure the backend

Copy the tracked template to a local `application.properties` (this file is ignored by Git):

```bash
# macOS / Linux
cp krikbuzz-backend/src/main/resources/application.properties.example krikbuzz-backend/src/main/resources/application.properties

# Windows (PowerShell)
Copy-Item krikbuzz-backend/src/main/resources/application.properties.example krikbuzz-backend/src/main/resources/application.properties
```

Create the MySQL database if it doesn't exist:

```sql
CREATE DATABASE krikbuzz_db;
```

Fill in your local values inside `krikbuzz-backend/src/main/resources/application.properties` (either directly or by exporting the matching environment variables):

```properties
spring.application.name=krikbuzz-backend

server.port=${PORT:8080}

spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:mysql://localhost:3306/krikbuzz_db}
spring.datasource.username=${SPRING_DATASOURCE_USERNAME:root}
spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:}
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false
spring.jpa.properties.hibernate.format_sql=true

jwt.secret=${JWT_SECRET:}
jwt.expiration=86400000

gemini.api.key=${GEMINI_API_KEY:}
gemini.api.model=gemini-3.5-flash-lite

spring.data.redis.host=${SPRING_DATA_REDIS_HOST:localhost}
spring.data.redis.port=${SPRING_DATA_REDIS_PORT:6379}
```

### 3. Run the backend

```bash
cd krikbuzz-backend

# macOS / Linux
./mvnw spring-boot:run

# Windows (PowerShell)
.\mvnw.cmd spring-boot:run
```

On startup, the backend initializes the demo match and automatically begins simulating live deliveries on port `8080`.

### 4. Run the frontend

Open a second terminal:

```bash
cd frontend
npm install
npm run dev
```

---

## Running Tests

```bash
cd krikbuzz-backend

# macOS / Linux
./mvnw test

# Windows (PowerShell)
.\mvnw.cmd test
```

Runs `KrikbuzzBackendApplicationTests` and `KrikbuzzCoreTests`.

---

## Environment Variables & Deployment (Render / Vercel)

### Backend Environment Variables

| Variable                     | Default in Template                       | Description                                       |
| ---------------------------- | ----------------------------------------- | ------------------------------------------------- |
| `PORT`                       | `8080`                                    | HTTP server port (automatically set by Render)    |
| `SPRING_DATASOURCE_URL`      | `jdbc:mysql://localhost:3306/krikbuzz_db` | JDBC URL for MySQL                                |
| `SPRING_DATASOURCE_USERNAME` | `root`                                    | MySQL username                                    |
| `SPRING_DATASOURCE_PASSWORD` | _(empty)_                                 | MySQL password                                    |
| `JWT_SECRET`                 | _(empty)_                                 | Secret key used to sign JWT tokens                |
| `GEMINI_API_KEY`             | _(empty)_                                 | Gemini API key for commentary, summaries, and Q&A |
| `SPRING_DATA_REDIS_HOST`     | `localhost`                               | Redis host                                        |
| `SPRING_DATA_REDIS_PORT`     | `6379`                                    | Redis port                                        |

Non-secret defaults stored in `application.properties.example`:

- `jwt.expiration=86400000` (24 hours)
- `gemini.api.model=gemini-3.5-flash-lite`
- `spring.jpa.hibernate.ddl-auto=update`

### Render Deployment Note

Because `application.properties` is ignored by Git, your production build step (e.g., inside a `Dockerfile` or build command) must copy the template before packaging with Maven:

```bash
cp src/main/resources/application.properties.example src/main/resources/application.properties
```

Pair the backend with managed **MySQL** and **Redis** instances and set all required variables above in Render's **Environment** settings.

## Upcoming Features

- **Real-Time Cricket Match Updates:** Integrate live cricket match data feeds/APIs to stream real-world match scores, ball-by-ball updates, wickets, and squad stats alongside the simulated `demo` match mode.

---
