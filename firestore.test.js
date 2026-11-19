const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_animator_1";
const BOB_UID = "bob_collab_2";
const EVE_UID = "eve_outsider_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function buildProjectPayload(ownerId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    ownerId,
    memberUids: [ownerId],
    title: "Cel Scene 01",
    resolutionPreset: "UHD_4K",
    fps: 24,
    frameCount: 16,
    activeLayerCount: 2,
    lutPreset: "NEUTRAL",
    grading: { exposure: 0.1, contrast: 1.05 },
    fxNames: ["GLOW"],
    layerSummaries: [{ id: "layer_1", name: "Ink Line", type: "VECTOR" }],
    strokeSnapshot: [],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("projects").get());
  await assertFails(
    unauthDb
      .collection("projects")
      .doc("proj_1")
      .set(buildProjectPayload(ALICE_UID))
  );
});

test("Owner can create, query with memberUids, update, and reject ghost/immutable tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("projects")
      .doc("proj_alpha")
      .set(buildProjectPayload(ALICE_UID))
  );

  // Filtered list query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("projects")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered list query must fail
  await assertFails(aliceDb.collection("projects").get());

  // Valid partial update preserving ownerId and createdAt (including HD_720 preset)
  await assertSucceeds(
    aliceDb
      .collection("projects")
      .doc("proj_alpha")
      .update({
        title: "Cel Scene 01 - Revised",
        resolutionPreset: "HD_720",
        fps: 60,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb
      .collection("projects")
      .doc("proj_ghost")
      .set(buildProjectPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject @DocumentId `id` field inside document body
  await assertFails(
    aliceDb
      .collection("projects")
      .doc("proj_id_leak")
      .set(buildProjectPayload(ALICE_UID, { id: "proj_id_leak" }))
  );

  // Reject tampering createdAt on update
  await assertFails(
    aliceDb
      .collection("projects")
      .doc("proj_alpha")
      .update({
        createdAt: new Date(Date.now() - 100),
        updatedAt: new Date(Date.now() - 100),
      })
  );

  // Reject future timestamp (> request.time)
  await assertFails(
    aliceDb
      .collection("projects")
      .doc("proj_future")
      .set(
        buildProjectPayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
        })
      )
  );
});

test("Collaborator isolation: invited member can edit studio state and comment, outsider is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("projects")
      .doc("proj_shared")
      .set(
        buildProjectPayload(ALICE_UID, {
          memberUids: [ALICE_UID, BOB_UID],
        })
      )
  );

  // Bob (invited member) can read and update project scene state
  await assertSucceeds(bobDb.collection("projects").doc("proj_shared").get());
  await assertSucceeds(
    bobDb
      .collection("projects")
      .doc("proj_shared")
      .update({
        lutPreset: "KODAK_2383",
        updatedAt: new Date(Date.now() - 200),
      })
  );

  // Bob cannot mutate memberUids (owner-only)
  await assertFails(
    bobDb
      .collection("projects")
      .doc("proj_shared")
      .update({
        memberUids: [ALICE_UID, BOB_UID, EVE_UID],
        updatedAt: new Date(Date.now() - 200),
      })
  );

  // Bob cannot delete Alice's project
  await assertFails(bobDb.collection("projects").doc("proj_shared").delete());

  // Eve (outsider) cannot read or update
  await assertFails(eveDb.collection("projects").doc("proj_shared").get());
  await assertFails(
    eveDb
      .collection("projects")
      .doc("proj_shared")
      .update({
        title: "Hacked",
        updatedAt: new Date(Date.now() - 200),
      })
  );

  // Collaborator comments workflow
  const commentNow = new Date(Date.now() - 300);
  await assertSucceeds(
    bobDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .doc("cmt_1")
      .set({
        projectId: "proj_shared",
        authorId: BOB_UID,
        authorName: "Bob",
        memberUids: [ALICE_UID, BOB_UID],
        frameNumber: 4,
        body: "Tighten easing on arm swing.",
        createdAt: commentNow,
        updatedAt: commentNow,
      })
  );

  // Filtered comment query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Eve cannot read or write comments (unfiltered, cross-user filter, or direct doc get)
  await assertFails(
    eveDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .get()
  );
  await assertFails(
    eveDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    eveDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .doc("cmt_1")
      .get()
  );
  await assertFails(
    eveDb
      .collection("projects")
      .doc("proj_shared")
      .collection("comments")
      .doc("cmt_eve")
      .set({
        projectId: "proj_shared",
        authorId: EVE_UID,
        authorName: "Eve",
        memberUids: [ALICE_UID, BOB_UID],
        frameNumber: 1,
        body: "Intrusion",
        createdAt: commentNow,
        updatedAt: commentNow,
      })
  );
});
