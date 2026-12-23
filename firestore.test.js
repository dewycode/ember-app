const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ember_123";
const BOB_UID = "bob_ember_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validUserProfile(uid, created = pastDate(10000)) {
  return {
    userId: uid,
    displayName: "Alex",
    streakStartedAtMs: 1734250000000,
    bestStreakSeconds: 86400,
    previousStreakSeconds: 43200,
    protectMode: "ON",
    inAppSettingsLock: false,
    biometricLockEnabled: false,
    websiteProtectionStatus: "NOT_CONFIGURED",
    onboardingCompleted: true,
    reducedMotion: false,
    completedLessonIds: ["lesson_urge_surfing"],
    completedMeditationIds: ["med_anchor_breath"],
    unlockedAchievementIds: ["first_24h"],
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

test("Unauthenticated user cannot read or write any EMBER data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("journal_entries").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_days")
      .doc("2026-12-15")
      .set({
        userId: ALICE_UID,
        dateKey: "2026-12-15",
        exerciseDone: true,
        learningDone: false,
        mindfulnessDone: false,
        exerciseMinutes: 20,
        learningMinutes: 0,
        mindfulnessMinutes: 0,
        trackedClean: true,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("UserProfile create, partial update, pinHash rejection, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Reject creating a new profile with cloud pinHash
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserProfile(ALICE_UID, created),
      pinHash: "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4",
    })
  );

  // Valid create without pinHash succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, created))
  );

  // Partial update succeeds while preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      protectMode: "STRICT",
      inAppSettingsLock: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject adding pinHash via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pinHash: "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4",
      updatedAt: pastDate(900),
    })
  );

  // Cross-user read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      protectMode: "OFF",
      updatedAt: pastDate(1000),
    })
  );

  // Reject listing /users root collection
  await assertFails(aliceDb.collection("users").get());

  // Reject immutable createdAt mutation and future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      protectMode: "OFF",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid protectMode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      protectMode: "HYPER",
      updatedAt: pastDate(500),
    })
  );
});

test("Existing-user legacy pinHash migration preserves access and forbids re-adding pinHash", async () => {
  const created = pastDate(20000);
  const legacyHash = "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4";

  // Seed a legacy document containing pinHash as existed before migration
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .set({
        ...validUserProfile(ALICE_UID, created),
        inAppSettingsLock: true,
        biometricLockEnabled: true,
        pinHash: legacyHash,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Normal partial update still works before legacy pinHash is deleted (no lockout)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alex Migrated",
      updatedAt: pastDate(5000),
    })
  );

  // Modifying pinHash to a different value is forbidden
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pinHash: "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
      updatedAt: pastDate(4000),
    })
  );

  // Removing legacy pinHash via full-document write without pinHash triggers allow update and succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserProfile(ALICE_UID, created),
      displayName: "Alex Migrated",
      inAppSettingsLock: true,
      biometricLockEnabled: true,
      updatedAt: pastDate(3000),
    })
  );

  // Once removed, re-adding pinHash is forbidden
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pinHash: legacyHash,
      updatedAt: pastDate(2000),
    })
  );
});

test("Profile ID lists reject malformed types, unknown IDs, and oversized values at any index", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(userRef.set(validUserProfile(ALICE_UID, created)));

  // Valid full catalog IDs succeed
  await assertSucceeds(
    userRef.update({
      completedLessonIds: [
        "lesson_urge_surfing",
        "lesson_cue_routine",
        "lesson_dopamine_baseline",
        "lesson_lapse_recovery",
      ],
      completedMeditationIds: ["med_anchor_breath", "med_body_scan", "med_evening_reset"],
      unlockedAchievementIds: [
        "first_24h",
        "seven_days",
        "thirty_days",
        "urge_navigator",
        "habit_trifecta",
        "private_reflector",
      ],
      updatedAt: pastDate(1000),
    })
  );

  // Reject non-string element at index 1 in completedLessonIds
  await assertFails(
    userRef.update({
      completedLessonIds: ["lesson_urge_surfing", 12345],
      updatedAt: pastDate(900),
    })
  );

  // Reject map element at index 1 in completedMeditationIds
  await assertFails(
    userRef.update({
      completedMeditationIds: ["med_anchor_breath", { id: "med_body_scan" }],
      updatedAt: pastDate(800),
    })
  );

  // Reject unknown/arbitrary string at index 1 in unlockedAchievementIds
  await assertFails(
    userRef.update({
      unlockedAchievementIds: ["first_24h", "arbitrary_injected_value"],
      updatedAt: pastDate(700),
    })
  );

  // Reject oversized string in completedLessonIds
  await assertFails(
    userRef.update({
      completedLessonIds: ["lesson_urge_surfing", "x".repeat(1000)],
      updatedAt: pastDate(600),
    })
  );

  // Reject unknown lesson ID at index 0
  await assertFails(
    userRef.update({
      completedLessonIds: ["lesson_nonexistent"],
      updatedAt: pastDate(500),
    })
  );
});

