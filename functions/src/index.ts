import * as crypto from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onDocumentWritten } from "firebase-functions/v2/firestore";

initializeApp();

const DATABASE_ID = "ai-studio-android-medas-d9633f7d-fe1a-4281-af68-11229f6b848b";
const db = getFirestore(DATABASE_ID);
const BOOTSTRAPPED_ADMIN_EMAILS = new Set([
  "shanmukhmajji01@gmail.com",
  "sanjuroyoct@gmail.com",
]);
const INVITATION_TTL_MS = 24 * 60 * 60 * 1000;
const INVITE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const VALID_RELATIONSHIPS = new Set(["MOTHER", "FATHER", "GUARDIAN", "OTHER"]);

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

function generateCryptographicInviteCode(): string {
  const bytes = crypto.randomBytes(16);
  const chars: string[] = [];
  for (let i = 0; i < 12; i++) {
    chars.push(INVITE_ALPHABET[bytes[i] % INVITE_ALPHABET.length]);
  }
  return `MEDP-${chars.slice(0, 4).join("")}-${chars.slice(4, 8).join("")}-${chars.slice(8, 12).join("")}`;
}

function normalizeInviteCode(raw: string): string {
  return raw.trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
}

function hashInviteCode(normalizedCode: string): string {
  return crypto.createHash("sha256").update(normalizedCode).digest("hex");
}

async function assertCallerIsAdmin(auth: { uid: string; token: Record<string, unknown> } | undefined): Promise<string> {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  const email = typeof auth.token.email === "string" ? auth.token.email.toLowerCase() : "";
  const emailVerified = auth.token.email_verified === true;
  if (emailVerified && BOOTSTRAPPED_ADMIN_EMAILS.has(email)) {
    return auth.uid;
  }
  const adminSnap = await db.collection("admins").doc(auth.uid).get();
  if (!adminSnap.exists || adminSnap.data()?.active !== true) {
    throw new HttpsError("permission-denied", "Administrator privileges required.");
  }
  return auth.uid;
}

async function appendAccessAuditLog(entry: {
  action: string;
  actorUid: string;
  actorRole: "ADMIN" | "STUDENT" | "PARENT" | "SYSTEM";
  targetStudentUid?: string;
  targetParentUid?: string;
  invitationId?: string;
  linkId?: string;
  reason: string;
}) {
  const logRef = db.collection("access_audit_logs").doc();
  await logRef.set({
    logId: logRef.id,
    action: entry.action,
    actorUid: entry.actorUid,
    actorRole: entry.actorRole,
    targetStudentUid: entry.targetStudentUid || "",
    targetParentUid: entry.targetParentUid || "",
    invitationId: entry.invitationId || "",
    linkId: entry.linkId || "",
    reason: entry.reason.slice(0, 600),
    timestampEpochMs: Date.now(),
    createdAt: FieldValue.serverTimestamp(),
  });
}

/**
 * Generates a cryptographically secure, single-use, 24-hour parent linking invitation.
 * Plaintext code is returned ONCE to the Admin and never stored in Firestore (only SHA-256 hash).
 */
