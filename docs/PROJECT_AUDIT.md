# DeskBridge — Project Audit (Phase 0)

**Date:** 2026-12-20  
**Root path:** `c:\Users\banny\Downloads\New folder (21)`  
**Status:** Phase 0 complete — existing Android project preserved at repository root

---

## 1. What already exists

| Item | Value |
|------|--------|
| Project type | Android Studio application (Kotlin) |
| Root Gradle name | `DeskBridge` (`settings.gradle.kts`) |
| Application ID / namespace | `com.desk.bridge` |
| Module | `:app` |
| UI | Traditional Views + XML layout (`activity_main.xml`) — Hello World |
| Theme | Material 3 (`Theme.Material3.DayNight.NoActionBar`) |
| AGP | 9.5.3 |
| Gradle | 9.6.0 |
| minSdk / targetSdk / compileSdk | 26 / 37 / 37 |
| Java bytecode | 11 |
| Compose | Not yet enabled |
| Kotlin plugin | Not yet declared in version catalog (AGP-managed toolchain) |

### Key Android files (unchanged location)

- `settings.gradle.kts` — includes `:app`, root name DeskBridge
- `build.gradle.kts` — top-level plugins
- `app/build.gradle.kts` — application module
- `app/src/main/java/com/desk/bridge/MainActivity.kt`
- `app/src/main/AndroidManifest.xml`
- `gradle/libs.versions.toml`
- `local.properties` — Android SDK path (local only, not committed)

---

## 2. Actual folder structure BEFORE Phase 1

```
DeskBridge/   (folder name on disk: "New folder (21)")
├── .gradle/
├── .idea/
├── app/
│   ├── build.gradle.kts
│   └── src/main/...  (Hello World MainActivity + XML)
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── local.properties
└── .gitignore
```

---

## 3. Preservation decision (critical)

**The Android Gradle project stays at the repository root.**

Moving it under `clients/android/` would break the already-opened Android Studio project
(relative paths, IDE modules, Gradle wrapper, `local.properties`).

Adapted monorepo layout:

```
DeskBridge/                          # SAME root — Android Gradle project lives here
│
├── app/                             # EXISTING Android module (preserved)
├── gradle/                          # EXISTING Android Gradle config (preserved)
├── settings.gradle.kts              # EXISTING (preserved; still includes :app)
├── build.gradle.kts                 # EXISTING (preserved)
├── gradlew / gradlew.bat            # EXISTING (preserved)
│
├── clients/
│   └── desktop/                     # NEW — Tauri 2 + React + TypeScript
│
├── server/
│   └── backend/                     # NEW — Spring Boot 3 (Java 21, Maven)
│
├── admin/
│   └── web/                         # NEW — Admin dashboard (Vite + React + TS)
│
├── infrastructure/
│   ├── docker/
│   ├── coturn/
│   ├── nginx/
│   └── scripts/
│
├── docs/
├── docker-compose.yml
├── .env.example
├── .gitignore                       # Extended for monorepo
└── README.md
```

> Note: Spec path `clients/android/` is intentionally **not** used as a second Android project.
> Documentation treats root `app/` as the DeskBridge Android client.

---

## 4. Compatibility notes

| Topic | Finding | Action |
|-------|---------|--------|
| Nested Gradle/Android project | Do not create another Android root | Keep single Gradle root |
| Compose migration | Current UI is Views/XML | Phase 3 enables Compose + Material 3 |
| AGP 9.5.3 | Modern; uses `compileSdk { version = release(37) }` | Preserve style when upgrading module |
| Hilt / Room / Retrofit | Not present | Add in Phase 3 via version catalog |
| Maven CLI | Not installed on this machine | Use Maven Wrapper in `server/backend` |
| Docker Desktop | Not installed on this machine | Compose files still created; run on VPS |
| Node / Rust / Java 21 | Available | Sufficient for desktop + backend local builds |

---

## 5. Environment prerequisites

### Already available (dev machine)

- OpenJDK 21
- Node.js v24 + npm
- Rust / Cargo
- Git
- Android SDK (via `local.properties`)

### Required / recommended

| Dependency | Purpose | Status |
|------------|---------|--------|
| Android Studio | Build/run Android app | Assumed (project opened there) |
| JDK 21 | Spring Boot | Installed |
| Maven Wrapper | Backend builds without global Maven | Will be generated |
| Node 20+ | Desktop UI + Admin | Installed |
| Rust stable | Tauri backend | Installed |
| WebView2 (Windows) | Tauri runtime | Typical on Win10/11 |
| Docker + Compose | Local/prod containers | **Missing locally** — use VPS / install later |
| Domain + SSL | api / signal / turn / admin | User provides on aaPanel VPS |
| Coturn public IP / ports | TURN UDP/TCP | User configures on VPS |

### User-provided later (do not hardcode)

- JWT signing secrets
- MongoDB / Redis passwords
- TURN shared secret
- FCM / push credentials (if used)
- Code-signing cert for Windows installer
- Production domain names

---

## 6. Phase checklist

| Phase | Scope | Status |
|-------|--------|--------|
| 0 | Inspection + audit | **Done** |
| 1 | Monorepo foundation (desktop, backend, admin, docker, docs) | Next |
| 2 | Backend auth, devices, pairing, WebSocket, REST, tests | Pending |
| 3 | Android Compose upgrade, auth, dashboard, pairing | Pending |
| 4 | Windows desktop login, pairing, tray, presence | Pending |
| 5 | WebRTC remote desktop + input + TURN | Pending |
| 6 | Power, files, webcam consent, monitoring, notifications | Pending |
| 7 | Admin dashboard | Pending |
| 8 | aaPanel deployment | Pending |
| 9 | Testing and release | Pending |

---

## 7. Risks / constraints

1. **Do not move** `app/`, `settings.gradle.kts`, or the Gradle wrapper.
2. Root `.gitignore` must keep ignoring `local.properties` and Android build artifacts while also covering Node/Rust/Java outputs.
3. Docker cannot be verified on this machine until Docker is installed or deployment runs on the VPS.
4. Wake-on-LAN cannot wake a PC with no network path to the NIC; hardware/BIOS requirements will be documented in Phase 6/8.
5. Remote control, screen capture, and webcam require explicit authorization/consent UX — no stealth features.

---

## 8. Next action

Proceed to **Phase 1 — Project foundation** inside this same root folder without relocating the Android project.
