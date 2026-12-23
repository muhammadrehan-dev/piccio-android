# Piccio — Native Android (Kotlin + Jetpack Compose + Signal E2EE)

Piccio is a lightweight, high-speed **native Android** end-to-end encrypted messaging, group chat, and voice/video calling app connected to the live Rust backend (`https://piccio.muhammadrehan-dev.me`).

## Performance & Zero-Knowledge Architecture
- **Instant Cold Start**: Native Android ART + `SplashScreen` API, lightweight manual `AppContainer` DI (zero Hilt/KSP overhead), single-read Android Keystore AES-256-GCM vault, and raw 256-bit hex key (`PRAGMA key = "x'...'"`) SQLCipher DB (<15 ms open).
- **Lazy Call Engine**: WebRTC & LiveKit native libraries initialize only when a voice/video call begins, keeping idle RAM low on 3 GB RAM phones.
- **Signal Protocol E2EE (`signal-protocol-android`)**: Native C/JNI Curve25519 X3DH + Double Ratchet (1:1 per-device), Group Sender Keys (with rotation on member removal), OPK auto-replenishment (`< 20`), and 60-digit Safety Numbers.
- **Hardware-Accelerated Encrypted Media**: BoringSSL/Conscrypt AES-256-GCM (25 MB limit) for images, voice notes, and files.
- **Voice & Video Calls**:
  - 1:1 P2P WebRTC (`livekit.org.webrtc.*`) with `max-bundle`, hardware AEC/NS, Android 12+ dual-speaker routing (`setCommunicationDevice`), remote volume boost, and `FLAG_KEEP_SCREEN_ON` for video calls.
  - Multi-party Group Calls via `livekit-android` with SFrame E2EE enabled.
- **In-Process Native FCM Wake-Ups**: `PiccioMessagingService` handles `new_message` (short-lived `/ws` sync with expired JWT auto-refresh) and `incoming_call` (native Android `CallStyle` full-screen incoming call notification).

## Build & Run

```powershell
# Run JVM E2EE & AES-GCM unit tests
.\gradlew.bat testDebugUnitTest

# Build & install Debug APK
.\gradlew.bat installDebug

# Build Release APK (R8 shrunk, fastest cold start & lowest RAM)
.\gradlew.bat assembleRelease
```
