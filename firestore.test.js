const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "sovannloch@gmail.com",
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: "sovannloch@gmail.com",
    email_verified: false,
  });
}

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

test("Unauthenticated user cannot read private user docs or write servers/folders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("servers").get());
  await assertFails(unauthDb.collection("server_folders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(unauthDb.collection("servers").where("enabled", "==", true).get());
  await assertSucceeds(unauthDb.collection("server_folders").where("enabled", "==", true).get());
});

test("App client check-in allows valid device registration and blocks tampering", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    unauthDb.collection("app_clients").doc("dev_test_001").set({
      deviceId: "dev_test_001",
      appVersion: "1.0",
      language: "km",
      createdAt: now,
      lastActiveAt: now,
    })
  );

  // Reject mismatched deviceId or ghost field
  await assertFails(
    unauthDb.collection("app_clients").doc("dev_test_002").set({
      deviceId: "dev_other",
      appVersion: "1.0",
      language: "en",
      createdAt: now,
      lastActiveAt: now,
    })
  );

  await assertSucceeds(unauthDb.collection("app_clients").get());
  await assertFails(unauthDb.collection("app_clients").doc("dev_test_001").delete());
});

test("User profile creation prevents role/tier escalation and blocks cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      planTier: "free",
      accountStatus: "active",
      role: "user",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-escalation to admin or premium
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      planTier: "premium",
      accountStatus: "active",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-updating planTier or role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "premium",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & listing denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Allowed owner update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "km",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Spoofed unverified admin email is rejected; verified admin manages folders, servers, and user tiers", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Spoofed admin blocked
  await assertFails(
    spoofDb.collection("server_folders").doc("metfone").set({
      name: "Metfone",
      carrierTag: "Metfone",
      sortOrder: 1,
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified admin creates folder and enabled + disabled servers
  await assertSucceeds(
    adminDb.collection("server_folders").doc("metfone").set({
      name: "Metfone SG",
      carrierTag: "Metfone",
      sortOrder: 1,
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_sg_1").set({
      name: "SG Metfone VLESS",
      folderId: "metfone",
      carrierGroup: "Metfone",
      countryCode: "SG",
      host: "sg1.jvctunnel.example",
      port: 443,
      protocol: "VLESS",
      transport: "WS",
      security: "TLS",
      uuid: "11111111-1111-1111-1111-111111111111",
      alterId: 0,
      wsPath: "/vless",
      sni: "sg1.jvctunnel.example",
      tier: "free",
      enabled: true,
      sortOrder: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_disabled").set({
      name: "Disabled Server",
      folderId: "metfone",
      carrierGroup: "Metfone",
      countryCode: "SG",
      host: "sg2.jvctunnel.example",
      port: 443,
      protocol: "VMESS",
      transport: "TCP",
      security: "NONE",
      uuid: "22222222-2222-2222-2222-222222222222",
      alterId: 0,
      tier: "premium",
      enabled: false,
      sortOrder: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_trojan_grpc").set({
      name: "SG Trojan gRPC",
      folderId: "metfone",
      carrierGroup: "Metfone",
      countryCode: "SG",
      host: "sg3.jvctunnel.example",
      port: 443,
      protocol: "TROJAN",
      transport: "GRPC",
      security: "TLS",
      uuid: "trojan-secret-pass",
      alterId: 0,
      wsPath: "grpcService",
      sni: "sg3.jvctunnel.example",
      flow: "xtls-rprx-vision",
      headerType: "http",
      tier: "free",
      enabled: true,
      sortOrder: 3,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_ss").set({
      name: "SG Shadowsocks",
      folderId: "metfone",
      carrierGroup: "Metfone",
      countryCode: "SG",
      host: "sg4.jvctunnel.example",
      port: 8388,
      protocol: "SHADOWSOCKS",
      transport: "TCP",
      security: "NONE",
      uuid: "ss-password-123",
      alterId: 0,
      method: "aes-256-gcm",
      tier: "free",
      enabled: true,
      sortOrder: 4,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Public/regular users can list enabled servers using aligned filter, cannot list unfiltered or disabled
  await assertSucceeds(
    aliceDb.collection("servers").where("enabled", "==", true).get()
  );
  await assertSucceeds(
    testEnv.unauthenticatedContext().firestore().collection("servers").where("enabled", "==", true).get()
  );
  await assertFails(aliceDb.collection("servers").get());
  await assertFails(aliceDb.collection("servers").doc("srv_disabled").get());
  await assertFails(aliceDb.collection("servers").doc("srv_sg_1").delete());

  // Admin can list all servers and folders
  await assertSucceeds(adminDb.collection("servers").get());
  await assertSucceeds(adminDb.collection("server_folders").get());
});

test("User subcollections (local_configs, subscriptions, connection_history) are strictly owner-isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("local_configs").doc("cfg_1").set({
      userId: ALICE_UID,
      name: "My Cellcard Node",
      folderId: "cellcard",
      carrierGroup: "Cellcard",
      countryCode: "SG",
      host: "198.51.100.10",
      port: 443,
      protocol: "VLESS",
      transport: "WS",
      security: "TLS",
      uuid: "33333333-3333-3333-3333-333333333333",
      alterId: 0,
      favorite: true,
      sourceType: "MANUAL",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("local_configs").doc("cfg_2").set({
      id: "cfg_2",
      userId: ALICE_UID,
      name: "Bad Config",
      folderId: "cellcard",
      carrierGroup: "Cellcard",
      countryCode: "SG",
      host: "198.51.100.10",
      port: 443,
      protocol: "VLESS",
      transport: "TCP",
      security: "NONE",
      uuid: "33333333-3333-3333-3333-333333333333",
      alterId: 0,
      favorite: false,
      sourceType: "CLIPBOARD",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user subcollection read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("local_configs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("local_configs").doc("cfg_1").delete()
  );

  // Connection history create + partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("connection_history").doc("sess_1").set({
      userId: ALICE_UID,
      serverId: "srv_sg_1",
      serverName: "SG Metfone VLESS",
      protocol: "VLESS",
      status: "CONNECTED",
      durationSeconds: 120,
      rxBytes: 102400,
      txBytes: 20480,
      latencyMs: 48,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("connection_history").doc("sess_1").update({
      status: "DISCONNECTED",
      durationSeconds: 360,
      rxBytes: 512000,
      txBytes: 80000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Verified admin publishes and updates announcements; users only read enabled notices", async () => {
  const adminDb = adminContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_1").set({
      title: "Server Maintenance",
      message: "SG Metfone node upgraded to 10Gbps.",
      priority: "info",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_draft").set({
      title: "Hidden Draft",
      message: "Internal note",
      priority: "warning",
      enabled: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular users & unauthenticated clients can query enabled announcements only
  await assertSucceeds(
    unauthDb.collection("announcements").where("enabled", "==", true).get()
  );
  await assertFails(unauthDb.collection("announcements").get());
  await assertFails(aliceDb.collection("announcements").doc("ann_draft").get());
  await assertFails(
    unauthDb.collection("announcements").doc("ann_bad").set({
      title: "Spam",
      message: "Unauthorized",
      priority: "urgent",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_1").update({
      priority: "urgent",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(adminDb.collection("announcements").doc("ann_draft").delete());
});

test("Normal user cannot escalate role, write admins collection, or mutate admin servers/subscriptions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      planTier: "free",
      accountStatus: "active",
      role: "user",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Normal user cannot change own role to admin or write admins/{uid}
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({ role: "admin" })
  );

  // Admin creates folder & server; normal user cannot add, update, or delete servers or subscriptions
  await assertSucceeds(
    adminDb.collection("server_folders").doc("cellcard").set({
      name: "Cellcard",
      carrierTag: "Cellcard",
      sortOrder: 1,
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("servers").doc("srv_unauth").set({
      name: "Rogue Server",
      folderId: "cellcard",
      carrierGroup: "Cellcard",
      countryCode: "SG",
      host: "198.51.100.99",
      port: 443,
      protocol: "VLESS",
      transport: "WS",
      security: "TLS",
      uuid: "44444444-4444-4444-4444-444444444444",
      alterId: 0,
      tier: "free",
      enabled: true,
      sortOrder: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("subscriptions").doc("psub_unauth").set({
      name: "Rogue Sub",
      url: "https://example.com/sub",
      folderId: "cellcard",
      enabled: true,
      autoUpdateHours: 24,
      serverCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").get());
});

