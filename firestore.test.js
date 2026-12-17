const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-fstm-ffac38d5-f3c5-4576-b68e-116244bafdf1";
const ALICE = "alice_uid_101";
const BOB = "bob_uid_202";
const MALLORY = "mallory_uid_999";
const COUPLE_ID = "couple_room_abc123";
const INVITE_CODE = "FST8K3M9";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function dbFor(uid) {
  const ctx = uid ? testEnv.authenticatedContext(uid) : testEnv.unauthenticatedContext();
  return ctx.firestore();
}

function memberPayload(uid, name, avatar, ts) {
  return {
    userId: uid,
    displayName: name,
    avatarChoice: avatar,
    moodKey: "asik",
    moodIntensity: 4,
    moodNote: "",
    sharingLocation: false,
    latitude: 0.0,
    longitude: 0.0,
    accuracyMeters: 0.0,
    online: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedPairedRoom() {
  const ts = pastDate(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "Deniz",
      avatarChoice: "partner_a",
      coupleId: COUPLE_ID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB).set({
      userId: BOB,
      displayName: "Zeynep",
      avatarChoice: "partner_b",
      coupleId: COUPLE_ID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("couples").doc(COUPLE_ID).set({
      creatorId: ALICE,
      roomName: "Fıstığım",
      inviteCode: INVITE_CODE,
      memberUids: [ALICE, BOB],
      memberCount: 2,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("invites").doc(INVITE_CODE).set({
      coupleId: COUPLE_ID,
      creatorId: ALICE,
      creatorName: "Deniz",
      status: "claimed",
      claimedBy: BOB,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).set(memberPayload(ALICE, "Deniz", "partner_a", ts));
    await db.collection("couples").doc(COUPLE_ID).collection("members").doc(BOB).set(memberPayload(BOB, "Zeynep", "partner_b", ts));
    await db.collection("couples").doc(COUPLE_ID).collection("state").doc("watch").set({
      docType: "watch",
      videoUrl: "",
      videoTitle: "",
      platform: "youtube",
      playing: false,
      positionMs: 0,
      updatedBy: ALICE,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("couples").doc(COUPLE_ID).collection("state").doc("call").set({
      docType: "call",
      callSessionId: "",
      callerId: "",
      status: "idle",
      offerSdp: "",
      answerSdp: "",
      updatedBy: ALICE,
      createdAt: ts,
      updatedAt: ts,
    });
  });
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
  await seedPairedRoom();
  const unauth = dbFor(null);
  await assertFails(unauth.collection("users").doc(ALICE).get());
  await assertFails(unauth.collection("invites").doc(INVITE_CODE).get());
  await assertFails(unauth.collection("couples").doc(COUPLE_ID).get());
  await assertFails(unauth.collection("couples").get());
  await assertFails(unauth.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).get());
  await assertFails(unauth.collection("couples").doc(COUPLE_ID).collection("messages").get());
});

test("User profile enforces owner-only isolation, immutability, and no ghost fields", async () => {
  const alice = dbFor(ALICE);
  const mallory = dbFor(MALLORY);
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "Deniz",
      avatarChoice: "partner_a",
      coupleId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(mallory.collection("users").doc(ALICE).get());
  await assertFails(alice.collection("users").get());
  await assertFails(
    alice.collection("users").doc(ALICE).update({
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE).set({
      id: ALICE,
      userId: ALICE,
      displayName: "Bad",
      avatarChoice: "partner_a",
      coupleId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE).update({
      displayName: "Deniz",
      updatedAt: futureDate(),
    })
  );
});

test("Atomic couple creation and invite claim batch succeeds and blocks 3rd user", async () => {
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const mallory = dbFor(MALLORY);
  const ts = pastDate(10000);

  // Alice creates room + invite + member + state + profile in one batch (mirrors FistigimRepository.createCoupleRoom)
  const createBatch = alice.batch();
  const coupleRef = alice.collection("couples").doc(COUPLE_ID);
  createBatch.set(coupleRef, {
    creatorId: ALICE,
    roomName: "Fıstığım",
    inviteCode: INVITE_CODE,
    memberUids: [ALICE],
    memberCount: 1,
    createdAt: ts,
    updatedAt: ts,
  });
  createBatch.set(alice.collection("invites").doc(INVITE_CODE), {
    coupleId: COUPLE_ID,
    creatorId: ALICE,
    creatorName: "Deniz",
    status: "open",
    createdAt: ts,
    updatedAt: ts,
  });
  createBatch.set(coupleRef.collection("members").doc(ALICE), memberPayload(ALICE, "Deniz", "partner_a", ts));
  createBatch.set(coupleRef.collection("state").doc("watch"), {
    docType: "watch",
    videoUrl: "",
    videoTitle: "",
    platform: "youtube",
    playing: false,
    positionMs: 0,
    updatedBy: ALICE,
    createdAt: ts,
    updatedAt: ts,
  });
  createBatch.set(coupleRef.collection("state").doc("call"), {
    docType: "call",
    callSessionId: "",
    callerId: "",
    status: "idle",
    offerSdp: "",
    answerSdp: "",
    updatedBy: ALICE,
    createdAt: ts,
    updatedAt: ts,
  });
  createBatch.set(alice.collection("users").doc(ALICE), {
    userId: ALICE,
    displayName: "Deniz",
    avatarChoice: "partner_a",
    coupleId: COUPLE_ID,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(createBatch.commit());

  // Invites cannot be listed; non-member cannot directly read waiting couple room
  await assertFails(bob.collection("invites").get());
  await assertFails(bob.collection("couples").doc(COUPLE_ID).get());

  // Bob can probe unknown code cleanly & look up the open invite by exact 8-char code
  await assertSucceeds(bob.collection("invites").doc("ZZZZ9999").get());
  await assertSucceeds(bob.collection("invites").doc(INVITE_CODE).get());

  // Bob joins atomically (mirrors FistigimRepository.joinCoupleByCode)
  const joinTs = pastDate(5000);
  const joinBatch = bob.batch();
  joinBatch.update(bob.collection("invites").doc(INVITE_CODE), {
    status: "claimed",
    claimedBy: BOB,
    updatedAt: joinTs,
  });
  joinBatch.update(bob.collection("couples").doc(COUPLE_ID), {
    memberUids: [ALICE, BOB],
    memberCount: 2,
    updatedAt: joinTs,
  });
  joinBatch.set(
    bob.collection("couples").doc(COUPLE_ID).collection("members").doc(BOB),
    memberPayload(BOB, "Zeynep", "partner_b", joinTs)
  );
  joinBatch.set(bob.collection("users").doc(BOB), {
    userId: BOB,
    displayName: "Zeynep",
    avatarChoice: "partner_b",
    coupleId: COUPLE_ID,
    createdAt: joinTs,
    updatedAt: joinTs,
  });
  await assertSucceeds(joinBatch.commit());

  // Mallory cannot read claimed invite, room, watch, members, or force a 3rd slot
  await assertFails(mallory.collection("invites").doc(INVITE_CODE).get());
  await assertFails(mallory.collection("couples").doc(COUPLE_ID).get());
  await assertFails(mallory.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).get());
  await assertFails(mallory.collection("couples").doc(COUPLE_ID).collection("state").doc("watch").get());
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).update({
      memberUids: [ALICE, BOB, MALLORY],
      memberCount: 3,
      updatedAt: pastDate(1000),
    })
  );
});

test("Watch state enforces HTTPS URLs and blocks javascript/http/non-members", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const mallory = dbFor(MALLORY);
  const watchRef = alice.collection("couples").doc(COUPLE_ID).collection("state").doc("watch");

  await assertSucceeds(
    watchRef.update({
      videoUrl: "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
      videoTitle: "Big Buck Bunny",
      platform: "youtube",
      playing: true,
      positionMs: 12000,
      updatedBy: ALICE,
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    watchRef.update({
      videoUrl: "javascript:alert(1)",
      updatedBy: ALICE,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    watchRef.update({
      videoUrl: "http://example.com/movie.mp4",
      updatedBy: ALICE,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).collection("state").doc("watch").update({
      playing: false,
      updatedBy: MALLORY,
      updatedAt: pastDate(1000),
    })
  );
});

test("Member mood and opt-in location can only be edited by owner and read by paired partner", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const aliceMemberRef = alice.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE);

  await assertSucceeds(
    aliceMemberRef.update({
      moodKey: "ozledim",
      moodIntensity: 5,
      moodNote: "Seni çok özledim",
      moodUpdatedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceMemberRef.update({
      sharingLocation: true,
      latitude: 41.0082,
      longitude: 28.9784,
      accuracyMeters: 12.5,
      locationUpdatedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Bob can read Alice's state but cannot mutate it
  await assertSucceeds(bob.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).get());
  await assertFails(
    bob.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).update({
      sharingLocation: false,
      updatedAt: pastDate(1000),
    })
  );

  // Invalid mood / out-of-range latitude rejected
  await assertFails(
    aliceMemberRef.update({
      moodKey: "invalid_mood",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceMemberRef.update({
      sharingLocation: true,
      latitude: 123.0,
      longitude: 28.0,
      accuracyMeters: 10,
      updatedAt: pastDate(1000),
    })
  );

  // Members cannot be listed directly
  await assertFails(alice.collection("couples").doc(COUPLE_ID).collection("members").get());
});

test("Messages, reactions, mood_history, and ice_candidates enforce memberUids filtering", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const mallory = dbFor(MALLORY);
  const ts = pastDate(2000);

  const msgCol = alice.collection("couples").doc(COUPLE_ID).collection("messages");
  await assertSucceeds(
    msgCol.doc("msg_1").set({
      memberUids: [ALICE, BOB],
      senderId: ALICE,
      text: "Selam fıstığım!",
      kind: "text",
      moodKey: "",
      depthSeed: 0.25,
      createdAt: ts,
    })
  );

  // Spoofed senderId or stranger injected into memberUids rejected
  await assertFails(
    msgCol.doc("msg_2").set({
      memberUids: [ALICE, BOB],
      senderId: BOB,
      text: "Spoof",
      kind: "text",
      moodKey: "",
      depthSeed: 0,
      createdAt: ts,
    })
  );
  await assertFails(
    msgCol.doc("msg_3").set({
      memberUids: [ALICE, MALLORY],
      senderId: ALICE,
      text: "Leak",
      kind: "text",
      moodKey: "",
      depthSeed: 0,
      createdAt: ts,
    })
  );

  // Filtered array-contains queries succeed; unfiltered queries fail
  await assertSucceeds(
    bob.collection("couples").doc(COUPLE_ID).collection("messages")
      .where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(bob.collection("couples").doc(COUPLE_ID).collection("messages").get());
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1").get()
  );

  // Reaction & ICE candidate
  await assertSucceeds(
    alice.collection("couples").doc(COUPLE_ID).collection("reactions").doc("r_1").set({
      memberUids: [ALICE, BOB],
      senderId: ALICE,
      reactionKey: "hug",
      createdAt: ts,
    })
  );
  await assertFails(
    alice.collection("couples").doc(COUPLE_ID).collection("reactions").doc("r_bad").set({
      memberUids: [ALICE, BOB],
      senderId: ALICE,
      reactionKey: "spam",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("couples").doc(COUPLE_ID).collection("ice_candidates").doc("ice_1").set({
      memberUids: [ALICE, BOB],
      senderId: ALICE,
      callSessionId: "sess123",
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.0.2.1 54400 typ host",
      createdAt: ts,
    })
  );
});

test("Partner can leave 2-person room and reopen invite; last member can delete room", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const ts = pastDate(1000);

  // Bob leaves
  const leaveBatch = bob.batch();
  leaveBatch.delete(bob.collection("couples").doc(COUPLE_ID).collection("members").doc(BOB));
  leaveBatch.update(bob.collection("couples").doc(COUPLE_ID), {
    memberUids: [ALICE],
    memberCount: 1,
    updatedAt: ts,
  });
  leaveBatch.update(bob.collection("invites").doc(INVITE_CODE), {
    status: "open",
    claimedBy: null,
    updatedAt: ts,
  });
  leaveBatch.update(bob.collection("users").doc(BOB), {
    coupleId: "",
    updatedAt: ts,
  });
  await assertSucceeds(leaveBatch.commit());

  // Alice deletes remaining 1-person room
  const deleteBatch = alice.batch();
  deleteBatch.delete(alice.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE));
  deleteBatch.delete(alice.collection("invites").doc(INVITE_CODE));
  deleteBatch.delete(alice.collection("couples").doc(COUPLE_ID));
  deleteBatch.update(alice.collection("users").doc(ALICE), {
    coupleId: "",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(deleteBatch.commit());
});

test("Mood history, message memberUids backfill, and voice call signaling enforce member rules", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const mallory = dbFor(MALLORY);
  const ts = pastDate(3000);

  // Mood history entry
  const moodCol = alice.collection("couples").doc(COUPLE_ID).collection("mood_history");
  await assertSucceeds(
    moodCol.doc("m_1").set({
      memberUids: [ALICE],
      senderId: ALICE,
      moodKey: "mutlu",
      intensity: 5,
      note: "Harika bir akşam",
      createdAt: ts,
    })
  );
  // Alice can backfill Bob into memberUids once Bob is in the couple room
  await assertSucceeds(moodCol.doc("m_1").update({ memberUids: [ALICE, BOB] }));
  // Bob can now list mood_history via array-contains, while Mallory is denied
  await assertSucceeds(
    bob.collection("couples").doc(COUPLE_ID).collection("mood_history")
      .where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).collection("mood_history").doc("m_1").get()
  );
  // Cannot tamper with note or inject Mallory during backfill
  await assertFails(moodCol.doc("m_1").update({ memberUids: [ALICE, BOB], note: "Edited" }));
  await assertFails(moodCol.doc("m_1").update({ memberUids: [ALICE, MALLORY] }));

  // Message memberUids backfill
  const msgRef = alice.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_solo");
  await assertSucceeds(
    msgRef.set({
      memberUids: [ALICE],
      senderId: ALICE,
      text: "Seni bekliyorum",
      kind: "text",
      moodKey: "",
      depthSeed: -0.1,
      createdAt: ts,
    })
  );
  await assertSucceeds(msgRef.update({ memberUids: [ALICE, BOB] }));
  await assertFails(msgRef.update({ text: "Changed" }));
  await assertFails(
    bob.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_solo")
      .update({ memberUids: [BOB] })
  );

  // Voice call signaling transitions
  const callRef = alice.collection("couples").doc(COUPLE_ID).collection("state").doc("call");
  await assertSucceeds(
    callRef.update({
      callSessionId: "call_001",
      callerId: ALICE,
      status: "ringing",
      offerSdp: "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\n",
      answerSdp: "",
      updatedBy: ALICE,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bob.collection("couples").doc(COUPLE_ID).collection("state").doc("call").update({
      status: "connected",
      answerSdp: "v=0\r\no=- 3 4 IN IP4 127.0.0.1\r\n",
      updatedBy: BOB,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).collection("state").doc("call").get()
  );
  await assertFails(
    callRef.update({
      status: "bogus",
      updatedBy: ALICE,
      updatedAt: pastDate(200),
    })
  );
});

test("Member live typing status is owner-only and cleared cleanly on offline presence", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const mallory = dbFor(MALLORY);
  const aliceMemberRef = alice.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE);

  await assertSucceeds(
    aliceMemberRef.update({
      typing: true,
      typingUpdatedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Presence going offline with typing cleared succeeds
  await assertSucceeds(
    aliceMemberRef.update({
      online: false,
      typing: false,
      updatedAt: pastDate(500),
    })
  );

  // Partner and stranger cannot spoof typing status
  await assertFails(
    bob.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).update({
      typing: true,
      typingUpdatedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    mallory.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE).update({
      typing: true,
      typingUpdatedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Cannot mix typing with unauthorized fields like displayName
  await assertFails(
    aliceMemberRef.update({
      typing: true,
      displayName: "Sneaky",
      typingUpdatedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Watch state validates expanded sync fields, twitch/direct platforms, and hostOnlyControl lock", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const aliceWatchRef = alice.collection("couples").doc(COUPLE_ID).collection("state").doc("watch");
  const bobWatchRef = bob.collection("couples").doc(COUPLE_ID).collection("state").doc("watch");

  // Direct video & expanded sync fields succeed for creator and partner when unlocked
  await assertSucceeds(
    aliceWatchRef.update({
      videoUrl: "https://cdn.example.com/movie.mp4",
      videoTitle: "Örnek Film",
      platform: "direct",
      playing: true,
      buffering: false,
      positionMs: 15000,
      durationMs: 3600000,
      playbackRate: 1.5,
      revision: 1,
      countdownStartedAt: pastDate(1000),
      updatedBy: ALICE,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobWatchRef.update({
      videoUrl: "https://www.twitch.tv/esl_cs",
      videoTitle: "Twitch",
      platform: "twitch",
      playing: true,
      positionMs: 0,
      revision: 2,
      updatedBy: BOB,
      updatedAt: pastDate(900),
    })
  );

  // Out-of-range playbackRate rejected
  await assertFails(
    aliceWatchRef.update({
      playbackRate: 4.0,
      updatedBy: ALICE,
      updatedAt: pastDate(800),
    })
  );

  // Partner cannot enable hostOnlyControl
  await assertFails(
    bobWatchRef.update({
      hostOnlyControl: true,
      updatedBy: BOB,
      updatedAt: pastDate(800),
    })
  );

  // Creator enables hostOnlyControl -> partner playback updates are rejected
  await assertSucceeds(
    aliceWatchRef.update({
      hostOnlyControl: true,
      revision: 3,
      updatedBy: ALICE,
      updatedAt: pastDate(700),
    })
  );
  await assertFails(
    bobWatchRef.update({
      playing: false,
      positionMs: 20000,
      revision: 4,
      updatedBy: BOB,
      updatedAt: pastDate(600),
    })
  );
  await assertFails(
    bobWatchRef.update({
      hostOnlyControl: false,
      updatedBy: BOB,
      updatedAt: pastDate(600),
    })
  );

  // Creator can still control and unlock
  await assertSucceeds(
    aliceWatchRef.update({
      playing: false,
      hostOnlyControl: false,
      revision: 4,
      updatedBy: ALICE,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    bobWatchRef.update({
      playing: true,
      revision: 5,
      updatedBy: BOB,
      updatedAt: pastDate(400),
    })
  );
});

test("Shared watch_queue enforces HTTPS URLs, array-contains listing, backfill, and 2-person access", async () => {
  await seedPairedRoom();
  const alice = dbFor(ALICE);
  const bob = dbFor(BOB);
  const mallory = dbFor(MALLORY);
  const ts = pastDate(2000);
  const queueCol = alice.collection("couples").doc(COUPLE_ID).collection("watch_queue");

  // Solo item created before partner join, then backfilled by owner
  await assertSucceeds(
    queueCol.doc("q_1").set({
      memberUids: [ALICE],
      addedBy: ALICE,
      videoUrl: "https://vimeo.com/1084537",
      videoTitle: "Big Buck Bunny",
      platform: "vimeo",
      createdAt: ts,
    })
  );
  await assertSucceeds(queueCol.doc("q_1").update({ memberUids: [ALICE, BOB] }));
  await assertFails(queueCol.doc("q_1").update({ videoTitle: "Tampered" }));
  await assertFails(queueCol.doc("q_1").update({ memberUids: [ALICE, MALLORY] }));

  // Filtered list succeeds for Bob; unfiltered list and stranger access denied
  await assertSucceeds(
    bob.collection("couples").doc(COUPLE_ID).collection("watch_queue")
      .where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(bob.collection("couples").doc(COUPLE_ID).collection("watch_queue").get());
  await assertFails(mallory.collection("couples").doc(COUPLE_ID).collection("watch_queue").doc("q_1").get());

  // Insecure URLs and spoofed addedBy rejected
  await assertFails(
    queueCol.doc("q_http").set({
      memberUids: [ALICE, BOB],
      addedBy: ALICE,
      videoUrl: "http://example.com/a.mp4",
      videoTitle: "Insecure",
      platform: "direct",
      createdAt: ts,
    })
  );
  await assertFails(
    queueCol.doc("q_js").set({
      memberUids: [ALICE, BOB],
      addedBy: ALICE,
      videoUrl: "javascript:alert(1)",
      videoTitle: "XSS",
      platform: "web",
      createdAt: ts,
    })
  );
  await assertFails(
    bob.collection("couples").doc(COUPLE_ID).collection("watch_queue").doc("q_spoof").set({
      memberUids: [ALICE, BOB],
      addedBy: ALICE,
      videoUrl: "https://youtu.be/aqz-KE-bpKQ",
      videoTitle: "Spoof",
      platform: "youtube",
      createdAt: ts,
    })
  );

  // Stranger cannot delete; Bob (member) can delete after playing
  await assertFails(mallory.collection("couples").doc(COUPLE_ID).collection("watch_queue").doc("q_1").delete());
  await assertSucceeds(bob.collection("couples").doc(COUPLE_ID).collection("watch_queue").doc("q_1").delete());
});


