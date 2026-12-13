# Partnerships, Spectrum & Regulatory Licensing Checklist

Providing Direct-to-Device Satellite Internet legally and reliably requires multi-party agreements beyond app code:

## 1. Space & Direct-to-Cell Partners
- **AST SpaceMobile:** Commercial roaming & MNO spectrum-sharing integration (3GPP cellular bands directly to unmodified smartphones). Google is an existing strategic investor/partner in AST SpaceMobile.
- **Starlink Direct-to-Cell (SpaceX):** Carrier roaming partnership for LTE/5G PCS spectrum from LEO satellites (Google Cloud already operates ground-station / networking backhaul partnerships with SpaceX).
- **3GPP Rel-17 / Rel-18 NTN Operators:** S-band / L-band / Ka-band MSS & FSS operators supporting standardized NR-NTN.

## 2. Telecom Operators (MNOs)
- PLMN roaming interconnect & IMS/5GC UPF peering.
- Zero-rating / sponsored-data billing codes so end-users incur **$0** charges under the Free Connectivity Infrastructure model.
- SIM/eSIM NTN entitlement provisioning (`CarrierConfig` updates for Android `SatelliteManager`).

## 3. Regulatory & Spectrum Licensing
- National telecom regulator authorizations (e.g., FCC SCS Supplemental Coverage from Space, Ofcom, ITU Radio Regulations, national ministries of communications).
- Lawful-intercept and emergency calling (E911/112) routing compliance via partner MNO core networks.
- GDPR / data-minimization compliance: SMART ORBIT collects anonymized RF telemetry only and never inspects user traffic payloads or Wi-Fi credentials.
