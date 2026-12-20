const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bansam_123";
const BOB_UID = "bob_bansam_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validChildPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId,
    fullName: "Nguyễn Minh Anh",
    dateOfBirth: "2016-05-12",
    gender: "Nữ",
    className: "4A",
    educationLevel: "TIEU_HOC",
    fatherName: "Nguyễn Văn Hùng",
    motherName: "Lò Thị Hoa",
    parentPhone: "0912345678",
    oldVillage: "Thôn Sấm 1",
    currentAddress: "Khu trung tâm Bản Sấm",
    notes: "Học sinh chăm ngoan",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write children", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).collection("children").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("children").doc("child_1").set(validChildPayload(ALICE_UID))
  );
});

test("Owner can list, create, update, and delete valid ChildRecord", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("children");

  // Empty list allowed
  await assertSucceeds(col.get());

  // Create valid record (no @DocumentId `id` field)
  const payload = validChildPayload(ALICE_UID);
  await assertSucceeds(col.doc("child_1").set(payload));

  // Read back
  await assertSucceeds(col.doc("child_1").get());
  await assertSucceeds(col.get());

  // Partial update preserving immutable userId & createdAt
  await assertSucceeds(
    col.doc("child_1").update({
      className: "5A",
      educationLevel: "TIEU_HOC",
      oldVillage: "Thôn Sấm 2",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra @DocumentId `id` field on create
  await assertFails(
    col.doc("child_2").set(validChildPayload(ALICE_UID, { id: "child_2" }))
  );

  // Reject immutable createdAt modification
  await assertFails(
    col.doc("child_1").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    col.doc("child_3").set(validChildPayload(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) }))
  );

  // Reject invalid education level
  await assertFails(
    col.doc("child_4").set(validChildPayload(ALICE_UID, { educationLevel: "DAI_HOC" }))
  );

  // Reject oversized fullName
  await assertFails(
    col.doc("child_5").set(validChildPayload(ALICE_UID, { fullName: "A".repeat(101) }))
  );

  // Delete
  await assertSucceeds(col.doc("child_1").delete());
});

test("Cross-user isolation blocks reading or mutating another user's children", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("children").doc("bob_1").set(validChildPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobCol = aliceDb.collection("users").doc(BOB_UID).collection("children");
  await assertFails(bobCol.get());
  await assertFails(bobCol.doc("bob_1").get());
  await assertFails(bobCol.doc("bob_1").update({ fullName: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobCol.doc("bob_1").delete());
});

test("Ghost fields and userId spoofing are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("children");
  await assertFails(col.doc("spoof_1").set(validChildPayload(BOB_UID)));
  await assertFails(col.doc("ghost_1").set(validChildPayload(ALICE_UID, { isAdmin: true })));
});
