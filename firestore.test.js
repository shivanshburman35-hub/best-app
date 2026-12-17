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

function validCreatorPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    submittedBy: uid,
    submittedByName: "Alice Creator",
    visibility: "public",
    name: "Indiranagar Laughs",
    handle: "@indiranagarlaughs",
    category: "FUNNY_REELS",
    area: "Indiranagar",
    city: "Bengaluru",
    state: "Karnataka",
    pincode: "560038",
    bio: "Daily street comedy and relatable Bengaluru reels.",
    instagramUrl: "https://instagram.com/indiranagarlaughs",
    youtubeUrl: "https://youtube.com/@indiranagarlaughs",
    searchKeywords: ["indiranagar", "bengaluru", "karnataka", "560038", "laughs"],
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

test("Unauthenticated users cannot read or write creators or bookmarks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("creators").where("visibility", "==", "public").get());
  await assertFails(
    unauthDb.collection("creators").doc("creator_1").set(validCreatorPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_creators").get()
  );
});

test("Authenticated user can create, query, update, and delete own creator profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const payload = validCreatorPayload(ALICE_UID);

  await assertSucceeds(aliceDb.collection("creators").doc("creator_1").set(payload));

  // Public directory query matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("creators").where("visibility", "==", "public").get()
  );

  // My listings query matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("creators").where("submittedBy", "==", ALICE_UID).get()
  );

  // Partial update preserving submittedBy, visibility, and createdAt
  await assertSucceeds(
    aliceDb.collection("creators").doc("creator_1").update({
      name: "Indiranagar Comedy Club",
      category: "COMEDY_SKITS",
      facebookUrl: "https://facebook.com/indiranagarcomedy",
      searchKeywords: ["indiranagar", "bengaluru", "comedy", "club"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("creators").doc("creator_1").delete());
});

test("Unfiltered query on /creators is denied; invalid or spoofed writes are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const payload = validCreatorPayload(ALICE_UID);
  await assertSucceeds(aliceDb.collection("creators").doc("creator_1").set(payload));

  // Unfiltered list query must be rejected
  await assertFails(aliceDb.collection("creators").get());

  // Spoofed submittedBy
  await assertFails(
    aliceDb.collection("creators").doc("creator_spoof").set(validCreatorPayload(BOB_UID))
  );

  // Extra @DocumentId `id` field must be rejected
  await assertFails(
    aliceDb.collection("creators").doc("creator_with_id").set({
      ...payload,
      id: "creator_with_id",
    })
  );

  // Ghost field shadow write must be rejected
  await assertFails(
    aliceDb.collection("creators").doc("creator_ghost").set({
      ...payload,
      isVerified: true,
    })
  );

  // Missing social links must be rejected
  const noLinks = { ...payload };
  delete noLinks.instagramUrl;
  delete noLinks.youtubeUrl;
  await assertFails(aliceDb.collection("creators").doc("creator_nolinks").set(noLinks));

  // Non-HTTPS link must be rejected
  await assertFails(
    aliceDb.collection("creators").doc("creator_http").set({
      ...payload,
      youtubeUrl: "http://youtube.com/@bad",
    })
  );

  // Future timestamp must be rejected
  await assertFails(
    aliceDb.collection("creators").doc("creator_future").set(
      validCreatorPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );
});

test("Other user can read public creator, cannot update or delete it", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("creators").doc("creator_1").set(validCreatorPayload(ALICE_UID))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("creators").doc("creator_1").get());
  await assertSucceeds(
    bobDb.collection("creators").where("visibility", "==", "public").get()
  );

  await assertFails(
    bobDb.collection("creators").doc("creator_1").update({
      name: "Hijacked Creator",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("creators").doc("creator_1").delete());
});

test("Private saved_creators bookmarks enforce user isolation and existing creator check", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("creators").doc("creator_1").set(validCreatorPayload(ALICE_UID))
  );

  // Bob cannot bookmark a non-existent creator
  await assertFails(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("saved_creators")
      .doc("nonexistent_99")
      .set({
        creatorId: "nonexistent_99",
        creatorName: "Ghost",
        area: "Bandra",
        city: "Mumbai",
        category: "VLOGGER",
        savedAt: new Date(Date.now() - 1000),
      })
  );

  // Bob can bookmark existing creator_1
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("saved_creators")
      .doc("creator_1")
      .set({
        creatorId: "creator_1",
        creatorName: "Indiranagar Laughs",
        area: "Indiranagar",
        city: "Bengaluru",
        category: "FUNNY_REELS",
        savedAt: new Date(Date.now() - 1000),
      })
  );

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("saved_creators").get()
  );

  // Alice cannot read or delete Bob's bookmarks
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("saved_creators").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("saved_creators")
      .doc("creator_1")
      .delete()
  );

  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("saved_creators")
      .doc("creator_1")
      .delete()
  );
});
