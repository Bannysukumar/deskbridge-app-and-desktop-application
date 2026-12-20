# DeskBridge Windows Desktop

## Location

`clients/desktop/` — Tauri 2 + Rust + React + TypeScript + Vite

## Responsibilities

- Login and device registration / QR pairing
- System tray presence with visible icon
- Authorized screen capture + WebRTC publish
- Mouse/keyboard input execution when session authorized
- Power management via Windows APIs
- Metrics (CPU/RAM/disk/network)
- File transfer under authorization
- Webcam streaming only with explicit consent + on-screen indicator
- Session approve/reject/terminate notifications
- Auto-reconnect of control channel

## Security UX

- Visible indicator during screen sharing and webcam streaming
- Separate consent for camera/microphone
- No hidden capture, stealth install, or security bypasses

## Develop

```bash
cd clients/desktop
npm install
npm run tauri dev
```

Requires Rust toolchain and Windows WebView2.
