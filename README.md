# DeskBridge

Secure remote PC management platform: **Android** (Kotlin) + **Windows desktop** (Tauri) + **Spring Boot** backend + MongoDB/Redis + WebRTC.

## Actual repository layout

The Android Studio project already lived at the **repository root**. It stays there so Gradle and Android Studio keep working.

```
DeskBridge/
├── app/                         # Android client (existing, package com.desk.bridge)
├── gradle/ / settings.gradle.kts / gradlew*
├── clients/desktop/             # Windows Tauri + React + TypeScript
├── server/backend/              # Java 21 Spring Boot 3 API + WebSocket signaling
├── admin/web/                   # Admin dashboard (Vite + React + TypeScript)
├── infrastructure/              # Docker helpers, Coturn, Nginx snippets, scripts
├── docs/                        # Architecture and deployment docs
├── docker-compose.yml
├── docker-compose.dev.yml
├── .env.example
└── README.md
```

See `docs/PROJECT_AUDIT.md` for the Phase 0 inspection and preservation decision.

## Prerequisites

| Tool | Used for |
|------|----------|
| Android Studio + JDK | Android app |
| JDK 21 | Backend |
| Node.js 20+ | Desktop UI + Admin |
| Rust / Cargo | Tauri desktop |
| Docker + Compose | MongoDB, Redis, backend, Coturn (VPS / local) |

**On this development machine (audit):** Java 21, Node, Rust present. Maven Wrapper is included under `server/backend`. Docker Desktop was not installed locally — use the VPS or install Docker later.

## Quick start

### Android (root)

Open this folder in Android Studio and run the `:app` module.

### Backend

```bash
cd server/backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Health: `GET http://localhost:8080/api/v1/health`

### Admin dashboard

```bash
cd admin/web
npm install
npm run dev
```

### Windows desktop

```bash
cd clients/desktop
npm install
npm run tauri dev
```

### Docker (Mongo + Redis + backend + Coturn)

```bash
cp .env.example .env
# edit secrets
docker compose up -d --build
```

Dev DB only:

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d mongodb redis
```

## Documentation

| Doc | Contents |
|-----|----------|
| `docs/PROJECT_AUDIT.md` | Existing Android inspection |
| `docs/ARCHITECTURE.md` | System architecture |
| `docs/API.md` | REST / WebSocket contracts |
| `docs/DATABASE.md` | MongoDB collections + Redis usage |
| `docs/SECURITY.md` | Auth, pairing, consent model |
| `docs/ANDROID.md` | Android client notes |
| `docs/WINDOWS.md` | Desktop client notes |
| `docs/DEPLOYMENT_AAPANEL.md` | aaPanel VPS deployment |
| `docs/IMPLEMENTATION_CHECKLIST.md` | Phase checklist |

## Implementation status

| Phase | Status |
|-------|--------|
| 0 — Audit | Complete |
| 1 — Foundation | Complete (verified builds) |
| 2 — Backend APIs | Next |
| 3–9 | Pending |

Incomplete features are not claimed as done. Build each app independently and keep API contracts aligned.
