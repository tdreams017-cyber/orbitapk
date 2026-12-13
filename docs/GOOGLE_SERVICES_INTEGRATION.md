# Google Services & Android Connectivity Integration Guide

## Provisioned Google & Firebase Stack
- **Firebase Project ID:** `gen-lang-client-0993111284`
- **Firestore Enterprise Database ID:** `ai-studio-android-smartorb-796037c5-054b-43c7-8d77-88962a6d405c`
- **Firebase Authentication:** Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` and `GetGoogleIdOption`).
- **Firebase AI Logic (`Firebase.ai`):** Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with automatic transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`). Secured via **Firebase App Check** (`DebugAppCheckProviderFactory` in debug, `RecaptchaAppCheckProviderFactory` in release) — no `GEMINI_API_KEY` required in the APK.

## Android Connectivity & Satellite APIs
- `PROPERTY_SATELLITE_DATA_OPTIMIZED` in `AndroidManifest.xml` declares constrained-network readiness to Android OS.
- `SatelliteConnectivityEngine` removes `NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED` on API 36+ `NetworkRequest` objects and inspects `NetworkCapabilities.TRANSPORT_SATELLITE` (API 35+).
- `DeviceCompatibilityEngine` queries `android.telephony.satellite.SatelliteManager` (API 35+) and `TelephonyManager` to prevent false satellite UI toggles on unsupported devices.

## Optional Production GCP Extensions
- **Pub/Sub + BigQuery:** Route `POST /v1/telemetry/ingest` events from Cloud Run to Pub/Sub topic `smart-orbit-telemetry` and stream into BigQuery partitioned tables for regional coverage heatmaps.
- **Google Maps Platform:** Bind Maps SDK key via AI Studio Secrets / Cloud Run proxy for interactive vector map tiles when commercial deployment begins.
