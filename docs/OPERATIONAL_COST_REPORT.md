# SMART ORBIT INTERNET — Operational Cost & Free-Access Sustainability Report

## 1. End-User Pricing Model
- **Consumer Subscription:** **$0.00 / month** (Free Sponsored Connectivity Infrastructure).
- **Sustainability Mechanisms:**
  1. Universal Connectivity Grants (NGO / UN / World Bank digital-inclusion funds).
  2. MNO Zero-Rating & Rural Coverage Obligation Offsets.
  3. Enterprise / Public-Sector Sponsored Data Pools (education, emergency response, agriculture).
  4. Capped Free Tier + Sponsored Institutional Expansion.

## 2. Estimated Monthly Cloud Infrastructure Cost (10,000 Active Monthly Users)
| Service | Usage Tier / Estimate | Est. Monthly Cost (USD) |
|---|---|---|
| Firebase Authentication | Google Sign-In (<50k MAU) | $0 (Spark/Free tier) |
| Cloud Firestore (Enterprise) | ~3M reads, 1M writes | ~$3 – $8 |
| Firebase AI Logic (Gemini) | `gemini-4-hydrogen` + `flash-lite` failover | ~$15 – $45 |
| Google Cloud Run | 1–2 min instances / scale-to-zero | ~$5 – $20 |
| BigQuery + Pub/Sub (optional) | Anonymized telemetry analytics | ~$5 – $15 |
| **Total Cloud Control Plane** | **Per 10,000 MAU** | **~$28 – $88 / month** |

## 3. Space & Carrier Wholesale Bandwidth Cost (External to Google Cloud)
- Direct-to-Device LEO wholesale capacity is billed per GB or per active roaming subscriber by satellite/MNO partners (typically $0.50–$3.00 per active user/month depending on capped data tier, covered by institutional sponsors/grants rather than end users).
