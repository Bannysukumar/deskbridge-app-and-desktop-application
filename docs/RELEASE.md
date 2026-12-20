# DeskBridge Release Notes (in progress)

## Verified locally

- Android `:app:assembleDebug` (Compose + Hilt + WebRTC + WorkManager)
- Backend `mvnw test` (unit + context; Testcontainers skip without Docker)
- Desktop Vite build + Rust `cargo check` / debug agent
- Desktop `tauri build` → MSI + NSIS under `clients/desktop/src-tauri/target/release/bundle/`
- Admin Vite build

## Remaining operator-gated items

- Live Docker / aaPanel stack validation (install Docker Desktop as admin, or deploy on VPS)
- Replace placeholder `app/google-services.json` + set `FCM_SERVICE_ACCOUNT_JSON` for live push
- Swap self-signed Windows cert for OV/EV code-signing (SmartScreen)
- SMTP credentials for password-reset email delivery (`SMTP_*` in `.env`)
- TURN soak on a real network (`docs/TURN_SOAK.md`)
- Execute `docs/SECURITY_PENTEST.md` against the staging VPS

## Operator checklist

1. Copy `.env.example` → `.env` with strong secrets.
2. Deploy with `docker compose` on the aaPanel VPS.
3. Configure reverse proxy + SSL per `docs/DEPLOYMENT_AAPANEL.md`.
4. Open TURN UDP ports.
5. Bootstrap admin via `ADMIN_BOOTSTRAP_*`.
6. Install Android + Windows agents and pair.
7. Run the security pen-test checklist before production traffic.
