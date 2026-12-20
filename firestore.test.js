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

  // Anti-farm earning event: pairIndex 1 & 2 succeed, pairIndex 3 fails, and old 10-thebe amount fails
  await assertSucceeds(
    bobDb.collection("creatorEarningEvents").doc(`2026-12-16_${ALICE_UID}_${BOB_UID}_1`).set({
      creatorId: ALICE_UID,
      likerId: BOB_UID,
      postId: "post_1",
      dateKey: "2026-12-16",
      pairIndex: 1,
      amountThebe: 50,
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("creatorEarningEvents").doc(`2026-12-16_${ALICE_UID}_${BOB_UID}_2`).set({
      creatorId: ALICE_UID,
      likerId: BOB_UID,
      postId: "post_1",
      dateKey: "2026-12-16",
      pairIndex: 2,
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
      amountThebe: 50,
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

test("CEO badge cannot be spoofed and only CEO can list all moderation reports or hide reported posts", async () => {
  const CEO_UID = "ceo_phenyo_001";
  const ceoDb = testEnv
    .authenticatedContext(CEO_UID, {
      email: "phenyoyaonemonakwane@gmail.com",
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Non-CEO cannot spoof ceoBadge on user profile, creator card, or post
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID),
      ceoBadge: true,
    })
  );
  await assertFails(
    aliceDb.collection("creators").doc(ALICE_UID).set({
      ...validCreatorPayload(ALICE_UID, true),
      ceoBadge: true,
    })
  );
  await assertFails(
    aliceDb.collection("posts").doc("spoof_post").set({
      ...validPostPayload(ALICE_UID),
      ceoBadge: true,
    })
  );

  // Valid regular user post
  await assertSucceeds(aliceDb.collection("posts").doc("alice_post").set(validPostPayload(ALICE_UID)));

  // CEO can set ceoBadge: true on own profile, creator card, and post
  await assertSucceeds(
    ceoDb.collection("users").doc(CEO_UID).set({
      ...validUserPayload(CEO_UID),
      ceoBadge: true,
    })
  );
  await assertSucceeds(
    ceoDb.collection("creators").doc(CEO_UID).set({
      ...validCreatorPayload(CEO_UID, true),
      ceoBadge: true,
    })
  );
  await assertSucceeds(
    ceoDb.collection("posts").doc("ceo_post").set({
      ...validPostPayload(CEO_UID),
      ceoBadge: true,
    })
  );

  // Bob submits a moderation report against Alice's post
  await assertSucceeds(
    bobDb.collection("reports").doc("rep_1").set({
      reporterId: BOB_UID,
      targetUserId: ALICE_UID,
      postId: "alice_post",
      category: "Catfish / Screen Spoof",
      details: "Looks like a screen photo.",
      createdAt: pastDate(),
    })
  );

  // Regular user Alice cannot list reports filed by Bob; CEO CAN list all reports and all creators (new-user alerts)
  await assertFails(aliceDb.collection("reports").get());
  await assertSucceeds(ceoDb.collection("reports").get());
  await assertSucceeds(ceoDb.collection("creators").get());

  // Non-CEO Bob cannot hide Alice's post, whereas CEO can moderate and hide it
  await assertFails(
    bobDb.collection("posts").doc("alice_post").update({
      status: "HIDDEN",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    ceoDb.collection("posts").doc("alice_post").update({
      status: "HIDDEN",
      updatedAt: pastDate(500),
    })
  );
});

test("Safety check-ins and missing-person/anti-trafficking alerts enforce privacy and CEO access", async () => {
  const CEO_UID = "ceo_phenyo_001";
  const ceoDb = testEnv
    .authenticatedContext(CEO_UID, {
      email: "phenyoyaonemonakwane@gmail.com",
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Alice logs a foreground safety check-in in Gaborone
  await assertSucceeds(
    aliceDb.collection("safetyCheckIns").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice M",
      city: "Gaborone",
      locality: "Block 8, Gaborone",
      latitude: -24.6282,
      longitude: 25.9231,
      accuracyMeters: 35,
      trackingEnabled: true,
      status: "SAFE_CHECKIN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Bob cannot read Alice's private check-in coordinates; Alice & CEO can
  await assertFails(bobDb.collection("safetyCheckIns").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("safetyCheckIns").get());
  await assertSucceeds(aliceDb.collection("safetyCheckIns").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(ceoDb.collection("safetyCheckIns").get());

  // Alice submits a confidential human trafficking SOS tip AND a community missing person alert
  await assertSucceeds(
    aliceDb.collection("safetyAlerts").doc("tip_trafficking_1").set({
      reporterId: ALICE_UID,
      alertType: "HUMAN_TRAFFICKING",
      subjectName: "White van at border gate",
      city: "Lobatse",
      locality: "Pioneer Border Post, Lobatse",
      latitude: -25.2243,
      longitude: 25.6773,
      details: "Suspicious transport asking youths for IDs.",
      status: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("safetyAlerts").doc("missing_1").set({
      reporterId: ALICE_UID,
      alertType: "MISSING_PERSON",
      subjectName: "Kabo Kgosi (17)",
      city: "Maun",
      locality: "Boseja Ward, Maun",
      latitude: -19.9833,
      longitude: 23.4167,
      details: "Last seen wearing blue school jersey near taxi rank.",
      contactHint: "Botswana Police 999",
      status: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Bob CANNOT read confidential trafficking tips, CAN query active missing person alerts, CANNOT resolve Alice's alert
  await assertFails(bobDb.collection("safetyAlerts").doc("tip_trafficking_1").get());
  await assertFails(bobDb.collection("safetyAlerts").get());
  await assertSucceeds(
    bobDb.collection("safetyAlerts")
      .where("alertType", "==", "MISSING_PERSON")
      .where("status", "==", "ACTIVE")
      .get()
  );
  await assertSucceeds(bobDb.collection("safetyAlerts").where("reporterId", "==", BOB_UID).get());
  await assertFails(
    bobDb.collection("safetyAlerts").doc("missing_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(500),
    })
  );

  // CEO can read all safety alerts and mark them resolved
  await assertSucceeds(ceoDb.collection("safetyAlerts").get());
  await assertSucceeds(
    ceoDb.collection("safetyAlerts").doc("tip_trafficking_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(500),
    })
  );
});

test("Single-account locks block duplicate accounts and creator specialty badges unlock cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const omangLockId = "a".repeat(64);
  const phoneLockId = "26771234567";
  const deviceLockId = "b".repeat(64);

  // Alice claims Omang, phone, and device uniqueness locks
  await assertSucceeds(
    aliceDb.collection("identityLocks").doc(omangLockId).set({
      ownerUid: ALICE_UID,
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("phoneLocks").doc(phoneLockId).set({
      ownerUid: ALICE_UID,
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("deviceLocks").doc(deviceLockId).set({
      ownerUid: ALICE_UID,
      createdAt: pastDate(),
    })
  );

  // Bob cannot list locks or overwrite Alice's Omang, phone, or device lock to create a 2nd account
  await assertFails(bobDb.collection("identityLocks").get());
  await assertFails(
    bobDb.collection("identityLocks").doc(omangLockId).set({
      ownerUid: BOB_UID,
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("phoneLocks").doc(phoneLockId).set({
      ownerUid: BOB_UID,
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("deviceLocks").doc(deviceLockId).set({
      ownerUid: BOB_UID,
      createdAt: pastDate(),
    })
  );

  // Alice updates specialty counts and earns DANCER badge after 5 matching clips
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID),
      omangHash: omangLockId,
      specialtyBadge: "DANCER",
      specialtyCounts: { DANCER: 5 },
    })
  );
  await assertSucceeds(
    aliceDb.collection("creators").doc(ALICE_UID).set({
      ...validCreatorPayload(ALICE_UID, true),
      specialtyBadge: "DANCER",
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("dance_clip_5").set({
      ...validPostPayload(ALICE_UID),
      mediaType: "VIDEO_CLIP",
      clipCategory: "DANCER",
      creatorSpecialtyBadge: "DANCER",
      durationSeconds: 18,
      videoChunkCount: 1,
      clipFramesBase64: ["data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/"],
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("dance_clip_5").collection("videoChunks").doc("0").set({
      creatorId: ALICE_UID,
      postId: "dance_clip_5",
      chunkIndex: 0,
      dataBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc("dance_clip_5").collection("videoChunks").doc("1").set({
      creatorId: BOB_UID,
      postId: "dance_clip_5",
      chunkIndex: 1,
      dataBase64: "AAAAIGZ0eXBpc29t",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("dance_clip_5").collection("videoChunks").get()
  );

  // Atomic batch: post + 6 chunks in one commit succeeds (matching PgpSocialRepository Batch 1)
  const videoBatch = aliceDb.batch();
  videoBatch.set(aliceDb.collection("posts").doc("dance_clip_batch"), {
    ...validPostPayload(ALICE_UID),
    mediaType: "VIDEO_CLIP",
    clipCategory: "DANCER",
    durationSeconds: 32,
    videoChunkCount: 6,
  });
  for (let i = 0; i < 6; i++) {
    videoBatch.set(
      aliceDb.collection("posts").doc("dance_clip_batch").collection("videoChunks").doc(String(i)),
      {
        creatorId: ALICE_UID,
        postId: "dance_clip_batch",
        chunkIndex: i,
        dataBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
        createdAt: pastDate(),
      }
    );
  }
  await assertSucceeds(videoBatch.commit());
});

test("Posts allow Botswana & YouTube Music metadata, CEO moderates & removes reported content, and owners can permanently delete accounts", async () => {
  const CEO_UID = "ceo_phenyo_001";
  const ceoDb = testEnv
    .authenticatedContext(CEO_UID, {
      email: "phenyoyaonemonakwane@gmail.com",
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const omangLockId = "c".repeat(64);
  const phoneLockId = "26771234567";
  const deviceLockId = "d".repeat(64);

  // Alice sets up profile, creator card, safety check-in, and uniqueness locks
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("creators").doc(ALICE_UID).set(validCreatorPayload(ALICE_UID, true)));
  await assertSucceeds(
    aliceDb.collection("safetyCheckIns").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice M",
      city: "Gaborone",
      locality: "Main Mall, Gaborone",
      latitude: -24.6581,
      longitude: 25.9122,
      accuracyMeters: 25,
      trackingEnabled: true,
      status: "SAFE_CHECKIN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(aliceDb.collection("identityLocks").doc(omangLockId).set({ ownerUid: ALICE_UID, createdAt: pastDate() }));
  await assertSucceeds(aliceDb.collection("phoneLocks").doc(phoneLockId).set({ ownerUid: ALICE_UID, createdAt: pastDate() }));
  await assertSucceeds(aliceDb.collection("deviceLocks").doc(deviceLockId).set({ ownerUid: ALICE_UID, createdAt: pastDate() }));

  // Alice publishes a musical photo AND a musical video clip
  await assertSucceeds(
    aliceDb.collection("posts").doc("photo_music_1").set({
      ...validPostPayload(ALICE_UID),
      mediaType: "PHOTO",
      musicTrackId: "bw_gabs_amapiano",
      musicTrackTitle: "Gaborone Amapiano (Log Drum)",
      musicArtist: "PGP Botswana Studio",
      youtubeMusicUrl: "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("video_music_1").set({
      ...validPostPayload(ALICE_UID),
      mediaType: "VIDEO_CLIP",
      clipCategory: "DANCER",
      durationSeconds: 15,
      videoChunkCount: 1,
      musicTrackId: "bw_borankana_folk",
      musicTrackTitle: "Kalahari Borankana Folk",
      musicArtist: "Botswana Heritage Rhythm",
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("video_music_1").collection("videoChunks").doc("0").set({
      creatorId: ALICE_UID,
      postId: "video_music_1",
      chunkIndex: 0,
      dataBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      createdAt: pastDate(),
    })
  );

  // Bob reports video_music_1 with archived violation content snapshot
  await assertSucceeds(
    bobDb.collection("reports").doc("rep_music_1").set({
      reporterId: BOB_UID,
      targetUserId: ALICE_UID,
      postId: "video_music_1",
      category: "Safety Violation",
      details: "Needs CEO review.",
      reportedCreatorName: "Thabo Modise",
      reportedCreatorHandle: "thabo_bw",
      reportedContentType: "POST_VIDEO",
      reportedTextPreview: "Dumela from Main Mall!",
      reportedMediaFrameBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/",
      status: "PENDING",
      createdAt: pastDate(),
    })
  );

  // Bob can query his own submitted reports, cannot update report resolution, and cannot delete Alice's post
  await assertSucceeds(bobDb.collection("reports").where("reporterId", "==", BOB_UID).get());
  await assertFails(
    bobDb.collection("reports").doc("rep_music_1").update({
      status: "CONTENT_REMOVED",
      reviewedByCeo: true,
      reviewedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("posts").doc("video_music_1").delete());

  // CEO previews reported post, deletes chunk + post, and marks report CONTENT_REMOVED
  await assertSucceeds(ceoDb.collection("posts").doc("video_music_1").get());
  await assertSucceeds(ceoDb.collection("posts").doc("video_music_1").collection("videoChunks").doc("0").delete());
  await assertSucceeds(ceoDb.collection("posts").doc("video_music_1").delete());
  await assertSucceeds(
    ceoDb.collection("reports").doc("rep_music_1").update({
      status: "CONTENT_REMOVED",
      adminActionNote: "Removed permanently by CEO moderation.",
      reviewedByCeo: true,
      reviewedAt: pastDate(500),
    })
  );

  // Bob cannot delete Alice's account records or uniqueness locks
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("creators").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("safetyCheckIns").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("identityLocks").doc(omangLockId).delete());

  // Alice CAN permanently delete her own posts, profile, creator card, check-in, and locks
  await assertSucceeds(aliceDb.collection("posts").doc("photo_music_1").delete());
  await assertSucceeds(aliceDb.collection("safetyCheckIns").doc(ALICE_UID).delete());
  await assertSucceeds(aliceDb.collection("creators").doc(ALICE_UID).delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
  await assertSucceeds(aliceDb.collection("identityLocks").doc(omangLockId).delete());
  await assertSucceeds(aliceDb.collection("phoneLocks").doc(phoneLockId).delete());
  await assertSucceeds(aliceDb.collection("deviceLocks").doc(deviceLockId).delete());
});

test("adminAlerts enforces CEO-only reads, valid payout pairing, and CEO resolution", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ceoDb = testEnv
    .authenticatedContext("ceo_uid_1", {
      email: "phenyoyaonemonakwane@gmail.com",
      email_verified: true,
    })
    .firestore();

  const now = pastDate();

  // Unauthenticated and non-CEO cannot read adminAlerts
  await assertFails(unauthDb.collection("adminAlerts").get());
  await assertFails(aliceDb.collection("adminAlerts").get());
  await assertFails(bobDb.collection("adminAlerts").get());

  // Fake PAYOUT_REQUEST alert WITHOUT a matching payoutRequest doc MUST FAIL
  await assertFails(
    aliceDb.collection("adminAlerts").doc("fake_payout_alert").set({
      alertType: "PAYOUT_REQUEST",
      title: "Payment Request: P25.00 (Orange Money)",
      message: "Alice requested P25.00 to +26771234567.",
      actorUserId: ALICE_UID,
      actorName: "Alice BW",
      actorHandle: "alice_bw",
      amountThebe: 2500,
      payoutProvider: "ORANGE_MONEY",
      destinationPhone: "+26771234567",
      referenceId: "missing_req_1",
      status: "OPEN",
      createdAt: now,
    })
  );

  // Real atomic batch creating payoutRequest + PAYOUT_REQUEST adminAlert SUCCEEDS
  const batch = aliceDb.batch();
  batch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("payoutRequests").doc("req_real_1"),
    {
      userId: ALICE_UID,
      provider: "ORANGE_MONEY",
      destinationPhone: "+26771234567",
      amountThebe: 2500,
      guardianApproved: true,
      status: "PENDING_SETTLEMENT",
      createdAt: now,
    }
  );
  batch.set(aliceDb.collection("adminAlerts").doc("real_payout_alert"), {
    alertType: "PAYOUT_REQUEST",
    title: "Payment Request: P25.00 (Orange Money)",
    message: "Alice BW (@alice_bw) requested P25.00 to +26771234567 via Orange Money.",
    actorUserId: ALICE_UID,
    actorName: "Alice BW",
    actorHandle: "alice_bw",
    amountThebe: 2500,
    payoutProvider: "ORANGE_MONEY",
    destinationPhone: "+26771234567",
    referenceId: "req_real_1",
    status: "OPEN",
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // Bob cannot spoof Alice's actorUserId or resolve alerts
  await assertFails(
    bobDb.collection("adminAlerts").doc("spoof_alert").set({
      alertType: "IDENTITY_VERIFIED",
      title: "New Omang Verified Creator",
      message: "Spoofed alert",
      actorUserId: ALICE_UID,
      actorName: "Alice",
      actorHandle: "alice",
      status: "OPEN",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("adminAlerts").doc("real_payout_alert").update({
      status: "RESOLVED",
      adminNote: "Trying to resolve",
      resolvedAt: pastDate(500),
    })
  );

  // CEO CAN list and resolve adminAlerts
  await assertSucceeds(ceoDb.collection("adminAlerts").get());
  await assertSucceeds(
    ceoDb.collection("adminAlerts").doc("real_payout_alert").update({
      status: "RESOLVED",
      adminNote: "Paid via Orange Money",
      resolvedAt: pastDate(500),
    })
  );
});

test("appConfig/latestRelease allows signed-in reads and CEO-only HTTPS publishes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ceoDb = testEnv
    .authenticatedContext("ceo_uid_1", {
      email: "phenyoyaonemonakwane@gmail.com",
      email_verified: true,
    })
    .firestore();
  const now = pastDate();

  // Unauthenticated denied; regular user cannot publish or list
  await assertFails(unauthDb.collection("appConfig").doc("latestRelease").get());
  await assertFails(aliceDb.collection("appConfig").get());
  await assertFails(
    aliceDb.collection("appConfig").doc("latestRelease").set({
      latestVersionCode: 19,
      latestVersionName: "3.7",
      downloadUrl: "https://example.com/pgp-social-v3.7.apk",
      releaseNotes: "Fake update",
      forceUpdate: false,
      publishedBy: ALICE_UID,
      updatedAt: now,
    })
  );

  // CEO cannot publish non-HTTPS link
  await assertFails(
    ceoDb.collection("appConfig").doc("latestRelease").set({
      latestVersionCode: 19,
      latestVersionName: "3.7",
      downloadUrl: "http://insecure.example.com/app.apk",
      releaseNotes: "Insecure link",
      forceUpdate: false,
      publishedBy: "ceo_uid_1",
      updatedAt: now,
    })
  );

  // CEO CAN publish valid HTTPS release; signed-in Alice CAN read it
  await assertSucceeds(
    ceoDb.collection("appConfig").doc("latestRelease").set({
      latestVersionCode: 19,
      latestVersionName: "3.7",
      downloadUrl: "https://drive.google.com/file/d/example/view",
      releaseNotes: "Faster feed and payout alerts.",
      forceUpdate: false,
      publishedBy: "ceo_uid_1",
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("appConfig").doc("latestRelease").get());
});