test("HabitDay create, update, and bounded Kotlin list queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_days")
      .doc("2026-12-15")
      .set({
        userId: ALICE_UID,
        dateKey: "2026-12-15",
        exerciseDone: true,
        learningDone: false,
        mindfulnessDone: true,
        exerciseMinutes: 30,
        learningMinutes: 0,
        mindfulnessMinutes: 10,
        trackedClean: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bounded query matching EmberRepository.observeHabitDays
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_days")
      .orderBy("dateKey", "desc")
      .limit(180)
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_days")
      .doc("2026-12-15")
      .update({
        learningDone: true,
        learningMinutes: 20,
        updatedAt: pastDate(1000),
      })
  );

  // Reject @DocumentId 'id' leakage
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_days")
      .doc("2026-12-16")
      .set({
        id: "2026-12-16",
        userId: ALICE_UID,
        dateKey: "2026-12-16",
        exerciseDone: false,
        learningDone: false,
        mindfulnessDone: false,
        exerciseMinutes: 0,
        learningMinutes: 0,
        mindfulnessMinutes: 0,
        trackedClean: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob cannot list Alice's habit_days
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("habit_days").get()
  );
});

test("JournalEntry, SupportSession, StreakRun, and Challenge rules & bounded queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // JournalEntry create, update, bounded achievement check query, and delete
  const journalRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("journal_entries")
    .doc("entry_01");
  await assertSucceeds(
    journalRef.set({
      userId: ALICE_UID,
      section: "TASK",
      title: "Evening wind-down",
      body: "Leave phone outside bedroom at 10 PM.",
      mood: "Steady",
      taskCompleted: false,
      scheduledDateKey: "2026-12-15",
      dueTimeLabel: "22:00",
      reminderMinutesBefore: 15,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    journalRef.update({
      taskCompleted: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("journal_entries")
      .limit(3)
      .get()
  );

  // Cross-user journal access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("journal_entries")
      .doc("entry_01")
      .get()
  );

  // SupportSession & bounded threshold query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("support_sessions")
      .doc("sess_01")
      .set({
        userId: ALICE_UID,
        exerciseType: "PACED_BREATHING",
        durationSeconds: 120,
        score: 100,
        outcomeNote: "Felt calmer after 4-7-8 breathing.",
        urgeIntensityBefore: 7,
        urgeIntensityAfter: 3,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("support_sessions")
      .limit(3)
      .get()
  );

  // StreakRun & bounded list query matching EmberRepository.observeStreakRuns
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("streak_runs")
      .doc("run_01")
      .set({
        userId: ALICE_UID,
        startedAtMs: 1734000000000,
        endedAtMs: 1734172800000,
        durationSeconds: 172800,
        reflectionNote: "Late night stress trigger.",
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("streak_runs")
      .orderBy("endedAtMs", "desc")
      .limit(50)
      .get()
  );

  // Challenge with terminal state locking on COMPLETED
  const chalRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("challenges")
    .doc("chal_01");
  await assertSucceeds(
    chalRef.set({
      userId: ALICE_UID,
      title: "7-Day Morning Clarity",
      description: "No phone for first 30 minutes after waking.",
      targetDays: 7,
      completedDays: 6,
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    chalRef.update({
      completedDays: 7,
      status: "COMPLETED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    chalRef.update({
      completedDays: 1,
      status: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
});

test("Guest migration preserves historical createdAt timestamps and supports full cloud data deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const historicalCreated = pastDate(86400000); // 24h earlier local guest creation
  const nowUpdated = pastDate(1000);

  // Migrated profile + habit + streak run preserving historical createdAt <= request.time
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, historicalCreated))
  );
  const habitRef = aliceDb.collection("users").doc(ALICE_UID).collection("habit_days").doc("2026-12-10");
  await assertSucceeds(
    habitRef.set({
      userId: ALICE_UID,
      dateKey: "2026-12-10",
      exerciseDone: true,
      learningDone: false,
      mindfulnessDone: false,
      exerciseMinutes: 30,
      learningMinutes: 0,
      mindfulnessMinutes: 0,
      trackedClean: true,
      createdAt: historicalCreated,
      updatedAt: nowUpdated,
    })
  );

  // Server read-back check and deletion of user-owned records
  const readBack = await assertSucceeds(habitRef.get());
  if (!readBack.exists || readBack.data().exerciseDone !== true) {
    throw new Error("Expected migrated habit day to be readable back from Firestore");
  }
  await assertSucceeds(habitRef.delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

// -----------------------------------------------------------------------------
// Accountability Partner (Friend Mode) Security Rules Tests
// -----------------------------------------------------------------------------

const VALID_CODE_HASH =
  "a".repeat(64);
const WRONG_CODE_HASH =
  "b".repeat(64);
const CHARLIE_UID = "charlie_ember_789";

function futureMs(offsetMs = 3600000) {
  return Date.now() + offsetMs;
}

test("Friend Mode invite: owner creates, third party cannot read, wrong code or self-accept denied, valid partner accepts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const linkId = "lnk_invite_001";
  const created = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("accountability_links").doc(linkId).set({
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: "",
      partnerDisplayName: "",
      inviteCodeHash: VALID_CODE_HASH,
      status: "INVITED",
      expiresAtMs: futureMs(86400000),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unauthenticated and third-party cannot read INVITED doc (prevents leaking inviteCodeHash)
  await assertFails(unauthDb.collection("accountability_links").doc(linkId).get());
  await assertFails(bobDb.collection("accountability_links").doc(linkId).get());
  // Owner can read
  await assertSucceeds(aliceDb.collection("accountability_links").doc(linkId).get());

  // Owner cannot self-partner
  await assertFails(
    aliceDb.collection("accountability_links").doc(linkId).update({
      partnerUid: ALICE_UID,
      partnerDisplayName: "Alice",
      status: "ACTIVE",
      acceptedCodeHash: VALID_CODE_HASH,
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot accept with wrong invite code hash
  await assertFails(
    bobDb.collection("accountability_links").doc(linkId).update({
      partnerUid: BOB_UID,
      partnerDisplayName: "Bob",
      status: "ACTIVE",
      acceptedCodeHash: WRONG_CODE_HASH,
      updatedAt: pastDate(500),
    })
  );

  // Bob accepts with matching hash
  await assertSucceeds(
    bobDb.collection("accountability_links").doc(linkId).update({
      partnerUid: BOB_UID,
      partnerDisplayName: "Bob",
      status: "ACTIVE",
      acceptedCodeHash: VALID_CODE_HASH,
      updatedAt: pastDate(400),
    })
  );

  // Both Alice and Bob can list ONLY their scoped links
  await assertSucceeds(
    aliceDb.collection("accountability_links").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("accountability_links").where("partnerUid", "==", BOB_UID).get()
  );
  // Unfiltered list denied
  await assertFails(bobDb.collection("accountability_links").get());
  // Charlie cannot read Alice/Bob link
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("accountability_links").doc(linkId).get());
});

test("Friend Mode requests: prevents self-approval, third-party approval, duplicate approval, and allows one-time consume", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const linkId = "lnk_active_001";
  const reqId = "req_disable_001";
  const created = pastDate(5000);

  // Seed active link
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("accountability_links").doc(linkId).set({
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: BOB_UID,
      partnerDisplayName: "Bob",
      inviteCodeHash: VALID_CODE_HASH,
      status: "ACTIVE",
      expiresAtMs: futureMs(86400000),
      createdAt: created,
      updatedAt: created,
    });
  });

  // Alice creates PENDING approval request
  await assertSucceeds(
    aliceDb.collection("accountability_requests").doc(reqId).set({
      linkId,
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: BOB_UID,
      featureKey: "TELEGRAM_SEARCH_BLOCK",
      featureLabel: "Telegram Search Blocking",
      reason: "Testing flow",
      status: "PENDING",
      expiresAtMs: futureMs(3600000),
      decidedByUid: "",
      decidedAtMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice CANNOT self-approve
  await assertFails(
    aliceDb.collection("accountability_requests").doc(reqId).update({
      status: "APPROVED",
      decidedByUid: ALICE_UID,
      decidedAtMs: Date.now() - 1000,
      updatedAt: pastDate(400),
    })
  );

  // Charlie CANNOT read or approve
  await assertFails(charlieDb.collection("accountability_requests").doc(reqId).get());
  await assertFails(
    charlieDb.collection("accountability_requests").doc(reqId).update({
      status: "APPROVED",
      decidedByUid: CHARLIE_UID,
      decidedAtMs: Date.now() - 1000,
      updatedAt: pastDate(400),
    })
  );

  // Bob approves once
  await assertSucceeds(
    bobDb.collection("accountability_requests").doc(reqId).update({
      status: "APPROVED",
      decidedByUid: BOB_UID,
      decidedAtMs: Date.now() - 1000,
      updatedAt: pastDate(300),
    })
  );

  // Bob CANNOT re-decide (duplicate/overwrite approval denied)
  await assertFails(
    bobDb.collection("accountability_requests").doc(reqId).update({
      status: "REJECTED",
      decidedByUid: BOB_UID,
      decidedAtMs: Date.now() - 500,
      updatedAt: pastDate(200),
    })
  );

  // Alice consumes approved request once
  await assertSucceeds(
    aliceDb.collection("accountability_requests").doc(reqId).update({
      status: "CONSUMED",
      updatedAt: pastDate(100),
    })
  );

  // Alice CANNOT consume twice or revert to APPROVED
  await assertFails(
    aliceDb.collection("accountability_requests").doc(reqId).update({
      status: "APPROVED",
      updatedAt: pastDate(50),
    })
  );

  // Scoped list queries succeed; unfiltered denied
  await assertSucceeds(
    aliceDb.collection("accountability_requests").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("accountability_requests").where("partnerUid", "==", BOB_UID).get()
  );
  await assertFails(aliceDb.collection("accountability_requests").get());
});

test("Friend Mode requests: cancellation and expired request guards enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const linkId = "lnk_active_002";
  const created = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.collection("accountability_links").doc(linkId).set({
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: BOB_UID,
      partnerDisplayName: "Bob",
      inviteCodeHash: VALID_CODE_HASH,
      status: "ACTIVE",
      expiresAtMs: futureMs(86400000),
      createdAt: created,
      updatedAt: created,
    });
    // Pre-seed already-expired pending request
    await fsDb.collection("accountability_requests").doc("req_expired_001").set({
      linkId,
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: BOB_UID,
      featureKey: "DNS_PROTECTION",
      featureLabel: "DNS & Keyword Protection",
      reason: "",
      status: "PENDING",
      expiresAtMs: Date.now() - 10000,
      decidedByUid: "",
      decidedAtMs: 0,
      createdAt: created,
      updatedAt: created,
    });
    // Pre-seed pending request to cancel
    await fsDb.collection("accountability_requests").doc("req_cancel_001").set({
      linkId,
      ownerUid: ALICE_UID,
      ownerDisplayName: "Alice",
      partnerUid: BOB_UID,
      featureKey: "PROTECT_MODE",
      featureLabel: "Protection Mode",
      reason: "",
      status: "PENDING",
      expiresAtMs: futureMs(3600000),
      decidedByUid: "",
      decidedAtMs: 0,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Partner CANNOT approve an expired request
  await assertFails(
    bobDb.collection("accountability_requests").doc("req_expired_001").update({
      status: "APPROVED",
      decidedByUid: BOB_UID,
      decidedAtMs: Date.now() - 1000,
      updatedAt: pastDate(200),
    })
  );

  // Owner marks expired request EXPIRED
  await assertSucceeds(
    aliceDb.collection("accountability_requests").doc("req_expired_001").update({
      status: "EXPIRED",
      updatedAt: pastDate(100),
    })
  );

  // Owner cancels pending request
  await assertSucceeds(
    aliceDb.collection("accountability_requests").doc("req_cancel_001").update({
      status: "CANCELLED",
      updatedAt: pastDate(100),
    })
  );
});

