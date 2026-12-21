"use strict";

const TRUST_STATUSES = [
  "DOCUMENT_UPLOADED",
  "OCR_PROCESSED",
  "PENDING_VERIFICATION",
  "UNDER_REVIEW",
  "VERIFIED",
  "REJECTED",
  "EXPIRED",
  "REQUIRES_REVIEW"
];

const PROVIDER_KINDS = [
  "NIDA",
  "BRELA",
  "TRA",
  "IDENTITY_PROVIDER",
  "DOCUMENT_PROVIDER",
  "FACE_LIVENESS_PROVIDER"
];

const PROVIDER_MODES = [
  "MANUAL_VERIFICATION",
  "SANDBOX",
  "PRODUCTION"
];

const ROLE_DEFAULT_TRUST_PERMS = {
  ORGANIZATION_OWNER: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES", "TRUST_MANAGE_RISK",
    "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT", "TRUST_MANAGE_SETTINGS"
  ],
  BUSINESS_OWNER: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES", "TRUST_MANAGE_RISK",
    "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT", "TRUST_MANAGE_SETTINGS"
  ],
  SUPER_ADMIN: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES", "TRUST_MANAGE_RISK",
    "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT", "TRUST_MANAGE_SETTINGS"
  ],
  ADMIN: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES", "TRUST_MANAGE_RISK",
    "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT", "TRUST_MANAGE_SETTINGS"
  ],
  MANAGER: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES", "TRUST_MANAGE_RISK",
    "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT"
  ],
  BRANCH_MANAGER: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB", "TRUST_VIEW_DOCUMENTS"
  ],
  COMPLIANCE_OFFICER: [
    "TRUST_VIEW", "TRUST_REVIEW_CASES", "TRUST_APPROVE_CASES",
    "TRUST_MANAGE_RISK", "TRUST_VIEW_DOCUMENTS", "TRUST_EXPORT_AUDIT"
  ],
  VERIFICATION_AGENT: [
    "TRUST_VIEW", "TRUST_SUBMIT_KYC", "TRUST_SUBMIT_KYB",
    "TRUST_REVIEW_CASES", "TRUST_VIEW_DOCUMENTS"
  ],
  ACCOUNTANT: ["TRUST_VIEW", "TRUST_EXPORT_AUDIT"],
  FINANCE_MANAGER: ["TRUST_VIEW", "TRUST_EXPORT_AUDIT"],
  AUDITOR: ["TRUST_VIEW", "TRUST_EXPORT_AUDIT"],
  CUSTOMER_SUPPORT: ["TRUST_VIEW", "TRUST_SUBMIT_KYC"],
  CASHIER: ["TRUST_VIEW", "TRUST_SUBMIT_KYC"],
  SALESPERSON: ["TRUST_VIEW", "TRUST_SUBMIT_KYC"]
};

function resolveMemberTrustPermissions(business, member, uid) {
  if (!business || !uid) return new Set();
  if (business.ownerId === uid) {
    return new Set(ROLE_DEFAULT_TRUST_PERMS.BUSINESS_OWNER);
  }
  if (!member || member.isActive !== true) return new Set();
  const explicit = Array.isArray(member.permissions) ? member.permissions : [];
  const roleDefaults = ROLE_DEFAULT_TRUST_PERMS[String(member.role || "").toUpperCase()] || [];
  return new Set([...explicit, ...roleDefaults]);
}

function hasTrustPermission(business, member, uid, permission) {
  return resolveMemberTrustPermissions(business, member, uid).has(permission);
}

function validateReviewTransition({
  currentStatus,
  targetStatus,
  actorUid,
  submittedByUid,
  reason = "",
  verificationMethod = "MANUAL_REVIEW",
  isOfflineDraft = false,
  requireMakerChecker = true
}) {
  if (!TRUST_STATUSES.includes(currentStatus)) {
    return { allowed: false, code: "INVALID_CURRENT_STATUS", reason: `Unsupported current status: ${currentStatus}` };
  }
  if (!TRUST_STATUSES.includes(targetStatus)) {
    return { allowed: false, code: "INVALID_TARGET_STATUS", reason: `Unsupported target status: ${targetStatus}` };
  }
  if (isOfflineDraft && targetStatus === "VERIFIED") {
    return {
      allowed: false,
      code: "OFFLINE_CANNOT_VERIFY",
      reason: "Offline or unsynced drafts cannot be marked VERIFIED."
    };
  }
  if ((verificationMethod === "OCR_EXTRACTION" || verificationMethod === "SANDBOX") && targetStatus === "VERIFIED") {
    return {
      allowed: false,
      code: "METHOD_CANNOT_AUTO_VERIFY",
      reason: "OCR extraction and sandbox adapters never grant official VERIFIED status."
    };
  }
  if (currentStatus === targetStatus) {
    return { allowed: false, code: "NOOP_TRANSITION", reason: `Case is already in ${targetStatus}.` };
  }

  const allowedMap = {
    DOCUMENT_UPLOADED: ["OCR_PROCESSED", "PENDING_VERIFICATION", "UNDER_REVIEW", "REQUIRES_REVIEW", "REJECTED", "EXPIRED"],
    OCR_PROCESSED: ["PENDING_VERIFICATION", "UNDER_REVIEW", "REQUIRES_REVIEW", "REJECTED", "EXPIRED"],
    PENDING_VERIFICATION: ["UNDER_REVIEW", "REQUIRES_REVIEW", "VERIFIED", "REJECTED", "EXPIRED"],
    UNDER_REVIEW: ["VERIFIED", "REJECTED", "REQUIRES_REVIEW", "EXPIRED"],
    REQUIRES_REVIEW: ["UNDER_REVIEW", "VERIFIED", "REJECTED", "EXPIRED"],
    REJECTED: ["DOCUMENT_UPLOADED", "PENDING_VERIFICATION", "UNDER_REVIEW"],
    EXPIRED: ["DOCUMENT_UPLOADED", "PENDING_VERIFICATION", "UNDER_REVIEW"],
    VERIFIED: ["EXPIRED", "REQUIRES_REVIEW", "REJECTED"]
  };

  if (!(allowedMap[currentStatus] || []).includes(targetStatus)) {
    return {
      allowed: false,
      code: "ILLEGAL_STATE_TRANSITION",
      reason: `Cannot transition directly from ${currentStatus} to ${targetStatus}.`
    };
  }

  if (targetStatus === "VERIFIED" && requireMakerChecker && submittedByUid && actorUid === submittedByUid) {
    return {
      allowed: false,
      code: "MAKER_CHECKER_VIOLATION",
      reason: "Maker-Checker policy forbids approving your own submitted KYC/KYB case."
    };
  }

  if (targetStatus === "REJECTED" && String(reason || "").trim().length < 6) {
    return {
      allowed: false,
      code: "REJECTION_REASON_REQUIRED",
      reason: "A written rejection reason of at least 6 characters is required."
    };
  }

  return { allowed: true, code: "OK", reason: "Transition approved." };
}

