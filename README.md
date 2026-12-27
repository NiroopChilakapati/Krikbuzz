# 🏏 Krikbuzz Live

A real-time cricket match center and live ball-by-ball simulator built with **Spring Boot**, **React (Vite)**, **WebSockets**, **MySQL**, **Redis**, and **Google Gemini AI**.

---

## ✨ Features

- **Live 2-Innings Match Simulator:** Automated India vs. Australia T20 match engine with strike rotation, bowler rotation, target chasing, and auto-reset on replay.
- **Real-Time WebSocket Sync:** Instant ball-by-ball updates, live scoreboard, run rate (CRR), recent deliveries strip, and automatic reconnect replay.
- **Interactive Scorecard & Commentary:** Full batting and bowling scorecards with an innings toggle, plus live ball-by-ball commentary.
- **Over Predictions & Leaderboard:** Fans can lock in run-bucket predictions (`0-5`, `6-10`, `11+`) for upcoming overs and earn points on a live leaderboard.
- **AI-Powered Match Experience (Gemini):**
  - Dynamic ball-by-ball commentary generation
  - Automated 3-highlight innings summaries
  - **Ask Match** Q&A grounded in live match stats
  - AI-moderated, rate-limited Fan Chat
- **Role-Based Auth:** JWT authentication with `FAN` and `ADMIN` roles.

---

## 🛠️ Tech Stack

| Layer                | Technologies                                                                      |
| :------------------- | :-------------------------------------------------------------------------------- |
| **Backend**          | Java, Spring Boot, Spring Security (JWT), Spring Data JPA / Hibernate, WebSockets |
| **Frontend**         | React, Vite, Custom Broadcast CSS                                                 |
| **Database & Cache** | MySQL 8, Redis                                                                    |
| **AI Integration**   | Google Gemini API                                                                 |

---

## 🚀 Local Setup

### 1. Prerequisites

- Java 21+ & Maven
- Node.js 18+
- MySQL 8 (`krikbuzz_db` database)
- Redis (local or Docker)
- Google Gemini API Key

### 2. Backend (`krikbuzz-backend`)

Create `krikbuzz-backend/src/main/resources/application-local.properties` (ignored by Git):

```properties
gemini.api.key=YOUR_GEMINI_API_KEY
```

Run the Spring Boot server:

cd krikbuzz-backend
./mvnw spring-boot:run

Frontend:

cd frontend
npm install
npm run dev
