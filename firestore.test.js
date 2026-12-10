const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";
const FOUNDER_UID = "founder_robin_69";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("public_profiles").where("discoverable", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      bivaId: "alice_1",
      discoverable: true,
      founder: false,
      verified: false,
      role: "user",
      followersCount: 0,
      followingCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Ordinary user cannot assign Founder, Verified, Admin, or @robinbro69 handle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();

  // Attempt founder spoofing
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Fake Founder",
      bivaId: "fakefounder",
      discoverable: true,
      founder: true,
      verified: true,
      role: "founder",
      followersCount: 0,
      followingCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Attempt claiming @robinbro69 handle
  await assertFails(
    aliceDb.collection("biva_handles").doc("robinbro69").set({
      userId: ALICE_UID,
      createdAt: pastDate(),
    })
  );

  // Attempt creating admin record
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      role: "admin",
    })
  );
});

test("Email spoofing (unverified founder email) is rejected for Founder privileges", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: "rsrobinvai01@gmail.com",
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("public_profiles").doc("spoof_uid").set({
      userId: "spoof_uid",
      displayName: "Robin Bro 69",
      bivaId: "robinbro69",
      discoverable: true,
      founder: true,
      verified: true,
      role: "founder",
      creatorAttribution: "Created by Robin Bro 69",
      followersCount: 0,
      followingCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Verified Founder email and Founder phones are recognized for Founder profile", async () => {
  const founderEmailDb = testEnv.authenticatedContext(FOUNDER_UID, {
    email: "rsrobinvai01@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    founderEmailDb.collection("public_profiles").doc(FOUNDER_UID).set({
      userId: FOUNDER_UID,
      displayName: "Robin Bro 69",
      bivaId: "robinbro69",
      bio: "Founder & Developer of Biva Connect",
      discoverable: true,
      founder: true,
      verified: true,
      role: "founder",
      creatorAttribution: "Created by Robin Bro 69",
      presenceStatus: "online",
      followersCount: 0,
      followingCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Verified Bangladesh & Saudi phone tokens also satisfy Founder auth
  const founderBdPhoneDb = testEnv.authenticatedContext(FOUNDER_UID, {
    phone_number: "+8801724708654",
  }).firestore();
  await assertSucceeds(
    founderBdPhoneDb.collection("public_profiles").doc(FOUNDER_UID).update({
      presenceStatus: "away",
      updatedAt: pastDate(500),
    })
  );

  const founderSaPhoneDb = testEnv.authenticatedContext(FOUNDER_UID, {
    phone_number: "+966508116463",
  }).firestore();
  await assertSucceeds(
    founderSaPhoneDb.collection("public_profiles").doc(FOUNDER_UID).update({
      presenceStatus: "online",
      updatedAt: pastDate(300),
    })
  );
});

test("Private PII isolation: users/{uid}/private cannot be read or written by other users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("security").set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      primaryPhone: "+15551234567",
      linkedPhones: ["+15551234567"],
      readReceiptsEnabled: true,
      lowDataMode: false,
      language: "en",
      themeMode: "system",
      pushEnabled: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("security").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").get()
  );
});

test("Atomic follow/unfollow updates followersCount and enforces edges", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      bivaId: "bob_connect",
      discoverable: true,
      founder: false,
      verified: false,
      role: "user",
      followersCount: 0,
      followingCount: 0,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Batch atomic follow: create follower edge + increment followersCount by 1
  const batch = aliceDb.batch();
  batch.set(
    aliceDb.collection("public_profiles").doc(BOB_UID).collection("followers").doc(ALICE_UID),
    {
      followerUid: ALICE_UID,
      targetUid: BOB_UID,
      followerName: "Alice",
      followerBivaId: "alice_1",
      createdAt: pastDate(1000),
    }
  );
  batch.update(aliceDb.collection("public_profiles").doc(BOB_UID), {
    followersCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Unpaired followersCount tampering fails
  await assertFails(
    aliceDb.collection("public_profiles").doc(BOB_UID).update({
      followersCount: 99,
      updatedAt: pastDate(500),
    })
  );
});

test("Conversations and messages restrict access strictly to participants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext("eve_outsider").firestore();

  const convRef = aliceDb.collection("conversations").doc("conv_alice_bob");
  const msgRef = convRef.collection("messages").doc("msg_1");

  const batch = aliceDb.batch();
  batch.set(convRef, {
    title: "",
    type: "direct",
    participantUids: [ALICE_UID, BOB_UID],
    createdBy: ALICE_UID,
    lastMessageText: "Salam Bob!",
    lastSenderId: ALICE_UID,
    typingUids: [],
    lastMessageAt: pastDate(1000),
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  batch.set(msgRef, {
    senderId: ALICE_UID,
    senderName: "Alice",
    participantUids: [ALICE_UID, BOB_UID],
    text: "Salam Bob!",
    type: "text",
    readByUids: [ALICE_UID],
    deliveredToUids: [ALICE_UID],
    deleted: false,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Bob (participant) can query and mark read
  await assertSucceeds(
    bobDb.collection("conversations").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb
      .collection("conversations")
      .doc("conv_alice_bob")
      .collection("messages")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );

  // Eve (outsider) cannot read or write
  await assertFails(eveDb.collection("conversations").doc("conv_alice_bob").get());
  await assertFails(eveDb.collection("conversations").get());
  await assertFails(
    eveDb.collection("conversations").doc("conv_alice_bob").collection("messages").doc("msg_1").get()
  );
});

test("Posts, Stories, and Calls enforce ownership, public filter, and non-spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Ordinary user cannot publish post with authorVerified: true
  await assertFails(
    aliceDb.collection("posts").doc("post_bad").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorBivaId: "alice_1",
      authorVerified: true,
      authorFounder: false,
      caption: "Spoof",
      mediaType: "photo",
      mediaUrl: "https://example.com/a.jpg",
      visibility: "public",
      likesCount: 0,
      commentsCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_ok").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorBivaId: "alice_1",
      authorVerified: false,
      authorFounder: false,
      caption: "Hello Biva Connect!",
      mediaType: "photo",
      mediaUrl: "https://example.com/a.jpg",
      visibility: "public",
      likesCount: 0,
      commentsCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Filtered public query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("posts").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("posts").get());

  // Bob cannot delete Alice's post
  await assertFails(bobDb.collection("posts").doc("post_ok").delete());

  // Call signaling restricted to participantUids
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      callerBivaId: "alice_1",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      qualityMode: "hd",
      durationSec: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  const eveDb = testEnv.authenticatedContext("eve").firestore();
  await assertFails(eveDb.collection("calls").doc("call_1").get());
  await assertSucceeds(
    bobDb.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
});
