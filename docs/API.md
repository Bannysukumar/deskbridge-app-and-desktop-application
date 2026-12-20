# DeskBridge API (contract draft)

Base URL: `https://api.example.com/api/v1`  
Auth: `Authorization: Bearer <access_token>`  
WebSocket: `wss://api.example.com/ws` (or `signal.example.com` if split)

Status codes follow HTTP semantics. Error body:

```json
{ "code": "VALIDATION_ERROR", "message": "...", "timestamp": "..." }
```

## Health

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| GET | `/health` | No | Liveness |

## Authentication

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/auth/register` | No | Create user |
| POST | `/auth/login` | No | Access + refresh tokens |
| POST | `/auth/refresh` | No | Rotate refresh token |
| POST | `/auth/logout` | Yes | Revoke refresh |
| POST | `/auth/forgot-password` | No | Start reset |
| POST | `/auth/reset-password` | No | Complete reset |

## Devices

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/devices/register` | Yes | Desktop registration |
| GET | `/devices` | Yes | List owned devices |
| GET | `/devices/{id}` | Yes | Detail + status |
| DELETE | `/devices/{id}` | Yes | Revoke |
| POST | `/devices/pairing/start` | Yes | Create pairing code/QR payload |
| POST | `/devices/pairing/complete` | Yes | Finish pairing |
| POST | `/devices/{id}/heartbeat` | Device JWT | Presence |

## Sessions (remote desktop)

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/sessions` | Yes | Request session |
| POST | `/sessions/{id}/approve` | Yes (owner/desktop) | Approve |
| POST | `/sessions/{id}/reject` | Yes | Reject |
| POST | `/sessions/{id}/terminate` | Yes | End |
| GET | `/sessions` | Yes | History |

## Commands

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/devices/{id}/commands/lock` | Yes | Lock workstation |
| POST | `/devices/{id}/commands/shutdown` | Yes | |
| POST | `/devices/{id}/commands/restart` | Yes | |
| POST | `/devices/{id}/commands/sleep` | Yes | |
| POST | `/devices/{id}/commands/hibernate` | Yes | |
| POST | `/devices/{id}/commands/wol` | Yes | Wake-on-LAN request |

## Metrics / files / camera / admin

Endpoints for metrics, file transfer, camera consent sessions, and admin resources are implemented in Phase 2+. This document is updated as each group lands.

## WebSocket events (high level)

- `device.online` / `device.offline`
- `session.request` / `session.approved` / `session.rejected` / `session.terminated`
- `webrtc.offer` / `webrtc.answer` / `webrtc.ice`
- `notification`

All signaling messages require an authenticated session context.
