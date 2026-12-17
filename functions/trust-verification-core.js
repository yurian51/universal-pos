"use strict";

const CASE_TYPES = Object.freeze({
  KYC: "trust_kyc_cases",
  KYB: "trust_kyb_cases",
});

const REVIEW_ACTIONS = Object.freeze([
  "START_REVIEW",
  "REQUEST_INFORMATION",
  "APPROVE",
  "REJECT",
]);

const EVIDENCE_OUTCOMES = Object.freeze([
  "MATCHED",
  "NO_ISSUES",
  "VERIFIED",
  "NO_MATCH",
  "INVALID",
  "FRAUD_CONFIRMED",
  "UNAVAILABLE",
  "INCONCLUSIVE",
]);

const APPROVAL_OUTCOMES = new Set(["MATCHED", "NO_ISSUES", "VERIFIED"]);
const REJECTION_OUTCOMES = new Set(["NO_MATCH", "INVALID", "FRAUD_CONFIRMED"]);

const REASON_CODES = new Set([
  "APPROVED",
  "DOCUMENT_MISSING",
  "DOCUMENT_UNREADABLE",
  "DOCUMENT_INVALID",
  "IDENTITY_MISMATCH",
  "BUSINESS_NOT_FOUND",
  "OWNERSHIP_UNCLEAR",
  "OWNERSHIP_NOT_VERIFIED",
  "DUPLICATE_IDENTITY",
  "DATA_MISMATCH",
  "ADDITIONAL_INFORMATION_REQUIRED",
  "OTHER",
]);

const EVIDENCE_TYPES = new Set([
  "DOCUMENT_INSPECTION",
  "GOVERNMENT_LOOKUP",
  "BIOMETRIC_CHECK",
  "MANUAL_REVIEW",
  "DUPLICATE_CHECK",
]);

const SUMMARY_CODES = new Set([
  "IDENTITY_MATCHED",
  "DOCUMENT_VALID",
  "DOCUMENT_MISMATCH",
  "DOCUMENT_EXPIRED",
  "REGISTRATION_MATCHED",
  "REGISTRATION_NOT_FOUND",
  "BIOMETRIC_MATCHED",
  "BIOMETRIC_FAILED",
  "DUPLICATE_FOUND",
  "MANUAL_REVIEW_COMPLETE",
  "PROVIDER_UNAVAILABLE",
  "INSUFFICIENT_EVIDENCE",
]);

function isSafeId(value) {
  return typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
}

function normalizeCaseType(value) {
  const normalized = typeof value === "string" ? value.trim().toUpperCase() : "";
  if (!Object.prototype.hasOwnProperty.call(CASE_TYPES, normalized)) {
    throw new Error("caseType must be KYC or KYB.");
  }
  return normalized;
}

function normalizeTrustCaseRequest(input) {
  if (!input || typeof input !== "object" || Array.isArray(input)) {
    throw new Error("Request payload is invalid.");
  }
  const businessId = typeof input.businessId === "string" ? input.businessId.trim() : "";
  const caseId = typeof input.caseId === "string" ? input.caseId.trim() : "";
  const caseType = normalizeCaseType(input.caseType);
  const action = typeof input.action === "string" ? input.action.trim().toUpperCase() : "";
  const reasonCode = typeof input.reasonCode === "string" ? input.reasonCode.trim().toUpperCase() : "";
  const evidenceId = typeof input.evidenceId === "string" ? input.evidenceId.trim() : "";

  if (!isSafeId(businessId)) throw new Error("A valid businessId is required.");
  if (!isSafeId(caseId)) throw new Error("A valid verification caseId is required.");
  if (!REVIEW_ACTIONS.includes(action)) throw new Error("Unsupported review action.");
  if (reasonCode && !REASON_CODES.has(reasonCode)) throw new Error("Unsupported review reason code.");
  if (evidenceId && !isSafeId(evidenceId)) throw new Error("Invalid evidence reference.");

  const informationReasons = new Set([
    "DOCUMENT_MISSING", "DOCUMENT_UNREADABLE", "OWNERSHIP_UNCLEAR",
    "DATA_MISMATCH", "ADDITIONAL_INFORMATION_REQUIRED", "OTHER",
  ]);
  const rejectionReasons = new Set([
    "DOCUMENT_INVALID", "IDENTITY_MISMATCH", "BUSINESS_NOT_FOUND",
    "OWNERSHIP_NOT_VERIFIED", "DUPLICATE_IDENTITY", "DATA_MISMATCH", "OTHER",
  ]);
  if (action === "REQUEST_INFORMATION" && !informationReasons.has(reasonCode)) {
    throw new Error("A valid reason code is required when requesting more information.");
  }
  if (action === "REJECT" && !rejectionReasons.has(reasonCode)) {
    throw new Error("A valid reason code is required when rejecting a case.");
  }
  if (action === "APPROVE" && reasonCode && reasonCode !== "APPROVED") {
    throw new Error("Approval reason code must be APPROVED.");
  }
  if (action === "START_REVIEW" && reasonCode) {
    throw new Error("START_REVIEW does not accept a decision reason code.");
  }
  if ((action === "APPROVE" || action === "REJECT") && !evidenceId) {
    throw new Error("Recorded verification evidence is required for this decision.");
  }

  return { businessId, caseId, caseType, action, reasonCode, evidenceId };
}

