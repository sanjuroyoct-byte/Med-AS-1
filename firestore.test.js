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
const SUPER_ADMIN_UID = "super_admin_001";
const ASRAM_ADMIN_UID = "asram_admin_002";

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
  await assertFails(unauthDb.collection("colleges").get());
  await assertFails(unauthDb.collection("admins").doc(SUPER_ADMIN_UID).get());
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

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyTargetHours: 6,
      lastSyncedCount: 12,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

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
      title: "Revise CSOM complications",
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

test("StudyTasks, Flashcards, RevisionEntries, QuestionStates, and ExamAttempts mirror Kotlin writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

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

test("Med-Sign Admin RBAC: students cannot self-escalate, super admin manages college admins", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(SUPER_ADMIN_UID).set({
      uid: SUPER_ADMIN_UID,
      email: "super@medas.edu",
      role: "SUPER_ADMIN",
      assignedCollegeIds: [],
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Regular student Alice cannot grant herself admin privileges or create colleges
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@student.edu",
      role: "SUPER_ADMIN",
      assignedCollegeIds: [],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("colleges").doc("col_hacked").set({
      name: "Rogue College",
      shortCode: "ROG",
      universityName: "Mock Univ",
      openCatalog: true,
      active: true,
      adminUids: [ALICE_UID],
      createdByUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Super Admin can grant ASRAM_ADMIN_UID access to college_asram
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  await assertSucceeds(
    superDb.collection("admins").doc(ASRAM_ADMIN_UID).set({
      uid: ASRAM_ADMIN_UID,
      email: "hod.ent@asram.edu",
      role: "COLLEGE_ADMIN",
      assignedCollegeIds: ["college_asram"],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // ASRAM Admin can create college_asram, but CANNOT create college_gmc
  const asramAdminDb = testEnv.authenticatedContext(ASRAM_ADMIN_UID).firestore();
  await assertSucceeds(
    asramAdminDb.collection("colleges").doc("college_asram").set({
      name: "ASRAM Medical College",
      shortCode: "ASRAM",
      universityName: "Dr. NTR UHS",
      city: "Eluru",
      openCatalog: false,
      active: true,
      adminUids: [ASRAM_ADMIN_UID],
      createdByUid: ASRAM_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Super Admin creates isolated college_gmc
  await assertSucceeds(
    superDb.collection("colleges").doc("college_gmc").set({
      name: "Guntur Medical College",
      shortCode: "GMC",
      universityName: "Dr. NTR UHS",
      city: "Guntur",
      openCatalog: false,
      active: true,
      adminUids: [SUPER_ADMIN_UID],
      createdByUid: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // ASRAM Admin cannot mutate GMC examinations
  await assertFails(
    asramAdminDb.collection("colleges").doc("college_gmc").collection("examinations").doc("exam_1").set({
      collegeId: "college_gmc",
      academicYearId: "year_3",
      batchId: "batch_2022",
      examType: "FIRST_INTERNAL",
      title: "Unauthorized Hijack",
      startDateEpochDay: 20500,
      endDateEpochDay: 20510,
      circularSummary: "",
      published: true,
      collegeAdminUids: [ASRAM_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Multi-college isolation & published vs draft exam syllabus access", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ASRAM_ADMIN_UID).set({
      uid: ASRAM_ADMIN_UID,
      email: "admin@asram.edu",
      role: "COLLEGE_ADMIN",
      assignedCollegeIds: ["college_asram"],
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("colleges").doc("college_asram").set({
      name: "ASRAM Medical College",
      shortCode: "ASRAM",
      universityName: "Dr. NTR UHS",
      openCatalog: false,
      active: true,
      adminUids: [ASRAM_ADMIN_UID],
      createdByUid: ASRAM_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("colleges").doc("college_gmc").set({
      name: "GMC",
      shortCode: "GMC",
      universityName: "Dr. NTR UHS",
      openCatalog: false,
      active: true,
      adminUids: [SUPER_ADMIN_UID],
      createdByUid: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    });
    // Enroll Alice ONLY in ASRAM
    await db.collection("colleges").doc("college_asram").collection("members").doc(ALICE_UID).set({
      studentUid: ALICE_UID,
      studentName: "Alice",
      academicYearId: "year_3",
      batchId: "batch_2022",
      status: "ACTIVE",
      assignedExamIds: ["exam_asram_int1"],
      createdAt: created,
      updatedAt: created,
    });
    // Published exam & syllabus node in ASRAM
    await db.collection("colleges").doc("college_asram").collection("examinations").doc("exam_asram_int1").set({
      collegeId: "college_asram",
      academicYearId: "year_3",
      batchId: "batch_2022",
      examType: "FIRST_INTERNAL",
      title: "1st Internal Assessment",
      startDateEpochDay: 20500,
      endDateEpochDay: 20505,
      circularSummary: "Bring apron and logbook",
      published: true,
      collegeAdminUids: [ASRAM_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    });
    // Unpublished draft exam in ASRAM
    await db.collection("colleges").doc("college_asram").collection("examinations").doc("exam_asram_draft").set({
      collegeId: "college_asram",
      academicYearId: "year_3",
      batchId: "batch_2022",
      examType: "SECOND_INTERNAL",
      title: "2nd Internal Draft",
      startDateEpochDay: 20550,
      endDateEpochDay: 20555,
      circularSummary: "Draft only",
      published: false,
      collegeAdminUids: [ASRAM_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    });
    // Published exam in GMC
    await db.collection("colleges").doc("college_gmc").collection("examinations").doc("exam_gmc_int1").set({
      collegeId: "college_gmc",
      academicYearId: "year_3",
      batchId: "batch_2022",
      examType: "FIRST_INTERNAL",
      title: "GMC 1st Internal",
      startDateEpochDay: 20500,
      endDateEpochDay: 20505,
      circularSummary: "Private",
      published: true,
      collegeAdminUids: [SUPER_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Alice reads ASRAM published exam (filtered)
  await assertSucceeds(
    aliceDb.collection("colleges").doc("college_asram").collection("examinations")
      .where("published", "==", true).get()
  );
  // Alice CANNOT read ASRAM draft exam or unfiltered list
  await assertFails(
    aliceDb.collection("colleges").doc("college_asram").collection("examinations").get()
  );
  await assertFails(
    aliceDb.collection("colleges").doc("college_asram").collection("examinations").doc("exam_asram_draft").get()
  );
  // Alice CANNOT read GMC published exam (wrong college)
  await assertFails(
    aliceDb.collection("colleges").doc("college_gmc").collection("examinations")
      .where("published", "==", true).get()
  );
  // Bob (unenrolled) CANNOT read ASRAM exams or self-enroll into private college
  await assertFails(
    bobDb.collection("colleges").doc("college_asram").collection("examinations")
      .where("published", "==", true).get()
  );
  await assertFails(
    bobDb.collection("colleges").doc("college_asram").collection("members").doc(BOB_UID).set({
      studentUid: BOB_UID,
      studentName: "Bob",
      academicYearId: "year_3",
      batchId: "batch_2022",
      status: "ACTIVE",
      assignedExamIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Handwritten Answer Submissions: privacy, no self-grading, human evaluation lock", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ASRAM_ADMIN_UID).set({
      uid: ASRAM_ADMIN_UID,
      email: "admin@asram.edu",
      role: "EVALUATOR",
      assignedCollegeIds: ["college_asram"],
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("colleges").doc("college_asram").set({
      name: "ASRAM",
      shortCode: "ASRAM",
      universityName: "NTRUHS",
      openCatalog: false,
      active: true,
      adminUids: [ASRAM_ADMIN_UID],
      createdByUid: ASRAM_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("colleges").doc("college_asram").collection("members").doc(ALICE_UID).set({
      studentUid: ALICE_UID,
      studentName: "Alice",
      academicYearId: "year_3",
      batchId: "batch_2022",
      status: "ACTIVE",
      assignedExamIds: ["exam_1"],
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ASRAM_ADMIN_UID).firestore();

  const subRef = aliceDb.collection("colleges").doc("college_asram").collection("answerSubmissions").doc("sub_1");

  // Student cannot submit with pre-filled humanEvaluation or status EVALUATED
  await assertFails(
    aliceDb.collection("colleges").doc("college_asram").collection("answerSubmissions").doc("sub_hack").set({
      studentUid: ALICE_UID,
      studentName: "Alice",
      collegeId: "college_asram",
      examId: "exam_1",
      subjectId: "subj_ent",
      subjectName: "ENT",
      chapterTitle: "Middle Ear",
      questionId: "tm_ent_1",
      questionText: "CSOM classification",
      questionType: "LAQ",
      maxMarks: 10,
      status: "EVALUATED",
      pages: [],
      humanEvaluation: {
        awardedMarks: 10,
        maxMarks: 10,
        coveredPoints: ["All"],
        missingPoints: [],
        incorrectStatements: [],
        evaluatorComments: "Self graded",
        modelAnswer: "Model",
        improvementSuggestions: "",
        evaluatorUid: ALICE_UID,
        evaluatorName: "Alice",
        evaluatedAtEpochMs: 1700000000000,
      },
      studentNotes: "",
      collegeAdminUids: [ASRAM_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student creates valid DRAFT then submits
  await assertSucceeds(
    subRef.set({
      studentUid: ALICE_UID,
      studentName: "Alice",
      studentEmail: "alice@asram.edu",
      collegeId: "college_asram",
      examId: "exam_1",
      subjectId: "subj_ent",
      subjectName: "ENT",
      chapterTitle: "Middle Ear",
      topicTitle: "Atticoantral CSOM",
      questionId: "tm_ent_1",
      questionText: "Classify CSOM and outline management of atticoantral disease.",
      questionType: "LAQ",
      maxMarks: 10,
      status: "DRAFT",
      pages: [
        {
          pageOrder: 0,
          fileName: "page_1.jpg",
          mimeType: "image/jpeg",
          storagePath: "colleges/college_asram/answerSubmissions/alice_mbbs_123/sub_1/page_1.jpg",
          downloadUrl: "",
        },
      ],
      studentNotes: "First draft attempt",
      collegeAdminUids: [ASRAM_ADMIN_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student lists ONLY own submissions
  await assertSucceeds(
    aliceDb.collection("colleges").doc("college_asram").collection("answerSubmissions")
      .where("studentUid", "==", ALICE_UID).get()
  );

  // Bob cannot view or modify Alice's private handwritten answer
  await assertFails(
    bobDb.collection("colleges").doc("college_asram").collection("answerSubmissions").doc("sub_1").get()
  );
  await assertFails(
    bobDb.collection("colleges").doc("college_asram").collection("answerSubmissions").get()
  );

  // Student submits for evaluation
  await assertSucceeds(
    subRef.update({
      status: "SUBMITTED",
      submittedAtEpochMs: 1700000100000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Evaluator lists college submissions and awards official human marks
  await assertSucceeds(
    adminDb.collection("colleges").doc("college_asram").collection("answerSubmissions")
      .where("collegeAdminUids", "array-contains", ASRAM_ADMIN_UID).get()
  );

  await assertSucceeds(
    adminDb.collection("colleges").doc("college_asram").collection("answerSubmissions").doc("sub_1").update({
      status: "EVALUATED",
      humanEvaluation: {
        awardedMarks: 8,
        maxMarks: 10,
        coveredPoints: ["Tubotympanic vs Atticoantral", "Cholesteatoma pathogenesis"],
        missingPoints: ["Intracranial complications table"],
        incorrectStatements: [],
        evaluatorComments: "Well drawn mastoid diagram.",
        modelAnswer: "Include Schwartz & Modified Radical Mastoidectomy steps.",
        improvementSuggestions: "Add cranial nerve VI & VII signs.",
        evaluatorUid: ASRAM_ADMIN_UID,
        evaluatorName: "Dr. Rao (ENT)",
        evaluatedAtEpochMs: 1700000200000,
      },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: once EVALUATED, student cannot mutate pages/notes or tamper marks
  await assertFails(
    subRef.update({
      studentNotes: "Tampering after grading",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("NEET-PG mock attempts and study session logs enforce owner isolation and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("neetPgMocks").doc("mock_pg_1").set({
      modeTitle: "Third MBBS Mixed PYQ Test",
      subjectFilter: "All",
      totalQuestions: 20,
      correctCount: 15,
      wrongCount: 4,
      skippedCount: 1,
      scoreMarks: 56,
      maxMarks: 80,
      durationMinutes: 20,
      completedAtEpochMs: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyLogs").doc("log_1").set({
      moduleType: "NEET_PG",
      subjectName: "PSM",
      durationMinutes: 35,
      loggedDateEpochDay: 20400,
      clientCreatedAtMs: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid score exceeding maxMarks must be rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("neetPgMocks").doc("mock_bad").set({
      modeTitle: "Bad Mock",
      subjectFilter: "ENT",
      totalQuestions: 10,
      correctCount: 10,
      wrongCount: 0,
      skippedCount: 0,
      scoreMarks: 100,
      maxMarks: 40,
      durationMinutes: 10,
      completedAtEpochMs: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user access must fail
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("neetPgMocks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("studyLogs").get()
  );
});

