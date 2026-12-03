import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onDocumentWritten } from "firebase-functions/v2/firestore";

initializeApp();

const DATABASE_ID = "ai-studio-android-medas-d9633f7d-fe1a-4281-af68-11229f6b848b";
const db = getFirestore(DATABASE_ID);

/**
 * Syncs custom Auth claims whenever /admins/{uid} changes so trusted backend checks
 * and Storage/Auth tokens stay aligned with the authoritative /admins registry.
 */
export const syncAdminCustomClaims = onDocumentWritten(
  {
    document: "admins/{uid}",
    database: DATABASE_ID,
  },
  async (event) => {
    const uid = event.params.uid;
    const afterData = event.data?.after?.data();
    const auth = getAuth();

    if (!afterData || afterData.active !== true) {
      await auth.setCustomUserClaims(uid, {
        medSignAdmin: false,
        role: "STUDENT",
        assignedCollegeIds: [],
      });
      return;
    }

    await auth.setCustomUserClaims(uid, {
      medSignAdmin: true,
      role: String(afterData.role || "EVALUATOR"),
      assignedCollegeIds: Array.isArray(afterData.assignedCollegeIds)
        ? afterData.assignedCollegeIds.slice(0, 50)
        : [],
    });
  }
);

/**
 * Allows an authenticated Super Admin or College Admin to enroll a student by email
 * without exposing student user lookups to the client app.
 */
export const assignStudentToCollegeByEmail = onCall(async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }

  const callerUid = request.auth.uid;
  const adminSnap = await db.collection("admins").doc(callerUid).get();
  const adminData = adminSnap.data();
  if (!adminSnap.exists || adminData?.active !== true) {
    throw new HttpsError("permission-denied", "Med-Sign Admin privileges required.");
  }

  const collegeId = String(request.data?.collegeId || "").trim();
  const studentEmail = String(request.data?.studentEmail || "").trim().toLowerCase();
  const academicYearId = String(request.data?.academicYearId || "year_3").trim();
  const batchId = String(request.data?.batchId || "").trim();
  const assignedExamIds = Array.isArray(request.data?.assignedExamIds)
    ? request.data.assignedExamIds.map(String).slice(0, 40)
    : [];

  if (!collegeId || !studentEmail || !batchId) {
    throw new HttpsError("invalid-argument", "collegeId, studentEmail, and batchId are required.");
  }

  const assignedColleges: string[] = Array.isArray(adminData.assignedCollegeIds)
    ? adminData.assignedCollegeIds
    : [];
  if (adminData.role !== "SUPER_ADMIN" && !assignedColleges.includes(collegeId)) {
    throw new HttpsError("permission-denied", "Not authorized for the target college.");
  }

  const userRecord = await getAuth().getUserByEmail(studentEmail);
  const collegeSnap = await db.collection("colleges").doc(collegeId).get();
  if (!collegeSnap.exists) {
    throw new HttpsError("not-found", "Target college does not exist.");
  }

  const collegeData = collegeSnap.data() || {};
  const collegeName = String(collegeData.name || "Medical College");
  const adminUids = Array.isArray(collegeData.adminUids) ? collegeData.adminUids.slice(0, 20) : [callerUid];
  const enrollmentId = `${collegeId}_${userRecord.uid}`;

  const batch = db.batch();
  batch.set(
    db.collection("colleges").doc(collegeId).collection("members").doc(userRecord.uid),
    {
      studentUid: userRecord.uid,
      studentName: userRecord.displayName || studentEmail,
      academicYearId,
      batchId,
      status: "ACTIVE",
      assignedExamIds,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    }
  );
  batch.set(db.collection("collegeEnrollments").doc(enrollmentId), {
    studentUid: userRecord.uid,
    studentEmail: userRecord.email || studentEmail,
    studentName: userRecord.displayName || studentEmail,
    collegeId,
    collegeName,
    academicYearId,
    batchId,
    assignedExamIds,
    adminUids,
    status: "ACTIVE",
    createdByUid: callerUid,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();

  return {
    studentUid: userRecord.uid,
    enrollmentId,
    status: "ACTIVE",
  };
});

/**
 * Audit trail when a human evaluator updates or finalizes a handwritten answer submission.
 */
export const recordEvaluationAudit = onDocumentWritten(
  {
    document: "colleges/{collegeId}/answerSubmissions/{submissionId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const beforeStatus = event.data?.before?.data()?.status;
    const afterData = event.data?.after?.data();
    if (!afterData || beforeStatus === afterData.status) {
      return;
    }
    if (afterData.status === "EVALUATED" || afterData.status === "REVISION_REQUIRED") {
      await db
        .collection("colleges")
        .doc(event.params.collegeId)
        .collection("evaluationAudit")
        .add({
          submissionId: event.params.submissionId,
          studentUid: afterData.studentUid,
          questionId: afterData.questionId,
          status: afterData.status,
          evaluatorUid: afterData.humanEvaluation?.evaluatorUid || null,
          awardedMarks: afterData.humanEvaluation?.awardedMarks ?? null,
          recordedAt: FieldValue.serverTimestamp(),
        });
    }
  }
);
