"use strict";

const crypto = require("node:crypto");
const {
  CASE_TYPES,
  normalizeKycSubmission,
  normalizeKybSubmission,
  normalizeTrustCaseRequest,
  resolveTrustReviewTransition,
  normalizeEvidenceRequest,
  normalizeTrustDocumentAccessRequest,
} = require("./trust-verification-core");

function toHttpsError(HttpsError, code, error) {
  if (error instanceof HttpsError) return error;
  return new HttpsError(code, error?.message || "Universal Trust operation failed.");
}

function createTrustVerificationHandlers({ db, FieldValue, HttpsError, requireBusinessMember, storage }) {
  async function submitTrustKycCase(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to submit KYC verification.");

    let input;
    try {
      input = normalizeKycSubmission(request.data, uid);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }
    await requireBusinessMember(uid, input.businessId);

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES.KYC).doc(`kyc_${crypto.randomUUID()}`);
    const eventRef = businessRef.collection("trust_verification_events").doc();

    await db.runTransaction(async (transaction) => {
      const businessSnapshot = await transaction.get(businessRef);
      if (!businessSnapshot.exists) throw new HttpsError("not-found", "Business not found.");
      const ownerId = businessSnapshot.get("ownerId");
      if (!ownerId) throw new HttpsError("failed-precondition", "Business owner scope is missing.");

      transaction.create(caseRef, {
        ...input,
        ownerId,
        status: "SUBMITTED",
        submittedByUid: uid,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId: caseRef.id,
        caseType: "KYC",
        action: "CASE_SUBMITTED",
        previousStatus: "NONE",
        newStatus: "SUBMITTED",
        actorUid: uid,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { caseId: caseRef.id, status: "SUBMITTED" };
  }

  async function submitTrustKybCase(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to submit KYB verification.");

    let input;
    try {
      input = normalizeKybSubmission(request.data, uid);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }
    await requireBusinessMember(uid, input.businessId);

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES.KYB).doc(`kyb_${crypto.randomUUID()}`);
    const eventRef = businessRef.collection("trust_verification_events").doc();

    await db.runTransaction(async (transaction) => {
      const businessSnapshot = await transaction.get(businessRef);
      if (!businessSnapshot.exists) throw new HttpsError("not-found", "Business not found.");
      const ownerId = businessSnapshot.get("ownerId");
      if (ownerId !== uid) {
        throw new HttpsError("permission-denied", "Only the registered business owner may submit KYB verification.");
      }

      transaction.create(caseRef, {
        ...input,
        ownerId,
        status: "SUBMITTED",
        submittedByUid: uid,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId: caseRef.id,
        caseType: "KYB",
        action: "CASE_SUBMITTED",
        previousStatus: "NONE",
        newStatus: "SUBMITTED",
        actorUid: uid,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { caseId: caseRef.id, status: "SUBMITTED" };
  }

  async function resubmitTrustKycCase(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to resubmit KYC verification.");
    const caseId = typeof request.data?.caseId === "string" ? request.data.caseId.trim() : "";
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(caseId)) {
      throw new HttpsError("invalid-argument", "A valid KYC caseId is required.");
    }

    let input;
    try {
      input = normalizeKycSubmission(request.data, uid);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }
    await requireBusinessMember(uid, input.businessId);

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES.KYC).doc(caseId);
    const eventRef = businessRef.collection("trust_verification_events").doc();

    await db.runTransaction(async (transaction) => {
      const caseSnapshot = await transaction.get(caseRef);
      if (!caseSnapshot.exists) throw new HttpsError("not-found", "KYC case not found.");
      const existing = caseSnapshot.data() || {};
      if (existing.subjectUid !== uid || existing.businessId !== input.businessId) {
        throw new HttpsError("permission-denied", "KYC case does not belong to this identity.");
      }
      if (!["REQUIRES_INFORMATION", "EXPIRED"].includes(existing.status)) {
        throw new HttpsError("failed-precondition", "This KYC case is not eligible for resubmission.");
      }

      transaction.update(caseRef, {
        ...input,
        status: "SUBMITTED",
        submittedByUid: uid,
        reviewedByUid: FieldValue.delete(),
        reviewedAt: FieldValue.delete(),
        reviewReasonCode: FieldValue.delete(),
        reviewEvidenceId: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId,
        caseType: "KYC",
        action: "CASE_RESUBMITTED",
        previousStatus: existing.status,
        newStatus: "SUBMITTED",
        actorUid: uid,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { caseId, status: "SUBMITTED" };
  }

  async function resubmitTrustKybCase(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to resubmit KYB verification.");
    const caseId = typeof request.data?.caseId === "string" ? request.data.caseId.trim() : "";
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(caseId)) {
      throw new HttpsError("invalid-argument", "A valid KYB caseId is required.");
    }

    let input;
    try {
      input = normalizeKybSubmission(request.data, uid);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }
    await requireBusinessMember(uid, input.businessId);

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES.KYB).doc(caseId);
    const eventRef = businessRef.collection("trust_verification_events").doc();

    await db.runTransaction(async (transaction) => {
      const caseSnapshot = await transaction.get(caseRef);
      if (!caseSnapshot.exists) throw new HttpsError("not-found", "KYB case not found.");
      const existing = caseSnapshot.data() || {};
      if (existing.ownerId !== uid || existing.businessId !== input.businessId) {
        throw new HttpsError("permission-denied", "Only the registered owner may resubmit this KYB case.");
      }
      if (!["REQUIRES_INFORMATION", "EXPIRED"].includes(existing.status)) {
        throw new HttpsError("failed-precondition", "This KYB case is not eligible for resubmission.");
      }

      transaction.update(caseRef, {
        ...input,
        status: "SUBMITTED",
        submittedByUid: uid,
        reviewedByUid: FieldValue.delete(),
        reviewedAt: FieldValue.delete(),
        reviewReasonCode: FieldValue.delete(),
        reviewEvidenceId: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId,
        caseType: "KYB",
        action: "CASE_RESUBMITTED",
        previousStatus: existing.status,
        newStatus: "SUBMITTED",
        actorUid: uid,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { caseId, status: "SUBMITTED" };
  }

  async function recordTrustVerificationEvidence(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to record verification evidence.");

    let input;
    try {
      input = normalizeEvidenceRequest(request.data);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }

    await requireBusinessMember(uid, input.businessId, { settingsAccess: true });

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES[input.caseType]).doc(input.caseId);
    const evidenceRef = businessRef.collection("trust_verification_evidence").doc();
    const eventRef = businessRef.collection("trust_verification_events").doc();

    return db.runTransaction(async (transaction) => {
      const caseSnapshot = await transaction.get(caseRef);
      if (!caseSnapshot.exists) throw new HttpsError("not-found", "Verification case not found.");
      const caseData = caseSnapshot.data() || {};
      if (caseData.businessId !== input.businessId) {
        throw new HttpsError("permission-denied", "Verification case tenant scope mismatch.");
      }
      if (caseData.status !== "UNDER_REVIEW") {
        throw new HttpsError("failed-precondition", "Evidence can only be recorded while a case is under review.");
      }

      const evidence = {
        businessId: input.businessId,
        caseId: input.caseId,
        caseType: input.caseType,
        evidenceType: input.evidenceType,
        outcome: input.outcome,
        summaryCode: input.summaryCode,
        externalReference: input.externalReference,
        recordedByUid: uid,
        createdAt: FieldValue.serverTimestamp(),
      };
      transaction.create(evidenceRef, evidence);
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId: input.caseId,
        caseType: input.caseType,
        action: "EVIDENCE_RECORDED",
        actorUid: uid,
        evidenceId: evidenceRef.id,
        evidenceType: input.evidenceType,
        evidenceOutcome: input.outcome,
        summaryCode: input.summaryCode,
        createdAt: FieldValue.serverTimestamp(),
      });

      return { evidenceId: evidenceRef.id, recorded: true };
    });
  }

  async function reviewTrustVerificationCase(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to review verification cases.");

    let input;
    try {
      input = normalizeTrustCaseRequest(request.data);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }

    await requireBusinessMember(uid, input.businessId, { settingsAccess: true });

    const businessRef = db.collection("businesses").doc(input.businessId);
    const caseRef = businessRef.collection(CASE_TYPES[input.caseType]).doc(input.caseId);
    const evidenceRef = input.evidenceId
      ? businessRef.collection("trust_verification_evidence").doc(input.evidenceId)
      : null;
    const eventRef = businessRef.collection("trust_verification_events").doc();

    return db.runTransaction(async (transaction) => {
      const caseSnapshot = await transaction.get(caseRef);
      if (!caseSnapshot.exists) throw new HttpsError("not-found", "Verification case not found.");
      const caseData = caseSnapshot.data() || {};
      if (caseData.businessId !== input.businessId) {
        throw new HttpsError("permission-denied", "Verification case tenant scope mismatch.");
      }

      let evidenceOutcome = null;
      if (evidenceRef) {
        const evidenceSnapshot = await transaction.get(evidenceRef);
        if (!evidenceSnapshot.exists) {
          throw new HttpsError("failed-precondition", "The referenced verification evidence does not exist.");
        }
        const evidence = evidenceSnapshot.data() || {};
        if (evidence.businessId !== input.businessId ||
            evidence.caseId !== input.caseId ||
            evidence.caseType !== input.caseType) {
          throw new HttpsError("permission-denied", "Verification evidence belongs to another case.");
        }
        evidenceOutcome = evidence.outcome;
      }

      let transition;
      try {
        transition = resolveTrustReviewTransition(caseData.status, input.action, evidenceOutcome);
      } catch (error) {
        throw toHttpsError(HttpsError, "failed-precondition", error);
      }

      const now = FieldValue.serverTimestamp();
      transaction.update(caseRef, {
        status: transition.nextStatus,
        reviewedByUid: uid,
        reviewedAt: now,
        reviewReasonCode: input.reasonCode || "",
        reviewEvidenceId: input.evidenceId || "",
        updatedAt: now,
      });
      transaction.create(eventRef, {
        businessId: input.businessId,
        caseId: input.caseId,
        caseType: input.caseType,
        action: input.action,
        previousStatus: caseData.status,
        newStatus: transition.nextStatus,
        actorUid: uid,
        reasonCode: input.reasonCode || "",
        evidenceId: input.evidenceId || "",
        createdAt: now,
      });

      return { caseId: input.caseId, status: transition.nextStatus };
    });
  }

  async function getTrustDocumentAccess(request) {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to access verification documents.");

    let input;
    try {
      input = normalizeTrustDocumentAccessRequest(request.data);
    } catch (error) {
      throw toHttpsError(HttpsError, "invalid-argument", error);
    }

    const { businessId, caseId, caseType, documentPath } = input;
    await requireBusinessMember(uid, businessId, { settingsAccess: true });
    const businessRef = db.collection("businesses").doc(businessId);
    const caseRef = businessRef.collection(CASE_TYPES[caseType]).doc(caseId);
    const caseSnapshot = await caseRef.get();
    if (!caseSnapshot.exists) throw new HttpsError("not-found", "Verification case not found.");

    const caseData = caseSnapshot.data() || {};
    const expectedPrefix = caseType === "KYC"
      ? `users/${caseData.subjectUid}/businesses/${businessId}/trust/kyc/${caseData.subjectUid}/`
      : `users/${caseData.ownerId}/businesses/${businessId}/trust/kyb/`;
    const references = Array.isArray(caseData.documentRefs) ? caseData.documentRefs : [];
    if (caseData.businessId !== businessId ||
        !documentPath.startsWith(expectedPrefix) ||
        !references.includes(documentPath)) {
      throw new HttpsError("permission-denied", "This document is not attached to the requested verification case.");
    }

    const file = storage.bucket().file(documentPath);
    const [exists] = await file.exists();
    if (!exists) throw new HttpsError("not-found", "Verification document is unavailable.");

    const expiresAtMs = Date.now() + 5 * 60 * 1000;
    const [signedUrl] = await file.getSignedUrl({
      version: "v4",
      action: "read",
      expires: expiresAtMs,
    });
    const documentPathHash = crypto.createHash("sha256").update(documentPath).digest("hex");
    await businessRef.collection("trust_verification_events").add({
      businessId,
      caseId,
      caseType,
      action: "DOCUMENT_ACCESS_GRANTED",
      actorUid: uid,
      documentPathHash,
      expiresAt: new Date(expiresAtMs),
      createdAt: FieldValue.serverTimestamp(),
    });

    return { signedUrl, expiresAt: new Date(expiresAtMs).toISOString() };
  }

  return { submitTrustKycCase, submitTrustKybCase, resubmitTrustKycCase, resubmitTrustKybCase, recordTrustVerificationEvidence, reviewTrustVerificationCase, getTrustDocumentAccess };
}

module.exports = { createTrustVerificationHandlers };
