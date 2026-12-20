# DeskBridge Deployment on aaPanel (Linux VPS)

Use domains:

- `api.example.com`
- `signal.example.com` (optional alias to API if signaling shares the backend)
- `turn.example.com`
- `admin.example.com`

**Do not overwrite or disable existing aaPanel Nginx/Apache configs.** Add reverse proxies through aaPanel’s site/proxy UI.

## 1. Docker check / install

```bash
docker --version
docker compose version
```

If missing, install Docker Engine + Compose plugin per Docker’s Linux docs, then ensure the `docker` service starts on boot.

## 2. Deploy project files

```bash
cd /opt/deskbridge   # or your chosen path
# copy repo files
cp .env.example .env
nano .env            # strong secrets, public IP, domains
```

## 3–5. MongoDB, Redis, Spring Boot

```bash
docker compose up -d --build mongodb redis backend
docker compose ps
curl -fsS http://127.0.0.1:8080/api/v1/health
```

MongoDB and Redis have **no public ports** in the default compose file. Backend publishes `127.0.0.1:8080` only.

## 6. Coturn

1. Set `external-ip` and credentials in `infrastructure/coturn/turnserver.conf` and `.env`.
2. Open firewall UDP/TCP `3478` and UDP relay range `49160-49200` (adjust to match config).
3. Start Coturn:

```bash
docker compose up -d coturn
```

Coturn uses `network_mode: host` so TURN UDP works reliably.

## 7–10. Domains, SSL, reverse proxy, WebSocket

In aaPanel:

1. Create sites for `api.example.com` and `admin.example.com`.
2. Issue Let’s Encrypt certificates in aaPanel.
3. Add reverse proxy for API → `http://127.0.0.1:8080`.
4. Ensure WebSocket headers for `/ws/`:

```
Upgrade $http_upgrade
Connection "upgrade"
```

Example snippets: `infrastructure/nginx/deskbridge-aapanel-proxy.conf.example`.

Deploy admin static build to the admin site root (`npm run build` in `admin/web`).

## 11–12. Firewall

Allow:

- 80/443 (HTTP/HTTPS via aaPanel)
- TURN 3478 TCP/UDP
- TURN relay UDP range

Do **not** expose 27017 or 6379 publicly.

## 13. Persistent volumes

Compose volumes:

- `deskbridge_mongo_data`
- `deskbridge_redis_data`
- `deskbridge_transfers`

## 14. Backups

```bash
./infrastructure/scripts/backup-mongo.sh /opt/deskbridge/backups
```

Schedule via cron. Store backups off-box.

## 15. Logs

```bash
docker compose logs -f backend
docker compose logs -f mongodb redis coturn
```

## 16. Updates

```bash
git pull
docker compose build backend
docker compose up -d backend
```

## 17. Health checks

```bash
./infrastructure/scripts/healthcheck.sh
```

Also monitor aaPanel SSL expiry and disk usage for Docker volumes.
