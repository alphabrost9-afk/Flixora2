const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_hbpoint";
const ADMIN_EMAIL = "hbpoint9@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function aliceContext() {
  return testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  });
}

function bobContext() {
  return testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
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

test("Unauthenticated users are denied everywhere", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("content").get());
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("settings").doc("social").get());
});

test("User profile creation enforces non-blocked role=user and owner updates only", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      fullName: "Alice Cinema",
      username: "Alice_01",
      usernameLower: "alice_01",
      profilePic: "",
      bio: "Movie lover",
      instagramLink: "https://instagram.com/alice",
      telegramLink: "https://t.me/alice",
      blocked: false,
      role: "user",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Self role escalation rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      fullName: "Bob",
      username: "bob_hack",
      usernameLower: "bob_hack",
      blocked: false,
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Shadow update adding ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Updated bio",
      isVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner cannot unblock/block self or edit role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Anime & sci-fi fan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user update rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      bio: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Username claims prevent duplicates case-insensitively", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("usernames").doc("ansh_flix").set({
      uid: ALICE_UID,
      usernameLower: "ansh_flix",
      createdAt: now,
    })
  );

  // Bob cannot delete Alice's claim
  await assertFails(bobDb.collection("usernames").doc("ansh_flix").delete());

  // Bob cannot claim an invalid uppercase usernameLower
  await assertFails(
    bobDb.collection("usernames").doc("Ansh_Flix").set({
      uid: BOB_UID,
      usernameLower: "Ansh_Flix",
      createdAt: now,
    })
  );
});

test("Admin can block members; blocked members lose update access", async () => {
  const aliceDb = aliceContext().firestore();
  const adminDb = adminContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      fullName: "Alice",
      username: "alice99",
      usernameLower: "alice99",
      blocked: false,
      role: "user",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofed unverified admin email CANNOT block Alice
  await assertFails(
    spoofDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Real verified Admin CAN block Alice
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Blocked Alice can NO LONGER update profile or watchProgress
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Trying to bypass block",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Only verified Admin can manage content, seasons, episodes, and social links", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 2000);

  const moviePayload = {
    title: "Stellar Echoes",
    type: "movie",
    posterUrl: "https://example.com/poster.jpg",
    description: "Authorized sci-fi feature film.",
    releaseYear: 2025,
    genre: "Sci-Fi, Action",
    duration: "2h 10m",
    category: "Hollywood",
    streamUrl: "https://example.com/stream.m3u8",
    downloadUrl: "https://example.com/download/stellar-echoes.mp4",
    featured: true,
    trending: true,
    popular: true,
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Normal user and spoofed admin rejected
  await assertFails(aliceDb.collection("content").doc("movie_1").set(moviePayload));
  await assertFails(
    spoofDb.collection("content").doc("movie_1").set({ ...moviePayload, createdBy: "spoof_999" })
  );

  // Real verified Admin succeeds (including multi-quality downloadLinks)
  await assertSucceeds(
    adminDb.collection("content").doc("movie_1").set({
      ...moviePayload,
      downloadLinks: {
        "480p": "https://example.com/download/stellar-480p.mp4",
        "720p": "https://example.com/download/stellar-720p.mp4",
        "1080p": "https://example.com/download/stellar-1080p.mp4",
      },
    })
  );

  // Reject unknown quality key in downloadLinks
  await assertFails(
    adminDb.collection("content").doc("movie_bad_q").set({
      ...moviePayload,
      downloadLinks: {
        "8K_invalid": "https://example.com/download/stellar-8k.mp4",
      },
    })
  );

  // Signed-in users can read catalog
  await assertSucceeds(aliceDb.collection("content").get());

  // Admin creates anime, season, and episode with independent links
  await assertSucceeds(
    adminDb.collection("content").doc("anime_1").set({
      ...moviePayload,
      title: "Neo Blade Chronicle",
      type: "anime",
      category: "Anime",
      duration: "Series",
      streamUrl: "",
      downloadUrl: "",
    })
  );

  await assertSucceeds(
    adminDb.collection("seasons").doc("season_1").set({
      contentId: "anime_1",
      seasonNumber: 1,
      seasonTitle: "Season 1",
      createdAt: now,
    })
  );

  const epPayload = {
    contentId: "anime_1",
    seasonId: "season_1",
    seasonNumber: 1,
    episodeNumber: 1,
    episodeTitle: "Pilot Ignition",
    streamUrl: "https://example.com/anime1/ep1.m3u8",
    downloadUrl: "https://example.com/anime1/ep1.mp4",
    downloadLinks: {
      "360p": "https://example.com/anime1/ep1-360p.mp4",
      "720p": "https://example.com/anime1/ep1-720p.mp4",
      "4K": "https://example.com/anime1/ep1-4k.mp4",
    },
    duration: "24m",
    createdAt: now,
    updatedAt: now,
  };

  await assertFails(aliceDb.collection("episodes").doc("ep_1").set(epPayload));
  await assertSucceeds(adminDb.collection("episodes").doc("ep_1").set(epPayload));

  // Reject javascript: XSS scheme URL
  await assertFails(
    adminDb.collection("episodes").doc("ep_bad").set({
      ...epPayload,
      streamUrl: "javascript:alert(1)",
    })
  );
  await assertFails(
    adminDb.collection("episodes").doc("ep_bad_dl").set({
      ...epPayload,
      downloadLinks: {
        "720p": "javascript:alert(1)",
      },
    })
  );

  // Social settings: only Admin writes; users read
  const socialPayload = {
    instagramLink: "https://instagram.com/flixora",
    telegramLink: "https://t.me/flixora",
    updatedAt: now,
  };
  await assertFails(aliceDb.collection("settings").doc("social").set(socialPayload));
  await assertSucceeds(adminDb.collection("settings").doc("social").set(socialPayload));
  await assertSucceeds(aliceDb.collection("settings").doc("social").get());
});

test("Watch progress subcollection is strictly isolated per user", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("movie_1").set({
      userId: ALICE_UID,
      title: "Stellar Echoes",
      posterUrl: "https://example.com/poster.jpg",
      type: "movie",
      positionMs: 120000,
      durationMs: 7800000,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").get()
  );

  // Bob cannot read or write Alice's watchProgress
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchProgress").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("movie_1").set({
      userId: ALICE_UID,
      title: "Hijack",
      posterUrl: "",
      type: "movie",
      positionMs: 0,
      durationMs: 100,
      updatedAt: now,
    })
  );
});

