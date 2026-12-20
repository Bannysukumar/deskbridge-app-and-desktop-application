# DeskBridge Android Client

## Location

The Android project remains at the **repository root** (`app/` module, package `com.desk.bridge`).

Do not create a second Android project under `clients/android/`.

## Stack

- Jetpack Compose + Material 3
- Hilt DI (Application / Activity / WorkManager)
- Retrofit / OkHttp / Moshi
- DataStore auth session
- WorkManager notification poll (FCM when `google-services.json` is provided)
- Stream WebRTC Android SDK for remote desktop viewer

## Build

Open the repo root in Android Studio and run `:app`.

```bash
./gradlew :app:assembleDebug
```

Debug API base URL defaults to the emulator host loopback: `http://10.0.2.2:8080/api/v1/`.

Release API base URL defaults to `https://api.deskbridge.local/api/v1/` and can be overridden:

```bash
./gradlew :app:assembleRelease -PdeskbridgeApiBaseUrl=https://your.api.host/api/v1/
```
