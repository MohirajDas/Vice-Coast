const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_vice_1";
const BOB_UID = "bob_vice_2";
const CHARLIE_UID = "charlie_vice_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    gamertag: "ViceRunner",
    cash: 5000,
    reputation: 120,
    wantedPeak: 2,
    selectedVehicle: "VICE_GT",
    vehicleColorHex: "#00E5FF",
    graphicsPreset: "BALANCED",
    resolutionScale: 0.85,
    shadowQuality: 1,
    drawDistance: 180.0,
    lastDistrict: "Ocean Drive",
    posX: 12.5,
    posZ: -44.0,
    missionsCompleted: 1,
    distanceDrivenKm: 3.4,
    createdAt: now,
    updatedAt: now,
  };
}

function validSessionPayload(hostId, now = new Date(Date.now() - 2000)) {
  return {
    sessionCode: "VC4821",
    hostId: hostId,
    hostName: "ViceRunner",
    title: "Ocean Drive Sunset Cruise",
    district: "Ocean Drive",
    status: "ACTIVE",
    maxPlayers: 8,
    memberUids: [hostId],
    createdAt: now,
    updatedAt: now,
  };
}

function validPresencePayload(uid, sessionId, memberUids, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    sessionId: sessionId,
    gamertag: "ViceRunner",
    vehicleType: "VICE_GT",
    vehicleColorHex: "#FF2A85",
    posX: 10.0,
    posY: 0.5,
    posZ: -20.0,
    headingRad: 1.57,
    speedMps: 24.5,
    wantedLevel: 1,
    inVehicle: true,
    memberUids: memberUids,
    createdAt: now,
    updatedAt: now,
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("sessions").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("sessions").doc("sess_1").set(validSessionPayload(ALICE_UID)));
});

test("Player profile: owner create, partial update, shadow/immutable guards, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, t0))
  );

  // Partial update of mutable fields succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cash: 8500,
      graphicsPreset: "ECO",
      resolutionScale: 0.7,
      shadowQuality: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId `id` injection on create
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfilePayload(BOB_UID, t0),
      id: BOB_UID,
    })
  );

  // Reject invalid vehicle or future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfilePayload(BOB_UID, t0),
      selectedVehicle: "TANK_999",
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfilePayload(BOB_UID, new Date(Date.now() + 60000)),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      cash: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User missions subcollection: owner CRUD & list succeed, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("ocean_sprint").set({
      userId: ALICE_UID,
      missionCode: "ocean_sprint",
      title: "Ocean Drive Sprint",
      bestTimeMs: 42500,
      rewardCash: 2500,
      completions: 1,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("ocean_sprint").update({
      bestTimeMs: 39100,
      completions: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("missions").get()
  );
});

test("Multiplayer sessions: create, filtered list, join, leave, host close, terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("sessions").doc("sess_alpha").set(validSessionPayload(ALICE_UID, t0))
  );

  // Filtered queries match security rules
  await assertSucceeds(
    bobDb.collection("sessions").where("status", "==", "ACTIVE").get()
  );
  await assertSucceeds(
    aliceDb.collection("sessions").where("memberUids", "array-contains", ALICE_UID).get()
  );
  // Unfiltered list on top-level collection fails
  await assertFails(charlieDb.collection("sessions").get());

  // Bob joins session
  await assertSucceeds(
    bobDb.collection("sessions").doc("sess_alpha").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob cannot close Alice's session
  await assertFails(
    bobDb.collection("sessions").doc("sess_alpha").update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Bob leaves session
  await assertSucceeds(
    bobDb.collection("sessions").doc("sess_alpha").update({
      memberUids: [ALICE_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice closes session
  await assertSucceeds(
    aliceDb.collection("sessions").doc("sess_alpha").update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: Charlie cannot join a CLOSED session
  await assertFails(
    charlieDb.collection("sessions").doc("sess_alpha").update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Session player presence subcollection: member sync, filtered list, cross-player protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("sessions").doc("sess_live").set(validSessionPayload(ALICE_UID, t0))
  );
  await assertSucceeds(
    bobDb.collection("sessions").doc("sess_live").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 5000),
    })
  );

  // Non-member Charlie cannot create presence in sess_live
  await assertFails(
    charlieDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .doc(CHARLIE_UID)
      .set(validPresencePayload(CHARLIE_UID, "sess_live", [ALICE_UID, BOB_UID, CHARLIE_UID], t0))
  );

  // Members Alice and Bob create their own presence docs
  await assertSucceeds(
    aliceDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .doc(ALICE_UID)
      .set(validPresencePayload(ALICE_UID, "sess_live", [ALICE_UID, BOB_UID], t0))
  );
  await assertSucceeds(
    bobDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .doc(BOB_UID)
      .set(validPresencePayload(BOB_UID, "sess_live", [ALICE_UID, BOB_UID], t0))
  );

  // Filtered member list succeeds
  await assertSucceeds(
    aliceDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered list or querying another member's presence fails
  await assertFails(
    charlieDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .get()
  );
  await assertFails(
    charlieDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Bob cannot overwrite Alice's presence
  await assertFails(
    bobDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .doc(ALICE_UID)
      .update({
        speedMps: 99.0,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Alice updates her own telemetry
  await assertSucceeds(
    aliceDb
      .collection("sessions")
      .doc("sess_live")
      .collection("players")
      .doc(ALICE_UID)
      .update({
        posX: 45.2,
        posZ: -88.4,
        speedMps: 41.0,
        headingRad: 2.1,
        updatedAt: new Date(Date.now() - 500),
      })
  );
});