function resolveTrustReviewTransition(currentStatus, action, evidenceOutcome = null) {
  if (action === "START_REVIEW" && currentStatus === "SUBMITTED") {
    return { nextStatus: "UNDER_REVIEW", action };
  }
  if (action === "REQUEST_INFORMATION" && currentStatus === "UNDER_REVIEW") {
    return { nextStatus: "REQUIRES_INFORMATION", action };
  }
  if (action === "APPROVE" && currentStatus === "UNDER_REVIEW") {
    if (!APPROVAL_OUTCOMES.has(evidenceOutcome)) {
      throw new Error("Approval requires positive recorded verification evidence.");
    }
    return { nextStatus: "VERIFIED", action };
  }
  if (action === "REJECT" && currentStatus === "UNDER_REVIEW") {
    if (!REJECTION_OUTCOMES.has(evidenceOutcome)) {
      throw new Error("Rejection requires a recorded mismatch or invalidity outcome.");
    }
    return { nextStatus: "REJECTED", action };
  }
  throw new Error("This verification status transition is not permitted.");
}

function normalizeTrustDocumentAccessRequest(input) {
  if (!input || typeof input !== "object" || Array.isArray(input)) {
    throw new Error("Document access payload is invalid.");
  }
  const businessId = typeof input.businessId === "string" ? input.businessId.trim() : "";
  const caseId = typeof input.caseId === "string" ? input.caseId.trim() : "";
  const caseType = normalizeCaseType(input.caseType);
  const documentPath = typeof input.documentPath === "string" ? input.documentPath.trim() : "";

  if (!isSafeId(businessId)) throw new Error("A valid businessId is required.");
  if (!isSafeId(caseId)) throw new Error("A valid verification caseId is required.");
  if (!documentPath || documentPath.length > 512 ||
      documentPath.includes("..") || documentPath.includes("://")) {
    throw new Error("Verification document reference is invalid.");
  }
  return { businessId, caseId, caseType, documentPath };
}

function normalizeEvidenceRequest(input) {
  if (!input || typeof input !== "object" || Array.isArray(input)) {
    throw new Error("Evidence payload is invalid.");
  }
  const businessId = typeof input.businessId === "string" ? input.businessId.trim() : "";
  const caseId = typeof input.caseId === "string" ? input.caseId.trim() : "";
  const caseType = normalizeCaseType(input.caseType);
  const evidenceType = typeof input.evidenceType === "string" ? input.evidenceType.trim().toUpperCase() : "";
  const outcome = typeof input.outcome === "string" ? input.outcome.trim().toUpperCase() : "";
  const summaryCode = typeof input.summaryCode === "string" ? input.summaryCode.trim().toUpperCase() : "";
  const externalReference = typeof input.externalReference === "string" ? input.externalReference.trim() : "";

  if (!isSafeId(businessId)) throw new Error("A valid businessId is required.");
  if (!isSafeId(caseId)) throw new Error("A valid verification caseId is required.");
  if (!EVIDENCE_TYPES.has(evidenceType)) throw new Error("Unsupported evidence type.");
  if (!EVIDENCE_OUTCOMES.includes(outcome)) throw new Error("Unsupported evidence outcome.");
  if (!SUMMARY_CODES.has(summaryCode)) throw new Error("Unsupported evidence summary code.");
  if (externalReference.length > 180 || externalReference.includes("://") ||
      (externalReference && !/^[A-Za-z0-9_:/.-]{1,180}$/.test(externalReference))) {
    throw new Error("External evidence reference is invalid.");
  }

  return { businessId, caseId, caseType, evidenceType, outcome, summaryCode, externalReference };
}

module.exports = {
  CASE_TYPES,
  APPROVAL_OUTCOMES,
  REJECTION_OUTCOMES,
  normalizeTrustCaseRequest,
  resolveTrustReviewTransition,
  normalizeEvidenceRequest,
  normalizeTrustDocumentAccessRequest,
};