export const createParentInvitation = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const studentUid = String(request.data?.studentUid || "").trim();
  if (!studentUid) {
    throw new HttpsError("invalid-argument", "studentUid is required.");
  }

  const studentSnap = await db.collection("student_profiles").doc(studentUid).get();
  if (!studentSnap.exists) {
    throw new HttpsError("not-found", "Target student profile does not exist.");
  }
  const studentData = studentSnap.data() || {};
  const studentName = String(studentData.fullName || "MBBS Student").slice(0, 120);
  const studentCode = String(studentData.studentCode || studentUid.slice(0, 12)).slice(0, 48);

  const plaintextCode = generateCryptographicInviteCode();
  const normalized = normalizeInviteCode(plaintextCode);
  const codeHash = hashInviteCode(normalized);
  const codeHint = `MEDP-****-****-${normalized.slice(-4)}`;
  const now = Date.now();
  const expiresAtEpochMs = now + INVITATION_TTL_MS;

  const invRef = db.collection("parent_invitations").doc();
  await invRef.set({
    invitationId: invRef.id,
    studentUid,
    studentName,
    studentCode,
    codeHash,
    codeHint,
    status: "ACTIVE",
    expiresAtEpochMs,
    createdByAdminUid: adminUid,
    createdAtEpochMs: now,
    redeemedByParentUid: "",
    redeemedAtEpochMs: 0,
    revokedByAdminUid: "",
    revokedAtEpochMs: 0,
    revokeReason: "",
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  await appendAccessAuditLog({
    action: "INVITATION_CREATED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    invitationId: invRef.id,
    reason: `Generated single-use 24h invitation (${codeHint}) for ${studentName}.`,
  });

  return {
    invitationId: invRef.id,
    plaintextCode,
    codeHint,
    studentUid,
    studentName,
    studentCode,
    expiresAtEpochMs,
    status: "ACTIVE",
  };
});

/**
 * Revokes an unused ACTIVE parent invitation.
 */
export const revokeParentInvitation = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const invitationId = String(request.data?.invitationId || "").trim();
  const reason = String(request.data?.reason || "Revoked by Administrator").trim().slice(0, 400);
  if (!invitationId) {
    throw new HttpsError("invalid-argument", "invitationId is required.");
  }

  const invRef = db.collection("parent_invitations").doc(invitationId);
  const now = Date.now();
  let studentUid = "";

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(invRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Invitation not found.");
    }
    const data = snap.data() || {};
    if (data.status !== "ACTIVE") {
      throw new HttpsError("failed-precondition", `Cannot revoke invitation with status ${data.status}.`);
    }
    studentUid = String(data.studentUid || "");
    tx.update(invRef, {
      status: "REVOKED",
      revokedByAdminUid: adminUid,
      revokedAtEpochMs: now,
      revokeReason: reason,
      updatedAt: FieldValue.serverTimestamp(),
    });
  });

  await appendAccessAuditLog({
    action: "INVITATION_REVOKED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    invitationId,
    reason,
  });

  return { invitationId, status: "REVOKED" };
});

/**
 * Atomically validates and redeems a single-use parent invitation code on the trusted backend.
 * Prevents replay, duplicate redemption, expired codes, and self-linking (creates PENDING request only).
 */
