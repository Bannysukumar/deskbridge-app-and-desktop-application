# TURN soak / fallback checklist

Use after Coturn is deployed on the VPS.

1. Confirm `turn.example.com` DNS A record points to the VPS public IP.
2. Open UDP/TCP `3478` and UDP relay range from `infrastructure/coturn/turnserver.conf`.
3. Set matching credentials in `.env` (`TURN_*`) and restart `backend` + `coturn`.
4. From Android and Windows, fetch `/api/v1/webrtc/ice-servers` while authenticated and verify TURN URLs appear.
5. Force relay-only on one client (WebRTC `iceTransportPolicy: 'relay'`) and complete a short remote session.
6. Watch Coturn logs for allocate/createPermission success; confirm media continues across NAT.
7. Repeat on cellular + home Wi-Fi combinations.

Pass criteria: session reaches ACTIVE, video/input works with relay-only ICE, no backend 5xx during signaling.
