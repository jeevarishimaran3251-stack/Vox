const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

function validPresetPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "Velvet Soprano",
    pitchSemitones: 6.5,
    formantRatio: 1.2,
    breathiness: 0.25,
    brightness: 0.3,
    chestCutHz: 140.0,
    warmth: 0.28,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validClipPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    localClipId: "abc123def456",
    title: "Voice Take 1",
    presetName: "Natural Woman",
    pitchSemitones: 6.0,
    formantRatio: 1.18,
    breathiness: 0.22,
    brightness: 0.25,
    chestCutHz: 135.0,
    warmth: 0.28,
    durationMs: 4200,
    fileSizeBytes: 370440,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users are denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("custom_presets").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("clips").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("custom_presets").doc("p1").set(validPresetPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("clips").doc("c1").set(validClipPayload(ALICE_UID))
  );
});

test("Owner can create, list, update, and delete custom voice presets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("custom_presets").doc("preset_1");

  await assertSucceeds(ref.set(validPresetPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("custom_presets").get());
  await assertSucceeds(
    ref.update({
      name: "Soft Velvet",
      pitchSemitones: 7.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(ref.delete());
});

test("Reject invalid preset bounds, ghost fields, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("custom_presets");

  // Extra @DocumentId or ghost field
  await assertFails(col.doc("p_ghost").set(validPresetPayload(ALICE_UID, { id: "p_ghost" })));
  await assertFails(col.doc("p_admin").set(validPresetPayload(ALICE_UID, { isVerified: true })));
  // Out-of-range pitch
  await assertFails(col.doc("p_bad_pitch").set(validPresetPayload(ALICE_UID, { pitchSemitones: 30.0 })));
  // Future timestamp
  await assertFails(col.doc("p_future").set(validPresetPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })));

  // Immutable createdAt mutation on update
  await assertSucceeds(col.doc("p_ok").set(validPresetPayload(ALICE_UID)));
  await assertFails(
    col.doc("p_ok").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Cross-user reads, updates, and deletes are strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("custom_presets").doc("b1").set(validPresetPayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("clips").doc("bc1").set(validClipPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("custom_presets").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("custom_presets").doc("b1").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("custom_presets").doc("b1").update({ name: "Hijacked" })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("clips").doc("bc1").delete());
});

test("Owner can create, update title, and delete clip metadata with optional pitch Hz", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("clips").doc("clip_1");

  await assertSucceeds(
    ref.set(validClipPayload(ALICE_UID, { originalPitchHz: 122.5, shiftedPitchHz: 173.2 }))
  );
  await assertSucceeds(
    ref.update({
      title: "Morning Greeting",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    ref.update({
      localClipId: "tampered_id",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(ref.delete());
});
