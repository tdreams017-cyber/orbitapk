# SMART ORBIT INTERNET — Control Plane API Documentation

Base URL: Deployed Google Cloud Run service (`ORBIT_CONTROL_PLANE_URL`)

## 1. Health Check
- **GET `/healthz`**
- **Response `200 OK`:**
  ```json
  {
    "status": "ok",
    "service": "smart-orbit-control-plane",
    "region": "europe-west2",
    "firebaseProjectId": "gen-lang-client-0993111284",
    "ntnAdaptersReady": true
  }
  ```

## 2. Satellite Provider Adapter Registry
- **GET `/v1/providers/status`**
- Returns status of server-side adapters (`ast_spacemobile`, `starlink_d2c`, `carrier_3gpp_ntn`). Satellite operator credentials are stored strictly in Google Cloud Secret Manager and never embedded in the Android APK.

## 3. Free Connectivity Sponsorship Pools
- **GET `/v1/sponsorship/pool`**
- Returns active sponsored data pools (`subscriptionFeeUsd: 0`, `model: "FREE_SPONSORED_CONNECTIVITY"`).

## 4. Anonymized Telemetry Ingestion
- **POST `/v1/telemetry/ingest`**
- **Request Body:**
  ```json
  {
    "anonymizedSessionId": "anon_8391f",
    "networkType": "5G NR SA",
    "compatibilityTier": "D",
    "latencyMs": 21,
    "downloadMbps": 84.5,
    "packetLossPercent": 0.0,
    "simulated": false
  }
  ```
- **Response `202 Accepted`:**
  ```json
  {
    "accepted": true,
    "pubsubMessageId": "pubsub_9a1b2c3d4e5f",
    "sponsorshipPoolStatus": "FREE_SPONSORED_ACTIVE"
  }
  ```

## 5. Admin Overview
- **GET `/v1/admin/overview`**
- Returns aggregated telemetry ring buffer, sponsorship pool balances, and satellite adapter readiness.
