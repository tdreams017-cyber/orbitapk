# SMART ORBIT INTERNET — System Architecture

**Motto:** *"الإنترنت في كل مكان، بلا حدود."*

## Strict Separation of Architectural Layers

SMART ORBIT INTERNET strictly separates responsibilities so cloud services are never confused with physical satellite radio transmission:

1. **A. Cloud Infrastructure (Google Cloud & Firebase)**
   - **Firebase Authentication (Google Sign-In via Credential Manager):** User identity and zero-trust session gating.
   - **Firebase Firestore (Enterprise Named Database):** Scoped user telemetry logs, compatibility audits, AI optimization reports, and immutable security audit events.
   - **Firebase AI Logic (`Firebase.ai` + App Check):** `ORBIT AI NETWORK MANAGER` powered by `gemini-4-hydrogen` with automatic failover to `gemini-3.5-flash-lite`.
   - **Google Cloud Run (`backend/server.js`):** Stateless HTTP control plane for telemetry ingestion, sponsorship pool accounting, provider adapter registry, and admin oversight.
   - **Pub/Sub & BigQuery (Production Expansion):** Asynchronous telemetry fan-out and anonymized fleet-wide network quality analytics.
   - **Cloud Storage:** Archived firmware compatibility tables and exported operational reports.

2. **B. Space Segment (LEO & 3GPP NTN Constellations)**
   - Physical RF transmission, orbital ephemeris, regenerative/bent-pipe gNodeB payloads, and inter-satellite links reside strictly with satellite operators (AST SpaceMobile BlueBird, Starlink Direct-to-Cell, 3GPP Rel-17/18 NTN operators).
   - Google Cloud provides ground-station backhaul and compute, **not** free consumer satellite RF access.

3. **C. Telecom Operators (MNO Partners)**
   - Licensed cellular spectrum sharing, PLMN roaming agreements, SIM/eSIM entitlement, and 5G Core (5GC/UPF) interconnect.

4. **D. Android Platform APIs**
   - `ConnectivityManager` (`NET_CAPABILITY_INTERNET`, `NET_CAPABILITY_VALIDATED`, `TRANSPORT_SATELLITE`, `NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED` removal for constrained links).
   - `android.telephony.PROPERTY_SATELLITE_DATA_OPTIMIZED` manifest self-identification.
   - `TelephonyManager` (`dataNetworkType`, `signalStrength`, carrier PLMN) and Android 15+ `SatelliteManager` probe.
   - `DeviceCompatibilityEngine` (Tiers A–E) + `Orbit5gEngine` + `OneTapConnectOrchestrator`.

5. **E. Funding & Operations Model (Free Connectivity Infrastructure)**
   - Zero consumer subscription fees ($0/month end-user target).
   - Backed by Universal Connectivity Grants, NGO/public-sector sponsorships, MNO zero-rating pools, and sponsored data tiers.
