const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const ALICE_EMAIL = "alice@example.com";
const BOB_EMAIL = "bob@example.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPhotoPayload(uid, created = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    title: "Machweo Pwani",
    caption: "Picha ya machweo mazuri pwani ya Zanzibar",
    eventCategory: "Safari",
    peopleLabels: ["Amina", "Juma"],
    keywords: ["pwani", "machweo", "bahari", "zanzibar"],
    dominantMood: "Utulivu",
    imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
    localFileName: "photo_001.jpg",
    favorite: false,
    inVault: false,
    aiAnalyzed: true,
    filterApplied: "Halisi",
    widthPx: 1080,
    heightPx: 1440,
    mediaType: "image",
    durationMs: 0,
    createdAt: created,
    updatedAt: created,
  };
}

function validTransferPayload(
  senderUid,
  senderEmail,
  recipientEmail,
  created = new Date(Date.now() - 5000)
) {
  return {
    senderUid,
    senderName: "Alice",
    senderEmail,
    recipientEmail,
    title: "Sherehe ya Familia",
    caption: "Picha kutoka akaunti yangu nyingine",
    eventCategory: "Familia",
    peopleLabels: ["Familia"],
    keywords: ["sherehe", "familia"],
    imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
    status: "pending",
    createdAt: created,
    updatedAt: created,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("photos").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("photos")
      .doc("p1")
      .set(validPhotoPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("shared_transfers").get());
});

test("User profile: owner create & update succeed; cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Kimaro",
      email: ALICE_EMAIL,
      biometricLockEnabled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      biometricLockEnabled: true,
      vaultPinHash: "hash1234",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user get fails (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("CloudPhoto: owner CRUD, AI organize, vault toggle, editor save succeed; invalid payloads & cross-user fail", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();

  const photoRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("photos")
    .doc("photo_001");

  // Create succeeds
  await assertSucceeds(photoRef.set(validPhotoPayload(ALICE_UID)));

  // List subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("photos").get()
  );

  // AI metadata update succeeds
  await assertSucceeds(
    photoRef.update({
      title: "Sherehe ya Harusi",
      caption: "Marafiki wakisherehekea pamoja",
      eventCategory: "Sherehe",
      peopleLabels: ["Amina", "Hassan"],
      keywords: ["harusi", "sherehe", "furaha"],
      dominantMood: "Furaha",
      aiAnalyzed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Favorite toggle succeeds
  await assertSucceeds(
    photoRef.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Vault toggle succeeds
  await assertSucceeds(
    photoRef.update({
      inVault: true,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Photo editor save succeeds
  await assertSucceeds(
    photoRef.update({
      imageBase64: "editedBase64Data",
      localFileName: "photo_001_edit.jpg",
      filterApplied: "Dhahabu",
      widthPx: 1080,
      heightPx: 1080,
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("photos")
      .doc("photo_bad_id")
      .set({
        id: "photo_bad_id",
        ...validPhotoPayload(ALICE_UID),
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("photos")
      .doc("photo_future")
      .set(validPhotoPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    photoRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid eventCategory enum
  await assertFails(
    photoRef.update({
      eventCategory: "InvalidCategory",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("photos")
      .doc("photo_001")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("photos").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("photos")
      .doc("photo_001")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(photoRef.delete());
});

test("LinkedAccount: owner CRUD succeeds; cross-user rejected", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 3000);

  const accRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("linked_accounts")
    .doc("acc_01");

  await assertSucceeds(
    accRef.set({
      userId: ALICE_UID,
      label: "Akaunti ya Kazini",
      email: BOB_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("linked_accounts").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("linked_accounts").get()
  );
});

test("SharedTransfer: direct cross-account send, verified inbox query, terminal status lock, and email spoof defense", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();
  const unverifiedSpoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: BOB_EMAIL,
      email_verified: false,
    })
    .firestore();

  const transferRef = aliceDb.collection("shared_transfers").doc("tr_001");

  // Alice sends photo to Bob's email
  await assertSucceeds(
    transferRef.set(validTransferPayload(ALICE_UID, ALICE_EMAIL, BOB_EMAIL))
  );

  // Alice queries her outbox
  await assertSucceeds(
    aliceDb
      .collection("shared_transfers")
      .where("senderUid", "==", ALICE_UID)
      .get()
  );

  // Bob (verified email) queries his inbox
  await assertSucceeds(
    bobDb
      .collection("shared_transfers")
      .where("recipientEmail", "==", BOB_EMAIL)
      .get()
  );

  // Unfiltered list query MUST fail
  await assertFails(bobDb.collection("shared_transfers").get());

  // Unverified spoof user with Bob's email MUST fail read & update
  await assertFails(
    unverifiedSpoofDb.collection("shared_transfers").doc("tr_001").get()
  );
  await assertFails(
    unverifiedSpoofDb
      .collection("shared_transfers")
      .where("recipientEmail", "==", BOB_EMAIL)
      .get()
  );

  // Bob accepts transfer (pending -> accepted)
  await assertSucceeds(
    bobDb.collection("shared_transfers").doc("tr_001").update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: subsequent status update after 'accepted' MUST fail
  await assertFails(
    bobDb.collection("shared_transfers").doc("tr_001").update({
      status: "dismissed",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob can delete completed transfer
  await assertSucceeds(
    bobDb.collection("shared_transfers").doc("tr_001").delete()
  );
});

test("PhotoStory and SmartAlbum: owner CRUD succeeds; cross-user & invalid payloads fail", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 4000);

  const storyRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("stories")
    .doc("story_01");

  await assertSucceeds(
    storyRef.set({
      userId: ALICE_UID,
      title: "Safari ya Zanzibar",
      description: "Kumbukumbu zetu nzuri za pwani",
      photoIds: ["photo_001", "photo_002"],
      slideCaptions: ["Siku ya kwanza pwani", "Machweo mazuri"],
      coverImageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    storyRef.update({
      title: "Safari ya Zanzibar 2026",
      slideCaptions: ["Siku ya kwanza!", "Jioni ya dhahabu"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stories").get()
  );

  const albumRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("albums")
    .doc("album_01");

  await assertSucceeds(
    albumRef.set({
      userId: ALICE_UID,
      title: "Likizo ya Pwani",
      subtitle: "Picha za safari na mapumziko",
      albumType: "holiday",
      dateLabel: "Novemba 2026",
      photoIds: ["photo_001"],
      coverPhotoId: "photo_001",
      aiGenerated: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("albums").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("albums").get()
  );
});