function resolveProviderCheckOutcome({
  providerKind,
  providerMode = "MANUAL_VERIFICATION",
  endpointUrl = "",
  hasServerCredential = false,
  biometricConsentGranted = false
}) {
  if (!PROVIDER_KINDS.includes(providerKind)) {
    return {
      ok: false,
      outcome: "UNSUPPORTED_PROVIDER",
      grantsOfficialVerification: false,
      summary: `Unsupported provider kind: ${providerKind}`
    };
  }
  const mode = PROVIDER_MODES.includes(providerMode) ? providerMode : "MANUAL_VERIFICATION";

  if (providerKind === "FACE_LIVENESS_PROVIDER" && biometricConsentGranted !== true) {
    return {
      ok: false,
      outcome: "CONSENT_REQUIRED",
      modeUsed: mode,
      grantsOfficialVerification: false,
      summary: "Explicit biometric consent is required before running face/liveness checks."
    };
  }

  if (mode === "SANDBOX") {
    return {
      ok: true,
      outcome: "SANDBOX_SIMULATED",
      modeUsed: "SANDBOX",
      grantsOfficialVerification: false,
      summary: `Non-binding sandbox probe executed for ${providerKind}. Does not grant VERIFIED status.`
    };
  }

  if (mode === "MANUAL_VERIFICATION") {
    return {
      ok: true,
      outcome: "MANUAL_VERIFICATION_REQUIRED",
      modeUsed: "MANUAL_VERIFICATION",
      grantsOfficialVerification: false,
      summary: `${providerKind} queued for manual compliance review.`
    };
  }

  // PRODUCTION mode fails closed unless server environment credentials & endpoint exist.
  if (!endpointUrl || !hasServerCredential) {
    return {
      ok: true,
      outcome: "LIVE_BACKEND_REQUIRED",
      modeUsed: "PRODUCTION",
      grantsOfficialVerification: false,
      summary: `${providerKind} live gateway credentials are not provisioned on the server; failing closed to manual compliance review.`
    };
  }

  return {
    ok: true,
    outcome: "EXTERNAL_GATEWAY_QUEUED",
    modeUsed: "PRODUCTION",
    grantsOfficialVerification: false,
    summary: `${providerKind} live gateway configured and queued for asynchronous authoritative response.`
  };
}

function evaluateDataSubjectRequest({ requestType, caseStatus }) {
  const normalizedType = String(requestType || "").toUpperCase();
  const normalizedStatus = String(caseStatus || "").toUpperCase();

  if (normalizedType === "ERASURE_ANONYMIZATION" && normalizedStatus === "VERIFIED") {
    return {
      status: "RETAINED_AML_HOLD",
      legalBasis: "AML_STATUTORY_5YR",
      summary: "Erasure request logged; verification records retained under statutory 5-year AML retention hold."
    };
  }
  if (normalizedType === "CONSENT_WITHDRAWAL") {
    return {
      status: "COMPLETED",
      legalBasis: "PDPA_CONSENT",
      wipeBiometricMedia: true,
      summary: "Optional biometric consent withdrawn and associated selfie/liveness media marked for deletion."
    };
  }
  return {
    status: "COMPLETED",
    legalBasis: "PDPA_CONSENT",
    wipeBiometricMedia: false,
    summary: `PDPA request (${normalizedType || "ACCESS"}) logged and processed.`
  };
}

module.exports = {
  TRUST_STATUSES,
  PROVIDER_KINDS,
  PROVIDER_MODES,
  resolveMemberTrustPermissions,
  hasTrustPermission,
  validateReviewTransition,
  resolveProviderCheckOutcome,
  evaluateDataSubjectRequest
};