export const redeemParentInvitation = onCall(async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Verified parent authentication is required.");
  }
  const parentUid = request.auth.uid;
  const email = typeof request.auth.token.email === "string" ? request.auth.token.email : "";
  const emailVerified = request.auth.token.email_verified === true;
  const phone = typeof request.auth.token.phone_number === "string" ? request.auth.token.phone_number : "";
  if (!emailVerified && !phone) {
    throw new HttpsError("failed-precondition", "Parent email or phone number must be verified before linking.");
  }

  const rawCode = String(request.data?.invitationCode || "");
  const parentName = String(request.data?.parentName || "").trim().slice(0, 120);
  const relationship = String(request.data?.relationship || "").trim().toUpperCase();
  if (!rawCode.trim() || !parentName || !VALID_RELATIONSHIPS.has(relationship)) {
    throw new HttpsError("invalid-argument", "Valid invitationCode, parentName, and relationship are required.");
  }

  const normalized = normalizeInviteCode(rawCode);
  const codeHash = hashInviteCode(normalized);
  const matchingSnap = await db
    .collection("parent_invitations")
    .where("codeHash", "==", codeHash)
    .limit(1)
    .get();

  if (matchingSnap.empty) {
    await appendAccessAuditLog({
      action: "INVITATION_REJECTED_INVALID",
      actorUid: parentUid,
      actorRole: "PARENT",
      targetParentUid: parentUid,
      reason: "Attempted redemption with unrecognized invitation code.",
    });
    throw new HttpsError("not-found", "Invalid invitation code.");
  }

  const invRef = matchingSnap.docs[0].ref;
  const now = Date.now();
  const verifiedContact = emailVerified ? email : phone;
  const requestRef = db.collection("parent_link_requests").doc();
  let studentUid = "";
  let studentName = "";
  let studentCode = "";
  let codeHint = "";

  try {
    await db.runTransaction(async (tx) => {
      const invSnap = await tx.get(invRef);
      if (!invSnap.exists) {
        throw new HttpsError("not-found", "Invalid invitation code.");
      }
      const inv = invSnap.data() || {};
      studentUid = String(inv.studentUid || "");
      studentName = String(inv.studentName || "");
      studentCode = String(inv.studentCode || "");
      codeHint = String(inv.codeHint || "");

      if (inv.status === "REDEEMED" || inv.redeemedByParentUid) {
        throw new HttpsError("failed-precondition", "REPLAY: This invitation code has already been redeemed.");
      }
      if (inv.status === "REVOKED") {
        throw new HttpsError("failed-precondition", "REVOKED: This invitation code has been revoked by an administrator.");
      }
      if (inv.status !== "ACTIVE" || now >= Number(inv.expiresAtEpochMs || 0)) {
        tx.update(invRef, {
          status: "EXPIRED",
          updatedAt: FieldValue.serverTimestamp(),
        });
        throw new HttpsError("failed-precondition", "EXPIRED: This invitation code has expired after 24 hours.");
      }

      const existingLinkRef = db.collection("parent_student_links").doc(`${parentUid}_${studentUid}`);
      const existingLinkSnap = await tx.get(existingLinkRef);
      if (existingLinkSnap.exists && existingLinkSnap.data()?.status === "ACTIVE") {
        throw new HttpsError("already-exists", "Your account is already actively linked to this student.");
      }

      tx.update(invRef, {
        status: "REDEEMED",
        redeemedByParentUid: parentUid,
        redeemedAtEpochMs: now,
        updatedAt: FieldValue.serverTimestamp(),
      });

      const parentProfileRef = db.collection("parent_profiles").doc(parentUid);
      const parentProfileSnap = await tx.get(parentProfileRef);
      const currentLinkCount = parentProfileSnap.exists ? Number(parentProfileSnap.data()?.activeLinkCount || 0) : 0;
      tx.set(
        parentProfileRef,
        {
          parentUid,
          fullName: parentName,
          verifiedEmail: emailVerified ? email : "",
          verifiedPhone: phone,
          authProvider: phone && !emailVerified ? "PHONE" : "EMAIL",
          role: "PARENT",
          activeLinkCount: currentLinkCount,
          createdAt: parentProfileSnap.exists ? parentProfileSnap.data()?.createdAt : FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      tx.set(requestRef, {
        requestId: requestRef.id,
        invitationId: invRef.id,
        invitationCodeHint: codeHint,
        parentUid,
        parentName,
        verifiedContact,
        studentUid,
        studentName,
        studentCode,
        relationship,
        status: "PENDING",
        requestedAtEpochMs: now,
        reviewedByAdminUid: "",
        reviewedAtEpochMs: 0,
        reviewNotes: "",
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    });
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err);
    const action = msg.includes("REPLAY")
      ? "INVITATION_REJECTED_REPLAY"
      : msg.includes("EXPIRED")
        ? "INVITATION_REJECTED_EXPIRED"
        : "INVITATION_REJECTED_INVALID";
    await appendAccessAuditLog({
      action,
      actorUid: parentUid,
      actorRole: "PARENT",
      targetStudentUid: studentUid,
      targetParentUid: parentUid,
      invitationId: invRef.id,
      reason: msg,
    });
    throw err;
  }

  await appendAccessAuditLog({
    action: "INVITATION_REDEEMED",
    actorUid: parentUid,
    actorRole: "PARENT",
    targetStudentUid: studentUid,
    targetParentUid: parentUid,
    invitationId: invRef.id,
    reason: `Parent ${parentName} (${relationship}) submitted link request for ${studentName}.`,
  });

  return {
    requestId: requestRef.id,
    status: "PENDING",
    studentUid,
    studentName,
    studentCode,
    relationship,
  };
});

/**
 * Admin approves or rejects a PENDING parent linking request atomically.
 * Approval activates /parent_student_links/{parentUid}_{studentUid} and increments activeLinkCount.
 */
export const reviewParentLinkRequest = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const requestId = String(request.data?.requestId || "").trim();
  const decision = String(request.data?.decision || "").trim().toUpperCase();
  const reviewNotes = String(request.data?.reviewNotes || "").trim().slice(0, 500);

  if (!requestId || (decision !== "APPROVE" && decision !== "REJECT")) {
    throw new HttpsError("invalid-argument", "requestId and decision (APPROVE or REJECT) are required.");
  }

  const reqRef = db.collection("parent_link_requests").doc(requestId);
  const now = Date.now();
  let parentUid = "";
  let studentUid = "";
  let linkId = "";

  await db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Linking request not found.");
    }
    const reqData = reqSnap.data() || {};
    if (reqData.status !== "PENDING") {
      throw new HttpsError("failed-precondition", `Request is already ${reqData.status}.`);
    }

    parentUid = String(reqData.parentUid || "");
    studentUid = String(reqData.studentUid || "");
    linkId = `${parentUid}_${studentUid}`;

    tx.update(reqRef, {
      status: decision === "APPROVE" ? "APPROVED" : "REJECTED",
      reviewedByAdminUid: adminUid,
      reviewedAtEpochMs: now,
      reviewNotes,
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (decision === "APPROVE") {
      const linkRef = db.collection("parent_student_links").doc(linkId);
      const existingLink = await tx.get(linkRef);
      const wasActive = existingLink.exists && existingLink.data()?.status === "ACTIVE";
      tx.set(linkRef, {
        linkId,
        parentUid,
        parentName: String(reqData.parentName || ""),
        parentContact: String(reqData.verifiedContact || ""),
        studentUid,
        studentName: String(reqData.studentName || ""),
        studentCode: String(reqData.studentCode || ""),
        relationship: String(reqData.relationship || "GUARDIAN"),
        status: "ACTIVE",
        sourceRequestId: requestId,
        approvedByAdminUid: adminUid,
        approvedAtEpochMs: now,
        revokedByAdminUid: "",
        revokedAtEpochMs: 0,
        revokeReason: "",
        createdAt: existingLink.exists ? existingLink.data()?.createdAt : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (!wasActive) {
        const parentProfileRef = db.collection("parent_profiles").doc(parentUid);
        tx.set(
          parentProfileRef,
          {
            activeLinkCount: FieldValue.increment(1),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    }
  });

  await appendAccessAuditLog({
    action: decision === "APPROVE" ? "LINK_APPROVED" : "LINK_REJECTED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    targetParentUid: parentUid,
    linkId: decision === "APPROVE" ? linkId : "",
    reason: reviewNotes || (decision === "APPROVE" ? "Approved parent link request." : "Rejected parent link request."),
  });

  return { requestId, status: decision === "APPROVE" ? "APPROVED" : "REJECTED", linkId };
});

/**
 * Admin revokes an active parent-student link immediately and updates activeLinkCount.
 */
export const revokeParentStudentLink = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const linkId = String(request.data?.linkId || "").trim();
  const reason = String(request.data?.reason || "").trim().slice(0, 500);
  if (!linkId || !reason) {
    throw new HttpsError("invalid-argument", "linkId and a revocation reason are required.");
  }

  const linkRef = db.collection("parent_student_links").doc(linkId);
  const now = Date.now();
  let parentUid = "";
  let studentUid = "";

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(linkRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Parent-student link not found.");
    }
    const data = snap.data() || {};
    if (data.status !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "Link is already revoked.");
    }
    parentUid = String(data.parentUid || "");
    studentUid = String(data.studentUid || "");

    tx.update(linkRef, {
      status: "REVOKED",
      revokedByAdminUid: adminUid,
      revokedAtEpochMs: now,
      revokeReason: reason,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const parentProfileRef = db.collection("parent_profiles").doc(parentUid);
    const parentProfileSnap = await tx.get(parentProfileRef);
    if (parentProfileSnap.exists) {
      const current = Number(parentProfileSnap.data()?.activeLinkCount || 0);
      tx.update(parentProfileRef, {
        activeLinkCount: Math.max(0, current - 1),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  });

  await appendAccessAuditLog({
    action: "LINK_REVOKED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    targetParentUid: parentUid,
    linkId,
    reason,
  });

  return { linkId, status: "REVOKED" };
});

// =============================================================================
// PARENT DAILY SATISFACTION REVIEW & NEXT-DAY SCHEDULE CONTROL FUNCTIONS
// =============================================================================

function assertVerifiedParentCaller(auth: { uid: string; token: Record<string, unknown> } | undefined): string {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  const emailVerified = auth.token?.email_verified === true;
  const hasPhone = typeof auth.token?.phone_number === "string" && auth.token.phone_number.length > 0;
  if (!emailVerified && !hasPhone) {
    throw new HttpsError(
      "permission-denied",
      "A verified email or phone number is required to submit a parent satisfaction review."
    );
  }
  return auth.uid;
}

/**
 * Trusted backend submission of a mandatory Parent Daily Satisfaction Review (1-5 stars).
 * Enforces:
 * - Active parent-student link
 * - Previous mandatory daily topics completed AND daily theory test submitted
 * - Atomic duplicate prevention per (studentUid, academicEpochDay) across all guardians
 * - Immediate unlock of next day's schedule regardless of star rating
 * - Low rating (<= threshold) triggers an Admin alert & review workflow without blocking unlock or altering marks
 */
export const submitParentDailyReview = onCall(async (request) => {
  const parentUid = assertVerifiedParentCaller(request.auth);
  const studentUid = String(request.data?.studentUid || "").trim();
  const academicEpochDay = Number(request.data?.academicEpochDay);
  const starRating = Number(request.data?.starRating);
  const feedback = String(request.data?.feedback || "").trim().slice(0, 1000);

  if (!studentUid || !Number.isInteger(academicEpochDay) || academicEpochDay <= 0) {
    throw new HttpsError("invalid-argument", "Valid studentUid and academicEpochDay are required.");
  }
  if (!Number.isInteger(starRating) || starRating < 1 || starRating > 5) {
    throw new HttpsError("invalid-argument", "Star rating must be an integer between 1 and 5.");
  }

  const linkId = `${parentUid}_${studentUid}`;
  const linkSnap = await db.collection("parent_student_links").doc(linkId).get();
  if (!linkSnap.exists || linkSnap.data()?.status !== "ACTIVE") {
    throw new HttpsError(
      "permission-denied",
      "You are not an active authorized guardian for this student."
    );
  }
  const linkData = linkSnap.data() || {};

  // Verify student completed mandatory topics and submitted the daily theory test for academicEpochDay
  const topicsSnap = await db
    .collection("academicSchedules")
    .where("scheduledDateEpochDay", "==", academicEpochDay)
    .get();
  const mandatoryTopics = topicsSnap.docs
    .map((d) => d.data())
    .filter(
      (t) =>
        t.isMandatory === true &&
        (t.assignedStudentUid === "ALL" || t.assignedStudentUid === studentUid)
    );
  if (mandatoryTopics.length > 0 && mandatoryTopics.some((t) => t.status !== "COMPLETED")) {
    throw new HttpsError(
      "failed-precondition",
      "Daily review is only allowed after all mandatory scheduled topics for the day are completed."
    );
  }

  const subsSnap = await db
    .collection("assessmentSubmissions")
    .where("studentUid", "==", studentUid)
    .where("scheduledDateEpochDay", "==", academicEpochDay)
    .get();
  const dailySub = subsSnap.docs
    .map((d) => d.data())
    .find(
      (s) =>
        s.assessmentKind === "DAILY_THEORY_TEST" &&
        s.status !== "IN_PROGRESS"
    );
  if (!dailySub) {
    throw new HttpsError(
      "failed-precondition",
      "Daily review is only allowed after the student submits the required daily theory test."
    );
  }

  const policySnap = await db.collection("parent_review_settings").doc("default").get();
  const lowRatingThreshold = Number(policySnap.data()?.lowRatingThreshold || 2);
  const isLowRating = starRating <= lowRatingThreshold;

  const reviewId = `${studentUid}_${academicEpochDay}`;
  const targetEpochDay = academicEpochDay + 1;
  const controlId = `${studentUid}_${targetEpochDay}`;
  const reviewRef = db.collection("parent_daily_reviews").doc(reviewId);
  const controlRef = db.collection("daily_schedule_unlock_controls").doc(controlId);
  const now = Date.now();

  await db.runTransaction(async (tx) => {
    const existingReview = await tx.get(reviewRef);
    if (existingReview.exists) {
      throw new HttpsError(
        "already-exists",
        "A daily satisfaction review has already been submitted for this student and academic day. Only an authorized administrator can apply an audited correction."
      );
    }

    tx.set(reviewRef, {
      reviewId,
      studentUid,
      studentName: String(linkData.studentName || "Student"),
      studentCode: String(linkData.studentCode || ""),
      academicEpochDay,
      parentUid,
      parentName: String(linkData.parentName || "Parent"),
      parentRelationship: String(linkData.relationship || "GUARDIAN"),
      starRating,
      feedback,
      submittedAtEpochMs: now,
      isLowRating,
      adminLowRatingReviewed: false,
      adminLowRatingReviewNote: "",
      adminReviewedByUid: null,
      adminReviewedAtEpochMs: null,
      isAdminCorrected: false,
      originalStarRating: null,
      originalFeedback: null,
      correctionReason: "",
      correctedByAdminUid: null,
      correctedAtEpochMs: null,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    // Next day's schedule unlocks unconditionally upon valid submission (rating never blocks progression)
    const existingCtrl = await tx.get(controlRef);
    const prevCtrl = existingCtrl.data() || {};
    tx.set(
      controlRef,
      {
        controlId,
        studentUid,
        studentName: String(linkData.studentName || "Student"),
        previousAcademicEpochDay: academicEpochDay,
        targetEpochDay,
        previousTopicsCompleted: true,
        previousDailyTestSubmitted: true,
        parentReviewSubmitted: true,
        parentReviewId: reviewId,
        adminOverrideActive: Boolean(prevCtrl.adminOverrideActive || false),
        overrideByAdminUid: prevCtrl.overrideByAdminUid || null,
        overrideByAdminName: String(prevCtrl.overrideByAdminName || ""),
        overrideReason: String(prevCtrl.overrideReason || ""),
        overrideAtEpochMs: prevCtrl.overrideAtEpochMs || null,
        isUnlocked: true,
        updatedAtEpochMs: now,
        createdAt: existingCtrl.exists ? prevCtrl.createdAt : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  });

  await appendAccessAuditLog({
    action: "PARENT_DAILY_REVIEW_SUBMITTED",
    actorUid: parentUid,
    actorRole: "PARENT",
    targetStudentUid: studentUid,
    targetParentUid: parentUid,
    linkId,
    reason: `Submitted ${starRating}/5 daily satisfaction review for epochDay=${academicEpochDay}; unlocked day ${targetEpochDay}.`,
  });

  if (isLowRating) {
    await appendAccessAuditLog({
      action: "PARENT_LOW_RATING_ALERT",
      actorUid: parentUid,
      actorRole: "PARENT",
      targetStudentUid: studentUid,
      targetParentUid: parentUid,
      linkId,
      reason: `Low satisfaction rating (${starRating}/5) flagged for Admin review (epochDay=${academicEpochDay}).`,
    });
  }

  return {
    reviewId,
    controlId,
    targetEpochDay,
    isLowRating,
    isUnlocked: true,
  };
});

/**
 * Authorized Admin override to unlock a student's next-day schedule when a parent misses the grace period.
 * Ensures a student's academic progression is never permanently locked.
 */
export const adminOverrideDailyScheduleUnlock = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const studentUid = String(request.data?.studentUid || "").trim();
  const targetEpochDay = Number(request.data?.targetEpochDay);
  const reason = String(request.data?.reason || "").trim().slice(0, 500);
  const studentName = String(request.data?.studentName || "Student").trim().slice(0, 120);
  const adminName = String(request.data?.adminName || "Administrator").trim().slice(0, 120);

  if (!studentUid || !Number.isInteger(targetEpochDay) || targetEpochDay <= 0) {
    throw new HttpsError("invalid-argument", "Valid studentUid and targetEpochDay are required.");
  }
  if (!reason) {
    throw new HttpsError("invalid-argument", "An audit reason is required for Admin schedule overrides.");
  }

  const controlId = `${studentUid}_${targetEpochDay}`;
  const controlRef = db.collection("daily_schedule_unlock_controls").doc(controlId);
  const now = Date.now();

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(controlRef);
    const existing = snap.data() || {};
    tx.set(
      controlRef,
      {
        controlId,
        studentUid,
        studentName: String(existing.studentName || studentName),
        previousAcademicEpochDay: targetEpochDay - 1,
        targetEpochDay,
        previousTopicsCompleted: Boolean(existing.previousTopicsCompleted ?? true),
        previousDailyTestSubmitted: Boolean(existing.previousDailyTestSubmitted ?? true),
        parentReviewSubmitted: Boolean(existing.parentReviewSubmitted ?? false),
        parentReviewId: existing.parentReviewId || null,
        adminOverrideActive: true,
        overrideByAdminUid: adminUid,
        overrideByAdminName: adminName,
        overrideReason: reason,
        overrideAtEpochMs: now,
        isUnlocked: true,
        updatedAtEpochMs: now,
        createdAt: snap.exists ? existing.createdAt : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  });

  await appendAccessAuditLog({
    action: "ADMIN_SCHEDULE_OVERRIDE_GRANTED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    reason: `Unlocked epochDay=${targetEpochDay}: ${reason}`,
  });

  return { controlId, isUnlocked: true, adminOverrideActive: true };
});

/**
 * Authorized, audited Admin correction of a submitted Parent Daily Satisfaction Review.
 * Preserves original rating/feedback and records immutable audit trail.
 */
export const adminCorrectParentDailyReview = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const reviewId = String(request.data?.reviewId || "").trim();
  const newStarRating = Number(request.data?.newStarRating);
  const newFeedback = String(request.data?.newFeedback || "").trim().slice(0, 1000);
  const correctionReason = String(request.data?.correctionReason || "").trim().slice(0, 500);

  if (!reviewId || !correctionReason) {
    throw new HttpsError("invalid-argument", "reviewId and correctionReason are required.");
  }
  if (!Number.isInteger(newStarRating) || newStarRating < 1 || newStarRating > 5) {
    throw new HttpsError("invalid-argument", "newStarRating must be an integer between 1 and 5.");
  }

  const policySnap = await db.collection("parent_review_settings").doc("default").get();
  const lowRatingThreshold = Number(policySnap.data()?.lowRatingThreshold || 2);

  const reviewRef = db.collection("parent_daily_reviews").doc(reviewId);
  const now = Date.now();
  let studentUid = "";
  let parentUid = "";
  let oldRating = 0;

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(reviewRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Daily satisfaction review not found.");
    }
    const data = snap.data() || {};
    studentUid = String(data.studentUid || "");
    parentUid = String(data.parentUid || "");
    oldRating = Number(data.starRating || 0);

    tx.update(reviewRef, {
      starRating: newStarRating,
      feedback: newFeedback,
      isLowRating: newStarRating <= lowRatingThreshold,
      isAdminCorrected: true,
      originalStarRating: data.originalStarRating ?? oldRating,
      originalFeedback: data.originalFeedback ?? String(data.feedback || ""),
      correctionReason,
      correctedByAdminUid: adminUid,
      correctedAtEpochMs: now,
      updatedAt: FieldValue.serverTimestamp(),
    });
  });

  await appendAccessAuditLog({
    action: "PARENT_REVIEW_ADMIN_CORRECTED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: studentUid,
    targetParentUid: parentUid,
    reason: `Corrected review ${reviewId} from ${oldRating}/5 to ${newStarRating}/5: ${correctionReason}`,
  });

  return { reviewId, starRating: newStarRating, isAdminCorrected: true };
});

/**
 * Admin acknowledges and records follow-up notes for a low-rated Parent Daily Satisfaction Review.
 */
export const adminAcknowledgeLowRating = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const reviewId = String(request.data?.reviewId || "").trim();
  const reviewNote = String(request.data?.reviewNote || "").trim().slice(0, 500);

  if (!reviewId || !reviewNote) {
    throw new HttpsError("invalid-argument", "reviewId and reviewNote are required.");
  }

  const reviewRef = db.collection("parent_daily_reviews").doc(reviewId);
  const snap = await reviewRef.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Daily satisfaction review not found.");
  }
  const data = snap.data() || {};
  const now = Date.now();

  await reviewRef.update({
    adminLowRatingReviewed: true,
    adminLowRatingReviewNote: reviewNote,
    adminReviewedByUid: adminUid,
    adminReviewedAtEpochMs: now,
    updatedAt: FieldValue.serverTimestamp(),
  });

  await appendAccessAuditLog({
    action: "ADMIN_LOW_RATING_REVIEWED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    targetStudentUid: String(data.studentUid || ""),
    targetParentUid: String(data.parentUid || ""),
    reason: `Reviewed low rating (${data.starRating}/5) for ${reviewId}: ${reviewNote}`,
  });

  return { reviewId, adminLowRatingReviewed: true };
});

