# DeskBridge Database

## MongoDB (durable)

| Collection | Purpose |
|------------|---------|
| `users` | Accounts (password hashes only) |
| `devices` | Windows PCs |
| `mobile_devices` | Android endpoints / push tokens |
| `device_pairings` | Pairing records (expired docs cleaned) |
| `remote_sessions` | Session lifecycle + history |
| `commands` | Power/control command audit |
| `device_metrics` | CPU/RAM/disk/network samples |
| `file_transfers` | Transfer metadata + auth trail |
| `audit_logs` | Security-relevant actions |
| `notifications` | User notifications |
| `refresh_tokens` | Hashed refresh tokens only |
| `security_events` | Alerts / anomalies |
| `admin_users` | Admin identities / roles |
| `user_settings` | Preferences including unattended access flags |

### Index guidelines

- Unique: `users.email`, `devices.deviceKey`, `refresh_tokens.tokenHash`
- TTL: short-lived pairing codes, expired refresh tokens, ephemeral metrics if retained briefly
- Compound: `remote_sessions.userId + createdAt`, `devices.ownerId + status`

Never store plaintext passwords, refresh tokens, or TURN secrets in documents.

## Redis (ephemeral)

| Key pattern | Purpose |
|-------------|---------|
| `presence:device:{id}` | Online heartbeat |
| `ws:session:{id}` | WebSocket connection mapping |
| `pairing:{code}` | Short-lived pairing codes |
| `ratelimit:{bucket}` | Rate limiting |
| `lock:{resource}` | Distributed locks |
| `session:tmp:{id}` | Short-lived session state |

Redis is **not** the system of record.
