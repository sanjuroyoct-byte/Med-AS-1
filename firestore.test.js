const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_mbbs_123";
const BOB_UID = "bob_mbbs_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated users cannot read or write any Med AS collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const nowPast = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("studyTasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      studentName: "Anon Student",
      activeYearId: "year_3",
      dailyTargetHours: 4,
      defaultMarks: 5,
      preferredLevel: 2,
      themeMode: "SYSTEM",
      onboardingCompleted: true,
      lastSyncedCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
});

test("UserProfile: owner create, partial update, shadow field rejection, and timestamp validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      studentName: "Ananya Sharma",
      universityName: "MUHS",
      activeYearId: "year_3",
      dailyTargetHours: 5,
      defaultMarks: 10,
      preferredLevel: 2,
      themeMode: "LIGHT",
      examCountdownLabel: "Prof III",
      onboardingCompleted: true,
      lastSyncedCount: 4,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyTargetHours: 6,
      lastSyncedCount: 12,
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

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyTargetHours: 3,
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's profile or subcollections", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      studentName: "Alice",
      activeYearId: "year_3",
      dailyTargetHours: 4,
      defaultMarks: 5,
      preferredLevel: 2,
      themeMode: "SYSTEM",
      onboardingCompleted: true,
      lastSyncedCount: 1,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(ALICE_UID).collection("studyTasks").doc("plan_abc123").set({
      title: "Revise CSOM CSOM complications",
      subjectName: "ENT",
      planPeriod: "DAILY",
      scheduledDateEpochDay: 20400,
      targetMinutes: 45,
      completed: false,
      reminderEnabled: true,
      reminderHour: 19,
      reminderMinute: 0,
      notes: "",
      clientCreatedAtMs: Date.now() - 10000,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("studyTasks").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("studyTasks").doc("plan_abc123").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("StudyTasks, Flashcards, RevisionEntries, QuestionStates, and ExamAttempts mirror Kotlin writes & reject @DocumentId id", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Study Task
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyTasks").doc("plan_ent1").set({
      title: "Mastoidectomy indications",
      subjectId: "subj_ent",
      subjectName: "ENT",
      questionId: "tm_ent_1",
      planPeriod: "DAILY",
      scheduledDateEpochDay: 20400,
      targetMinutes: 45,
      completed: false,
      reminderEnabled: false,
      reminderHour: 19,
      reminderMinute: 0,
      notes: "Draw mastoid triangle",
      clientCreatedAtMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("studyTasks").get());

  // Flashcard (rejects 'id' field inside body when @DocumentId is used)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("flashcards").doc("fc_bad").set({
      id: "fc_bad",
      subjectName: "ENT",
      chapterTitle: "Middle Ear",
      frontPrompt: "Cholesteatoma management",
      backAnswer: "Canal wall down / up mastoidectomy",
      difficult: true,
      repetitions: 0,
      intervalDays: 0,
      easeFactor: 2.5,
      nextReviewAtEpochMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("flashcards").doc("fc_1").set({
      questionId: "tm_ent_1",
      subjectId: "subj_ent",
      subjectName: "ENT",
      chapterTitle: "Middle Ear",
      frontPrompt: "Cholesteatoma management",
      backAnswer: "Canal wall down / up mastoidectomy",
      difficult: true,
      repetitions: 1,
      intervalDays: 1,
      easeFactor: 2.5,
      nextReviewAtEpochMs: 1700086400000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Revision Entry
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("revisionEntries").doc("rev_1").set({
      questionId: "tm_ent_1",
      subjectId: "subj_ent",
      subjectName: "ENT",
      chapterTitle: "Middle Ear",
      originalQuestion: "Classify CSOM and outline management of atticoantral disease.",
      marks: 10,
      personalNotes: "Include Korner's septum and MacEwen's triangle",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Question State
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionStates").doc("tm_ent_1").set({
      questionId: "tm_ent_1",
      answerStatus: "COMPLETED",
      bookmarked: true,
      asramFirstInternal: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Exam Attempt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("examAttempts").doc("mock_1").set({
      title: "ENT Prof III Mock",
      subjectId: "subj_ent",
      subjectName: "ENT",
      totalMarks: 50,
      durationMinutes: 90,
      scoredMarks: 41,
      questionCount: 6,
      completedAtEpochMs: 1700000500000,
      createdAt: created,
      updatedAt: created,
    })
  );
});
