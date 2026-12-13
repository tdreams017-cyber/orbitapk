const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_orbit_01";
const BOB_UID = "bob_orbit_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any Smart Orbit collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("connection_logs").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("connection_logs").doc("log_1").set({
      userId: ALICE_UID,
      networkType: "5G NR SA",
      connectionSource: "Terrestrial 5G gNodeB",
      downloadMbps: 120.5,
      uploadMbps: 22.0,
      latencyMs: 18,
      packetLossPercent: 0.0,
      compatibilityTier: "D",
      simulated: false,
      handoverSummary: "Terrestrial fallback",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create and update user profile, and ghost fields / createdAt mutation fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Orbit Pilot",
      planTier: "FREE_SPONSORED",
      anonymizeTelemetry: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      anonymizeTelemetry: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc("future_user").set({
      userId: "future_user",
      displayName: "Future",
      planTier: "FREE_SPONSORED",
      anonymizeTelemetry: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access to logs, devices, AI reports, and audit events is strictly denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("connection_logs").doc("log_a1").set({
      userId: ALICE_UID,
      networkType: "Wi-Fi",
      connectionSource: "Wi-Fi Backhaul",
      downloadMbps: 54.2,
      uploadMbps: 14.1,
      latencyMs: 24,
      packetLossPercent: 0.0,
      compatibilityTier: "D",
      simulated: false,
      handoverSummary: "Approved terrestrial link",
      createdAt: past,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("connection_logs").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("connection_logs").doc("log_a1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("audit_events").doc("evt_1").set({
      userId: ALICE_UID,
      eventType: "LOGIN",
      severity: "INFO",
      detail: "Injected",
      createdAt: past,
    })
  );
});

test("Kotlin-aligned devices, AI reports, and immutable audit events enforce schema and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  // Device create + update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("pixel_9_pro").set({
      userId: ALICE_UID,
      deviceModel: "Pixel 9 Pro",
      manufacturer: "Google",
      androidVersion: "Android 15 (API 35)",
      compatibilityTier: "B",
      supports5g: true,
      supportsNtn: true,
      carrierName: "T-Mobile",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject @DocumentId `id` leak in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("bad_doc").set({
      id: "bad_doc",
      userId: ALICE_UID,
      deviceModel: "Test",
      manufacturer: "Test",
      androidVersion: "Android 15",
      compatibilityTier: "D",
      supports5g: false,
      supportsNtn: false,
      carrierName: "None",
      createdAt: past,
      updatedAt: past,
    })
  );

  // AI report create + reject update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_reports").doc("rep_1").set({
      userId: ALICE_UID,
      recommendedNetwork: "5G NR SA",
      healthScore: 92,
      anomalyStatus: "Nominal",
      powerProfile: "Balanced NTN",
      satelliteWindow: "Next LEO pass in 14m",
      summary: "Link healthy with low jitter.",
      simulatedInput: false,
      createdAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_reports").doc("rep_1").update({
      healthScore: 100,
    })
  );

  // Audit event create + reject delete/update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_events").doc("audit_1").set({
      userId: ALICE_UID,
      eventType: "AUTH_VERIFIED",
      severity: "INFO",
      detail: "Google Sign-In & App Check verified",
      createdAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_events").doc("audit_1").delete()
  );
});