test("Personal member block list is private and blocks 1-to-1 messaging both ways", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789", {
    email: "charlie@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);
  const chatId = `${ALICE_UID}_${BOB_UID}`; // sorted: alice_123 < bob_456

  // Non-existent chat probe allowed for participant, denied for outsider
  await assertSucceeds(aliceDb.collection("directChats").doc(chatId).get());
  await assertFails(charlieDb.collection("directChats").doc(chatId).get());

  // Happy path: Alice creates chat doc & sends message to Bob
  await assertSucceeds(
    aliceDb.collection("directChats").doc(chatId).set({
      participants: [ALICE_UID, BOB_UID],
      lastMessage: "Hey Bob!",
      lastSenderId: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("directChats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      participants: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderAvatar: "",
      receiverId: BOB_UID,
      text: "Hey Bob!",
      createdAt: now,
    })
  );

  // Query parity: participants query works for Alice and Bob, rejected for Charlie
  await assertSucceeds(
    aliceDb.collection("directChats").where("participants", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("directChats").doc(chatId).collection("messages")
      .where("participants", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("directChats").doc(chatId).get()
  );
  await assertFails(
    charlieDb.collection("directChats").doc(chatId).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("directChats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("directChats").doc(chatId).collection("messages")
      .where("participants", "array-contains", ALICE_UID).get()
  );

  // Bob blocks Alice
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("blockedUsers").doc(ALICE_UID).set({
      blockedUid: ALICE_UID,
      blockedName: "Alice",
      blockedUsername: "alice99",
      blockedAvatar: "",
      createdAt: now,
    })
  );

  // Alice can check her own block doc under Bob, but cannot list Bob's block list
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("blockedUsers").doc(ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("blockedUsers").get()
  );
  await assertFails(
    charlieDb.collection("users").doc(BOB_UID).collection("blockedUsers").doc(ALICE_UID).get()
  );

  // Now Alice is DENIED from messaging Bob or updating the chat thread
  await assertFails(
    aliceDb.collection("directChats").doc(chatId).collection("messages").doc("msg_2").set({
      chatId,
      participants: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      text: "Blocked message",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("directChats").doc(chatId).update({
      lastMessage: "Blocked update",
      lastSenderId: ALICE_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob unblocks Alice -> messaging resumes
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("blockedUsers").doc(ALICE_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("directChats").doc(chatId).collection("messages").doc("msg_3").set({
      chatId,
      participants: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      receiverId: BOB_UID,
      text: "Unblocked now!",
      createdAt: new Date(Date.now() - 500),
    })
  );
});

test("Community group allows all members to chat; only verified Leader moderates", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 2000);

  const groupPayload = {
    name: "FLIXORA Official Group",
    description: "Hang out with fellow cinema and anime lovers.",
    announcement: "Welcome to FLIXORA Community!",
    leaderEmail: ADMIN_EMAIL,
    leaderUid: ADMIN_UID,
    updatedAt: now,
  };

  // Normal user and spoofed admin cannot edit group metadata
  await assertFails(aliceDb.collection("communityGroup").doc("main").set(groupPayload));
  await assertFails(spoofDb.collection("communityGroup").doc("main").set(groupPayload));
  await assertSucceeds(adminDb.collection("communityGroup").doc("main").set(groupPayload));
  await assertSucceeds(aliceDb.collection("communityGroup").doc("main").get());

  // Regular member can post with role='user', CANNOT spoof role='admin'
  await assertFails(
    aliceDb.collection("communityGroup").doc("main").collection("messages").doc("gmsg_spoof").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice99",
      senderRole: "admin",
      text: "I am the leader!",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("communityGroup").doc("main").collection("messages").doc("gmsg_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice99",
      senderAvatar: "",
      senderRole: "user",
      text: "Hello FLIXORA family!",
      createdAt: now,
    })
  );

  // Leader can post with role='admin'
  await assertSucceeds(
    adminDb.collection("communityGroup").doc("main").collection("messages").doc("gmsg_leader").set({
      senderId: ADMIN_UID,
      senderName: "Ansh",
      senderUsername: "ansh",
      senderRole: "admin",
      text: "Welcome everyone!",
      createdAt: now,
    })
  );

  // Bob CANNOT delete Alice's message; Leader CAN delete Alice's message
  await assertFails(
    bobDb.collection("communityGroup").doc("main").collection("messages").doc("gmsg_1").delete()
  );
  await assertSucceeds(
    adminDb.collection("communityGroup").doc("main").collection("messages").doc("gmsg_1").delete()
  );
});

test("Only hbpoint9@gmail.com can grant content permissions; delegated editors log immutable audit entries", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates her regular member profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      fullName: "Alice Editor",
      username: "alice_ed",
      usernameLower: "alice_ed",
      blocked: false,
      role: "user",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice CANNOT grant herself content permissions, nor can Bob
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      canUploadContent: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      canEditContent: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner grants Alice upload + edit (NOT delete)
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      canUploadContent: true,
      canEditContent: true,
      canDeleteContent: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const movieData = {
    title: "Neon Horizon",
    type: "movie",
    posterUrl: "https://example.com/neon.jpg",
    description: "Sci-fi adventure",
    releaseYear: 2025,
    genre: "Sci-Fi",
    duration: "2h 05m",
    category: "Hollywood",
    streamUrl: "https://example.com/neon.m3u8",
    downloadUrl: "https://example.com/neon.mp4",
    featured: false,
    trending: true,
    popular: true,
    createdBy: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Alice CAN upload and edit content
  await assertSucceeds(aliceDb.collection("content").doc("neon_1").set(movieData));
  await assertSucceeds(
    aliceDb.collection("content").doc("neon_1").update({
      title: "Neon Horizon Extended",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice CANNOT delete content (delete permission was not granted)
  await assertFails(aliceDb.collection("content").doc("neon_1").delete());

  // Alice CANNOT touch social links or block members
  await assertFails(
    aliceDb.collection("settings").doc("social").set({
      instagramLink: "https://instagram.com/hack",
      telegramLink: "https://t.me/hack",
      updatedAt: now,
    })
  );

  // Alice CAN create her own 'edit' audit log as role='editor', CANNOT spoof 'owner' or log 'delete'
  await assertSucceeds(
    aliceDb.collection("contentAuditLogs").doc("log_1").set({
      actorUid: ALICE_UID,
      actorName: "Alice Editor",
      actorUsername: "alice_ed",
      actorRole: "editor",
      action: "edit",
      targetType: "content",
      targetId: "neon_1",
      targetTitle: "Neon Horizon Extended",
      summary: "Updated Title",
      changes: ["Title: \"Neon Horizon\" → \"Neon Horizon Extended\""],
      createdAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("contentAuditLogs").doc("log_spoof").set({
      actorUid: ALICE_UID,
      actorName: "Alice Editor",
      actorUsername: "alice_ed",
      actorRole: "owner",
      action: "edit",
      targetType: "content",
      targetId: "neon_1",
      targetTitle: "Neon Horizon",
      summary: "Spoof",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("contentAuditLogs").doc("log_del").set({
      actorUid: ALICE_UID,
      actorName: "Alice Editor",
      actorUsername: "alice_ed",
      actorRole: "editor",
      action: "delete",
      targetType: "content",
      targetId: "neon_1",
      targetTitle: "Neon Horizon",
      summary: "Fake delete",
      createdAt: now,
    })
  );

  // Only Owner can read audit logs; logs are immutable
  await assertFails(aliceDb.collection("contentAuditLogs").get());
  await assertFails(bobDb.collection("contentAuditLogs").doc("log_1").get());
  await assertSucceeds(adminDb.collection("contentAuditLogs").get());
  await assertFails(
    adminDb.collection("contentAuditLogs").doc("log_1").update({ summary: "Tampered" })
  );
  await assertFails(adminDb.collection("contentAuditLogs").doc("log_1").delete());

  // If Owner blocks Alice, her delegated edit access is instantly revoked
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("content").doc("neon_1").update({
      title: "Blocked edit",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
