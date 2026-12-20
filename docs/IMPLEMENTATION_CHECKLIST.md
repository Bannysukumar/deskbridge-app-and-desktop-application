# DeskBridge Implementation Checklist

## Phase 0 — Existing project inspection

- [x] Inspect folder structure
- [x] Identify Android package `com.desk.bridge`
- [x] Document Gradle/AGP versions
- [x] Create `docs/PROJECT_AUDIT.md`
- [x] Decide to keep Android at repo root

## Phase 1 — Project foundation

- [x] Monorepo folders (`clients/desktop`, `server/backend`, `admin/web`, `infrastructure`, `docs`)
- [x] Preserve Android Gradle root
- [x] Spring Boot scaffold + Maven Wrapper
- [x] Admin Vite/React scaffold
- [x] Desktop Tauri scaffold complete (`src-tauri` + Vite UI)
- [x] Docker Compose + Coturn + Nginx examples
- [x] `.env.example`, `.gitignore`, README, core docs
- [x] Verify Android Gradle still builds (`:app:assembleDebug`)
- [x] Verify backend compiles / tests (`mvnw test`)
- [x] Verify admin installs / builds (`npm run build`)
- [x] Verify desktop frontend builds (`npm run build`)
- [x] Full `tauri build` MSI + NSIS installers (unsigned; signing cert still operator-gated)

## Phase 2 — Backend

- [x] Users/auth JWT + refresh rotation
- [x] Devices + pairing
- [x] WebSocket presence/signaling (STOMP + ICE config)
- [x] REST APIs + validation (sessions/commands)
- [x] Mongo models/indexes annotations + Redis presence
- [x] Unit/context tests (JWT + Spring context with mocks)
- [x] Forgot/reset password token flow (optional SMTP via `SMTP_HOST`)
- [x] Mongo/Redis Testcontainers integration tests (auto-skip without Docker)
- [x] Auth endpoint rate limiting (login/register/refresh/forgot/reset)

## Phase 3 — Android

- [x] Enable Compose + Retrofit/DataStore networking
- [x] Splash/onboarding/auth screens
- [x] Dashboard + device list/pairing
- [x] Settings + logout
- [x] Remote desktop viewer screen
- [x] Push notification scaffolding (WorkManager poll + local notifications)
- [x] Hilt DI (NetworkModule + AppModule + HiltWorker)
- [x] Real FCM client path (Firebase Messaging + `google-services.json`; replace placeholder for prod)
- [x] Backend FCM Admin dispatch (`FCM_SERVICE_ACCOUNT_JSON`)

## Phase 4 — Windows desktop

- [x] Login / pairing / device key storage
- [x] System tray + heartbeat presence
- [x] Session approve/reject UX + sharing indicator
- [x] Monitoring metrics sampling/publish

## Phase 5 — Remote desktop

- [x] ICE config API + desktop signaling helpers
- [x] REST signaling poll/publish + session ACTIVE transition
- [x] Desktop getDisplayMedia publisher after approve
- [x] Android remote session UI + input signaling hooks
- [x] Native Android WebRTC video renderer (Stream WebRTC SDK)
- [x] Windows mouse/keyboard injection from signaling/datachannel
- [x] TURN soak checklist documented (`docs/TURN_SOAK.md`)

## Phase 6 — Advanced

- [x] Lock/shutdown/restart/sleep/hibernate commands (Windows agent)
- [x] WoL requirements doc
- [x] Metrics publish/latest APIs + agent sampling
- [x] File transfer authorization API (executables blocked)
- [x] Binary upload/download endpoints
- [x] Webcam consent request/approve + desktop getUserMedia
- [x] Notifications API + Android poll worker (`docs/PUSH.md`)

## Phase 7 — Admin dashboard

- [x] Admin auth gate (ROLE_ADMIN)
- [x] Stats + audit log views
- [x] Users/devices list views

## Phase 8 — Deployment

- [x] Compose + aaPanel docs present
- [x] Offline compose/env validator (`infrastructure/validate-stack.ps1`)
- [ ] Validated on live VPS with Docker (Docker Desktop install needs admin on this PC; run on VPS)

## Phase 9 — Testing and release

- [x] Android/backend/desktop/admin builds verified in loop
- [x] `docs/RELEASE.md` started
- [x] Security pen-test checklist (`docs/SECURITY_PENTEST.md`)
- [x] Signed Windows MSI + NSIS (`scripts/sign-windows.ps1`; self-signed/dev cert — swap OV/EV for SmartScreen)
