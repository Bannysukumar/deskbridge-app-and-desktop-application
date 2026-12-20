# DeskBridge Backend

Java 21 · Spring Boot 3.4 · MongoDB · Redis · WebSocket · JWT

## Run (dev)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Requires MongoDB and Redis for full features (Phase 2+). Foundation health endpoint works with security permit-all:

`GET /api/v1/health`

## Test / package

```bash
./mvnw test
./mvnw -DskipTests package
```

## Docker

Built from repo root via `docker compose up -d --build backend`.
