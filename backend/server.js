const http = require("node:http");
const crypto = require("node:crypto");

const PORT = Number(process.env.PORT || 8080);
const REGION = process.env.CLOUD_RUN_REGION || "europe-west2";
const FIREBASE_PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0993111284";

const inMemoryAuditBuffer = [];

const sponsorshipPools = [
  {
    poolId: "universal_rural_grant_01",
    sponsor: "Global Universal Connectivity Initiative",
    allocationGbMonthly: 250000,
    remainingGbMonthly: 218420,
    zeroUserCost: true,
    status: "ACTIVE",
  },
  {
    poolId: "mno_zero_rating_pool",
    sponsor: "Partner MNO NTN Roaming Alliance",
    allocationGbMonthly: 500000,
    remainingGbMonthly: 461900,
    zeroUserCost: true,
    status: "ACTIVE",
  },
];

const satelliteAdapters = [
  {
    id: "ast_spacemobile",
    name: "AST SpaceMobile Direct-to-Device",
    standard: "3GPP Rel-17 / Cellular Bands",
    mode: "ADAPTER_READY_AWAITING_CARRIER_KEYS",
    googlePartnership: "Google strategic investor & Android ecosystem partner",
  },
  {
    id: "starlink_d2c",
    name: "Starlink Direct-to-Cell",
    standard: "LEO LTE/5G PCS Spectrum",
    mode: "ADAPTER_READY_AWAITING_MNO_ROAMING",
    googlePartnership: "Google Cloud ground-station & networking backhaul partner",
  },
  {
    id: "carrier_3gpp_ntn",
    name: "3GPP Rel-17/18 NTN 5GC Interconnect",
    standard: "5G NR-NTN / NB-IoT NTN",
    mode: "STANDBY",
    googlePartnership: "GKE / Cloud Run UPF orchestration ready",
  },
];

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let raw = "";
    req.on("data", (chunk) => {
      raw += chunk;
      if (raw.length > 65536) {
        reject(new Error("Payload too large"));
      }
    });
    req.on("end", () => {
      try {
        resolve(raw ? JSON.parse(raw) : {});
      } catch (err) {
        reject(err);
      }
    });
    req.on("error", reject);
  });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);

  if (req.method === "GET" && url.pathname === "/healthz") {
    return sendJson(res, 200, {
      status: "ok",
      service: "smart-orbit-control-plane",
      region: REGION,
      firebaseProjectId: FIREBASE_PROJECT_ID,
      ntnAdaptersReady: true,
    });
  }

  if (req.method === "GET" && url.pathname === "/v1/providers/status") {
    return sendJson(res, 200, {
      updatedAt: new Date().toISOString(),
      note: "Space segment and MNO credentials are provisioned strictly server-side via Secret Manager.",
      adapters: satelliteAdapters,
    });
  }

  if (req.method === "GET" && url.pathname === "/v1/sponsorship/pool") {
    return sendJson(res, 200, {
      subscriptionFeeUsd: 0,
      model: "FREE_SPONSORED_CONNECTIVITY",
      pools: sponsorshipPools,
    });
  }

  if (req.method === "POST" && url.pathname === "/v1/telemetry/ingest") {
    try {
      const payload = await readJsonBody(req);
      if (!payload || typeof payload.networkType !== "string" || typeof payload.compatibilityTier !== "string") {
        return sendJson(res, 400, { error: "Invalid anonymized telemetry payload" });
      }
      const messageId = `pubsub_${crypto.randomBytes(6).toString("hex")}`;
      inMemoryAuditBuffer.unshift({
        messageId,
        networkType: payload.networkType.slice(0, 60),
        compatibilityTier: payload.compatibilityTier.slice(0, 2),
        latencyMs: Number(payload.latencyMs || 0),
        downloadMbps: Number(payload.downloadMbps || 0),
        simulated: Boolean(payload.simulated),
        receivedAt: new Date().toISOString(),
      });
      if (inMemoryAuditBuffer.length > 100) inMemoryAuditBuffer.pop();

      return sendJson(res, 202, {
        accepted: true,
        pubsubMessageId: messageId,
        sponsorshipPoolStatus: "FREE_SPONSORED_ACTIVE",
      });
    } catch (err) {
      return sendJson(res, 400, { error: err.message || "Bad request" });
    }
  }

  if (req.method === "GET" && url.pathname === "/v1/admin/overview") {
    return sendJson(res, 200, {
      service: "SMART ORBIT INTERNET Admin Control Plane",
      recentTelemetryCount: inMemoryAuditBuffer.length,
      recentTelemetry: inMemoryAuditBuffer.slice(0, 20),
      sponsorshipPools,
      adapters: satelliteAdapters,
    });
  }

  return sendJson(res, 404, { error: "Route not found" });
});

if (require.main === module) {
  server.listen(PORT, () => {
    console.log(`SMART ORBIT control plane listening on port ${PORT}`);
  });
}

module.exports = { server };
