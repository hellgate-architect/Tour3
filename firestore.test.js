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

function buildValidTour(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "گالری معماری معاصر",
    description: "تور مجازی کامل با بهینه‌سازی خودکار دوربین",
    category: "ARCHITECTURE",
    coverLocalPath: "/data/user/0/app/files/tours/t1/cover.jpg",
    sceneCount: 0,
    hotspotCount: 0,
    arPinCount: 0,
    cameraPreset: "INTERIOR_HDR",
    createdAt: now,
    updatedAt: now,
  };
}

function buildValidScene(uid, tourId, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    tourId: tourId,
    title: "سالن اصلی",
    roomTag: "طبقه همکف",
    sourceType: "CAMERA_360",
    localImagePath: `/data/user/0/app/files/tours/${tourId}/scene_1.jpg`,
    initialYawDeg: 15.5,
    initialPitchDeg: 0.0,
    orderIndex: 0,
    captureIso: 200,
    exposureLocked: true,
    whiteBalanceLocked: true,
    stabilizationEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function buildValidHotspot(uid, tourId, sceneId, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    tourId: tourId,
    sceneId: sceneId,
    type: "PORTAL",
    label: "ورود به ایوان",
    detailText: "نقطه انتقال به صحنه بعدی",
    targetSceneId: "scene_2",
    yawDeg: 90.0,
    pitchDeg: -5.0,
    arDistanceMeters: 3.5,
    createdAt: now,
    updatedAt: now,
  };
}

function buildValidArPin(uid, tourId, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    tourId: tourId,
    linkedSceneId: "scene_1",
    title: "دروازه AR ورودی",
    note: "جهت‌یابی فضایی خودکار",
    pinType: "PORTAL",
    azimuthDeg: 120.0,
    elevationDeg: 2.5,
    distanceMeters: 2.2,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tours").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tours").doc("tour_1").set(buildValidTour(ALICE_UID))
  );
});

test("Owner can list empty collection and create/update/delete tours", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const toursCol = aliceDb.collection("users").doc(ALICE_UID).collection("tours");

  // Empty list must succeed
  await assertSucceeds(toursCol.get());

  // Create valid tour
  await assertSucceeds(toursCol.doc("tour_1").set(buildValidTour(ALICE_UID)));

  // Partial update allowed fields
  await assertSucceeds(
    toursCol.doc("tour_1").update({
      title: "عمارت تاریخی ویرایش‌شده",
      sceneCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    toursCol.doc("tour_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field or @DocumentId `id` field on create
  await assertFails(
    toursCol.doc("tour_2").set({
      ...buildValidTour(ALICE_UID),
      id: "tour_2",
    })
  );

  // Reject future timestamp
  await assertFails(
    toursCol.doc("tour_3").set(buildValidTour(ALICE_UID, new Date(Date.now() + 60000)))
  );

  await assertSucceeds(toursCol.doc("tour_1").delete());
});

test("Owner can create and manage scenes, hotspots, and AR pins inside an existing tour", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tourRef = aliceDb.collection("users").doc(ALICE_UID).collection("tours").doc("tour_1");

  // Orphaned scene without parent tour must fail
  await assertFails(
    tourRef.collection("scenes").doc("scene_1").set(buildValidScene(ALICE_UID, "tour_1"))
  );

  // Create parent tour first
  await assertSucceeds(tourRef.set(buildValidTour(ALICE_UID)));

  // Create & update scene
  await assertSucceeds(
    tourRef.collection("scenes").doc("scene_1").set(buildValidScene(ALICE_UID, "tour_1"))
  );
  await assertSucceeds(
    tourRef.collection("scenes").doc("scene_1").update({
      title: "لابی ورودی",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create & update hotspot
  await assertSucceeds(
    tourRef.collection("hotspots").doc("hs_1").set(buildValidHotspot(ALICE_UID, "tour_1", "scene_1"))
  );
  await assertSucceeds(
    tourRef.collection("hotspots").doc("hs_1").update({
      label: "دروازه حیاط",
      yawDeg: 110.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create & update AR pin
  await assertSucceeds(
    tourRef.collection("arPins").doc("pin_1").set(buildValidArPin(ALICE_UID, "tour_1"))
  );
  await assertSucceeds(
    tourRef.collection("arPins").doc("pin_1").update({
      note: "به‌روزرسانی فاصله AR",
      distanceMeters: 4.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List subcollections
  await assertSucceeds(tourRef.collection("scenes").get());
  await assertSucceeds(tourRef.collection("hotspots").get());
  await assertSucceeds(tourRef.collection("arPins").get());
});

test("Cross-user isolation: Alice cannot read or modify Bob's tours or subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bobTour = context.firestore().collection("users").doc(BOB_UID).collection("tours").doc("bob_tour");
    await bobTour.set(buildValidTour(BOB_UID));
    await bobTour.collection("scenes").doc("bob_scene").set(buildValidScene(BOB_UID, "bob_tour"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobTourRef = aliceDb.collection("users").doc(BOB_UID).collection("tours").doc("bob_tour");

  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tours").get());
  await assertFails(bobTourRef.get());
  await assertFails(bobTourRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobTourRef.delete());
  await assertFails(bobTourRef.collection("scenes").get());
  await assertFails(bobTourRef.collection("scenes").doc("bob_scene").get());

  // Identity spoofing inside Alice's own path with Bob's userId must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tours").doc("spoof_1").set(buildValidTour(BOB_UID))
  );
});
