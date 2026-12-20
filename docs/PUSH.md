# Push notifications

DeskBridge uses Firebase Cloud Messaging on Android plus optional Firebase Admin on the backend.

## Android (wired)

- `app/google-services.json` is present (replace with your Firebase Console file for production)
- Google Services Gradle plugin + Firebase Messaging dependency
- `DeskBridgeFirebaseMessagingService` handles `onNewToken` / `onMessageReceived`
- `PushTokenRegistrar` prefers a real FCM token; falls back to `wm-<androidId>` if fetch fails
- WorkManager poll remains as a backup when push is unavailable
- Android 13+ requests `POST_NOTIFICATIONS` at startup

## Backend (optional dispatch)

Set in `.env`:

```env
FCM_SERVICE_ACCOUNT_JSON=/path/to/firebase-service-account.json
```

When set, `FcmPushClient` sends via Firebase Admin SDK. When unset, notifications are stored + WebSocket-published and only logged for push.

## Operator steps for live push

1. Create a Firebase project and Android app with package `com.desk.bridge`.
2. Download real `google-services.json` into `app/` (overwrite the placeholder).
3. Download a service-account JSON for FCM and mount/set `FCM_SERVICE_ACCOUNT_JSON` on the server.