/**
 * Admin updates configurable grace period (hours) and low-rating alert threshold.
 */
export const updateParentReviewPolicy = onCall(async (request) => {
  const adminUid = await assertCallerIsAdmin(request.auth);
  const gracePeriodHours = Number(request.data?.gracePeriodHours);
  const lowRatingThreshold = Number(request.data?.lowRatingThreshold);

  if (!Number.isInteger(gracePeriodHours) || gracePeriodHours < 1 || gracePeriodHours > 72) {
    throw new HttpsError("invalid-argument", "gracePeriodHours must be an integer between 1 and 72.");
  }
  if (!Number.isInteger(lowRatingThreshold) || lowRatingThreshold < 1 || lowRatingThreshold > 3) {
    throw new HttpsError("invalid-argument", "lowRatingThreshold must be an integer between 1 and 3.");
  }

  const now = Date.now();
  await db.collection("parent_review_settings").doc("default").set(
    {
      policyId: "default",
      gracePeriodHours,
      lowRatingThreshold,
      updatedByAdminUid: adminUid,
      updatedAtEpochMs: now,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await appendAccessAuditLog({
    action: "PARENT_REVIEW_POLICY_UPDATED",
    actorUid: adminUid,
    actorRole: "ADMIN",
    reason: `Updated grace period to ${gracePeriodHours}h and low-rating threshold to <=${lowRatingThreshold} stars.`,
  });

  return { gracePeriodHours, lowRatingThreshold };
});

