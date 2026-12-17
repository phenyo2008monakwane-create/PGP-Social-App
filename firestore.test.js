const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bw_101";
const BOB_UID = "bob_bw_202";
const CHARLIE_UID = "charlie_bw_303";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validUserPayload(uid) {
  const now = pastDate();
  return {
    userId: uid,
    displayName: "Thabo Modise",
    handle: "thabo_bw",
    phoneE164: "+26771234567",
    city: "Gaborone",
    omangLast4: "4821",
    ageBracket: "AGE_18_PLUS",
    guardianConsent: false,
    dataProtectionConsent: true,
    yellowBadge: true,
    faceSignatureSummary: "Oval face, short fade, warm smile",
    createdAt: now,
    updatedAt: now,
  };
}

function validCreatorPayload(uid, yellowBadge = true) {
  const now = pastDate();
  return {
    userId: uid,
    displayName: "Thabo Modise",
    handle: "thabo_bw",
    city: "Gaborone",
    yellowBadge,
    discoverable: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validPostPayload(creatorId) {
  const now = pastDate();
  return {
    creatorId,
    creatorName: "Thabo Modise",
    creatorHandle: "thabo_bw",
    creatorBadge: true,
    city: "Gaborone",
    caption: "Dumela from Main Mall!",
    mediaType: "PHOTO",
    groupVideoRuleEnabled: false,
    faceMatchScore: 95,
    faceMatchNote: "Verified live camera portrait match.",
    moderationPassed: true,
    status: "PUBLISHED",
    mediaFrameBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/",
    viewCount: 0,
    baselineTarget: 100,
    verifiedLikeCount: 0,
    roundRobinSeed: 42,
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

test("Unauthenticated access is denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("creators").where("discoverable", "==", true).get());
  await assertFails(
    unauthDb.collection("posts").where("status", "==", "PUBLISHED").where("moderationPassed", "==", true).get()
  );
  await assertFails(unauthDb.collection("follows").where("followerId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("chats").where("participantUids", "array-contains", ALICE_UID).get());
});

test("Private user profile isolates PII and enforces 16-17 guardian consent", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Bob cannot read or write Alice's private PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ yellowBadge: false }));

  // Minor 16-17 without guardianConsent must be rejected
  const minorNoConsent = {
    ...validUserPayload(BOB_UID),
    ageBracket: "AGE_16_17",
    guardianConsent: false,
  };
  await assertFails(bobDb.collection("users").doc(BOB_UID).set(minorNoConsent));

  // Minor 16-17 with guardianConsent succeeds
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      ...minorNoConsent,
      guardianConsent: true,
      guardianPhone: "+26772334455",
    })
  );
});

test("Posts enforce creator ownership, filtered feed query, and atomic verified likes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await assertSucceeds(aliceDb.collection("creators").doc(ALICE_UID).set(validCreatorPayload(ALICE_UID, true)));
  await assertSucceeds(bobDb.collection("creators").doc(BOB_UID).set(validCreatorPayload(BOB_UID, true)));
  await assertSucceeds(charlieDb.collection("creators").doc(CHARLIE_UID).set(validCreatorPayload(CHARLIE_UID, false)));

  await assertSucceeds(aliceDb.collection("posts").doc("post_1").set(validPostPayload(ALICE_UID)));

  // Filtered feed query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("posts").where("status", "==", "PUBLISHED").where("moderationPassed", "==", true).get()
  );
  await assertFails(bobDb.collection("posts").get());

  // Unverified user Charlie cannot create a verified post like
  await assertFails(
    charlieDb.collection("posts").doc("post_1").collection("likes").doc(CHARLIE_UID).set({
      postId: "post_1",
      likerId: CHARLIE_UID,
      creatorId: ALICE_UID,
      createdAt: pastDate(),
    })
  );

  // Verified user Bob atomically creates like doc + increments verifiedLikeCount
  const batch = bobDb.batch();
  batch.set(bobDb.collection("posts").doc("post_1").collection("likes").doc(BOB_UID), {
    postId: "post_1",
    likerId: BOB_UID,
    creatorId: ALICE_UID,
    createdAt: pastDate(),
  });
  batch.update(bobDb.collection("posts").doc("post_1"), {
    verifiedLikeCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Filtered query matching Kotlin likePostWithAntiFarm check
  await assertSucceeds(
    bobDb.collection("creatorEarningEvents")
      .where("likerId", "==", BOB_UID)
      .where("creatorId", "==", ALICE_UID)
      .where("dateKey", "==", "2026-12-16")
      .get()
  );

  // Anti-farm earning event: pairIndex 1 & 2 succeed, pairIndex 3 fails
  await assertSucceeds(
    bobDb.collection("creatorEarningEvents").doc(`2026-12-16_${ALICE_UID}_${BOB_UID}_1`).set({
      creatorId: ALICE_UID,
      likerId: BOB_UID,
      postId: "post_1",
      dateKey: "2026-12-16",
      pairIndex: 1,
      amountThebe: 10,
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("creatorEarningEvents").doc(`2026-12-16_${ALICE_UID}_${BOB_UID}_3`).set({
      creatorId: ALICE_UID,
      likerId: BOB_UID,
      postId: "post_1",
      dateKey: "2026-12-16",
      pairIndex: 3,
      amountThebe: 10,
      createdAt: pastDate(),
    })
  );
});

test("Permanent follow cannot be deleted, chat blocks stop messages, and payouts enforce P20 min", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const followId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("follows").doc(followId).set({
      followerId: ALICE_UID,
      targetId: BOB_UID,
      targetName: "Bob Kgosi",
      targetHandle: "bob_bw",
      targetBadge: true,
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("follows")
      .where("followerId", "==", ALICE_UID)
      .where("targetId", "==", BOB_UID)
      .get()
  );
  // No unfollow allowed
  await assertFails(aliceDb.collection("follows").doc(followId).delete());

  // Chat + system icebreaker message
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantUids: [ALICE_UID, BOB_UID],
      participantNames: ["Thabo Modise", "Bob Kgosi"],
      lastMessage: "You two are now connected! Say Dumela and introduce yourself.",
      blockedBy: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_ice").set({
      chatId,
      participantUids: [ALICE_UID, BOB_UID],
      senderId: "SYSTEM",
      senderName: "PGP Social",
      text: "You two are now connected! Say Dumela and introduce yourself.",
      systemMessage: true,
      createdAt: pastDate(),
    })
  );

  // Block & Report severs chat and blocks future messages
  await assertSucceeds(
    aliceDb.collection("blocks").where("blockerId", "==", ALICE_UID).where("blockedId", "==", BOB_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("blocks").doc(`${ALICE_UID}_${BOB_UID}`).set({
      blockerId: ALICE_UID,
      blockedId: BOB_UID,
      reason: "Harassment",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).update({
      blockedBy: [ALICE_UID],
      lastMessage: "Conversation severed by safety block.",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_after_block").set({
      chatId,
      participantUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob Kgosi",
      text: "Should be blocked",
      systemMessage: false,
      createdAt: pastDate(),
    })
  );

  // Payout below P20 (2000 thebe) fails; valid P20 payout succeeds
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payoutRequests").doc("req_low").set({
      userId: ALICE_UID,
      provider: "ORANGE_MONEY",
      destinationPhone: "+26771234567",
      amountThebe: 1500,
      guardianApproved: true,
      status: "PENDING_SETTLEMENT",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("payoutRequests").doc("req_ok").set({
      userId: ALICE_UID,
      provider: "ORANGE_MONEY",
      destinationPhone: "+26771234567",
      amountThebe: 2000,
      guardianApproved: true,
      status: "PENDING_SETTLEMENT",
      createdAt: pastDate(),
    })
  );
});
