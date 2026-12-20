# DeskBridge Architecture

## Overview

DeskBridge connects an **Android controller** to an authorized **Windows PC agent** through a **Spring Boot** control plane. Media uses **WebRTC** (peer-to-peer preferred, TURN via Coturn when needed). Signaling and presence use **WebSocket**. Business APIs use **REST + JWT**.

```
┌────────────┐     HTTPS/WSS      ┌─────────────────┐
│  Android   │◄──────────────────►│ Spring Boot API │
│  client    │                    │ + WebSocket     │
└─────┬──────┘                    └────────┬────────┘
      │ WebRTC (video + datachannel)       │
      │                                    ├── MongoDB (durable)
      │                                    └── Redis (ephemeral)
┌─────▼──────┐                    ┌─────────────────┐
│  Windows   │◄── signaling ─────►│   Coturn TURN   │
│  Tauri app │                    │   (fallback)    │
└────────────┘                    └─────────────────┘
```

## Components

| Component | Path | Role |
|-----------|------|------|
| Android | `app/` (repo root) | Pair devices, control sessions, render remote desktop |
| Windows desktop | `clients/desktop/` | Capture screen (authorized), input, power, metrics |
| Backend | `server/backend/` | Auth, devices, sessions, signaling, admin APIs |
| Admin web | `admin/web/` | Operator console |
| Infra | `infrastructure/`, `docker-compose.yml` | Mongo, Redis, Coturn, aaPanel proxy examples |

## Trust model

- Users own their devices; pairing is explicit (QR / short-lived code).
- Remote sessions require authorization (or user-configured unattended access for permitted ops).
- Webcam/microphone always need separate explicit consent.
- No stealth capture, no UAC bypass, no credential theft.

## Data planes

1. **Control plane** — REST + JWT + WebSocket events  
2. **Media plane** — WebRTC video (desktop/webcam)  
3. **Input plane** — WebRTC data channel (mouse/keyboard) when session authorized  

## Deployment topology (aaPanel)

- Nginx (aaPanel) terminates TLS for `api.` / `signal.` / `admin.` domains.
- Backend binds `127.0.0.1:8080` only.
- MongoDB/Redis stay on the Docker internal network.
- Coturn exposes UDP/TCP TURN ports on the host (not through Nginx).
