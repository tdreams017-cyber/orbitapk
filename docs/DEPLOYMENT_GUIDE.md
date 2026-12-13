# SMART ORBIT INTERNET — Deployment Guide

## 1. Android APK / AAB Build
1. Ensure Firebase is provisioned (`app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`).
2. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
3. Run unit & Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Build release App Bundle (for Google Play):
   ```bash
   ./gradlew :app:bundleRelease
   ```

## 2. Firestore Security Rules Verification & Deployment
1. Start the local Firestore emulator (port `8085`):
   ```bash
   firebase emulators:start --only firestore --project demo-no-project
   ```
2. Run Kotlin-aligned security rules test suite:
   ```bash
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```
3. Deploy rules to the provisioned named database (`ai-studio-android-smartorb-796037c5-054b-43c7-8d77-88962a6d405c`).

## 3. Google Cloud Run Control Plane Deployment
```bash
cd backend
gcloud run deploy smart-orbit-control-plane \
  --source . \
  --region europe-west2 \
  --allow-unauthenticated=false
```
Store MNO and Satellite Partner API keys exclusively in **Google Cloud Secret Manager** and mount them as Cloud Run environment secrets — never inside the Android APK.
