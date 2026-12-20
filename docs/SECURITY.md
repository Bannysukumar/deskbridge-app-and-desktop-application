# DeskBridge Security

## Authentication

- Access JWT (short TTL) + refresh token rotation
- Passwords hashed with BCrypt
- Refresh tokens stored hashed; revoked on logout
- Role-based authorization (`USER`, `ADMIN`, device-scoped claims)

## Device pairing

- Short-lived pairing codes / QR payloads in Redis
- Owner must authorize pairing
- Devices can be revoked; revoked devices cannot join sessions

## Session authorization

- Every remote-control request is authenticated and authorized against device ownership / grants
- Unattended access is an explicit owner setting for permitted screen/input/power ops
- Webcam and microphone always require separate explicit consent
- Active screen/webcam sessions show a visible indicator on Windows

## Boundaries (non-negotiable)

DeskBridge must **not**:

- Capture screen or webcam without authorization/consent
- Bypass Windows UAC, secure desktop, antivirus, or camera privacy controls
- Install stealth persistence or steal credentials
- Expose MongoDB/Redis publicly

## Transport

- TLS at the aaPanel reverse proxy
- WebSocket upgrades over WSS
- TURN credentials from server configuration (never hardcode production secrets)

## File transfer

- AuthZ checks per transfer
- Size limits and type validation
- Transfer history / audit trail

## Wake-on-LAN limits

A powered-off PC cannot receive normal internet commands. WoL requires:

- BIOS/UEFI WoL enabled
- NIC magic-packet support
- Network path that can deliver the packet (often LAN/broadcast or configured relay)

Document these hardware/network requirements for operators; do not claim remote power-on without them.
