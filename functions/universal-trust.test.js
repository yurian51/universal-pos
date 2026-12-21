"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  hasTrustPermission,
  validateReviewTransition,
  resolveProviderCheckOutcome,
  evaluateDataSubjectRequest
} = require("./universal-trust-core");

test("RBAC isolates Cashier from approving cases while Compliance Officer can review and approve", () => {
  const business = { ownerId: "owner_1", memberUids: ["owner_1", "cashier_1", "compliance_1", "agent_1"] };
  const cashier = { isActive: true, role: "CASHIER", permissions: [] };
  const agent = { isActive: true, role: "VERIFICATION_AGENT", permissions: [] };
  const officer = { isActive: true, role: "COMPLIANCE_OFFICER", permissions: [] };

  assert.equal(hasTrustPermission(business, cashier, "cashier_1", "TRUST_SUBMIT_KYC"), true);
  assert.equal(hasTrustPermission(business, cashier, "cashier_1", "TRUST_APPROVE_CASES"), false);
  assert.equal(hasTrustPermission(business, agent, "agent_1", "TRUST_REVIEW_CASES"), true);
  assert.equal(hasTrustPermission(business, agent, "agent_1", "TRUST_APPROVE_CASES"), false);
  assert.equal(hasTrustPermission(business, officer, "compliance_1", "TRUST_APPROVE_CASES"), true);
  assert.equal(hasTrustPermission(business, officer, "compliance_1", "TRUST_MANAGE_RISK"), true);
  const legacySuperAdmin = { isActive: true, role: "SUPER_ADMIN", permissions: [] };
  assert.equal(hasTrustPermission(business, legacySuperAdmin, "legacy_1", "TRUST_VIEW"), false);
  assert.equal(hasTrustPermission(business, legacySuperAdmin, "legacy_1", "TRUST_APPROVE_CASES"), false);
});

test("Maker-Checker forbids submitter from approving their own KYC/KYB case", () => {
  const denied = validateReviewTransition({
    currentStatus: "UNDER_REVIEW",
    targetStatus: "VERIFIED",
    actorUid: "user_a",
    submittedByUid: "user_a",
    reason: "Self approval attempt",
    requireMakerChecker: true
  });
  assert.equal(denied.allowed, false);
  assert.equal(denied.code, "MAKER_CHECKER_VIOLATION");

  const allowed = validateReviewTransition({
    currentStatus: "UNDER_REVIEW",
    targetStatus: "VERIFIED",
    actorUid: "officer_b",
    submittedByUid: "user_a",
    reason: "Independent check passed",
    requireMakerChecker: true
  });
  assert.equal(allowed.allowed, true);
});

test("OCR, Sandbox, and offline drafts NEVER grant VERIFIED status", () => {
  assert.equal(
    validateReviewTransition({
      currentStatus: "PENDING_VERIFICATION",
      targetStatus: "VERIFIED",
      actorUid: "officer_b",
      submittedByUid: "user_a",
      isOfflineDraft: true
    }).code,
    "OFFLINE_CANNOT_VERIFY"
  );
  assert.equal(
    validateReviewTransition({
      currentStatus: "OCR_PROCESSED",
      targetStatus: "VERIFIED",
      actorUid: "officer_b",
      submittedByUid: "user_a",
      verificationMethod: "OCR_EXTRACTION"
    }).code,
    "METHOD_CANNOT_AUTO_VERIFY"
  );
  assert.equal(
    validateReviewTransition({
      currentStatus: "UNDER_REVIEW",
      targetStatus: "VERIFIED",
      actorUid: "officer_b",
      submittedByUid: "user_a",
      verificationMethod: "SANDBOX"
    }).code,
    "METHOD_CANNOT_AUTO_VERIFY"
  );
});

test("Rejection requires a written reason of at least 6 characters", () => {
  const missing = validateReviewTransition({
    currentStatus: "UNDER_REVIEW",
    targetStatus: "REJECTED",
    actorUid: "officer_b",
    submittedByUid: "user_a",
    reason: "bad"
  });
  assert.equal(missing.allowed, false);
  assert.equal(missing.code, "REJECTION_REASON_REQUIRED");
});

test("Provider checks fail closed in PRODUCTION without server credentials and enforce biometric consent", () => {
  const nidaProd = resolveProviderCheckOutcome({
    providerKind: "NIDA",
    providerMode: "PRODUCTION",
    endpointUrl: "",
    hasServerCredential: false
  });
  assert.equal(nidaProd.outcome, "LIVE_BACKEND_REQUIRED");
  assert.equal(nidaProd.grantsOfficialVerification, false);

  const livenessNoConsent = resolveProviderCheckOutcome({
    providerKind: "FACE_LIVENESS_PROVIDER",
    providerMode: "MANUAL_VERIFICATION",
    biometricConsentGranted: false
  });
  assert.equal(livenessNoConsent.ok, false);
  assert.equal(livenessNoConsent.outcome, "CONSENT_REQUIRED");

  const sandbox = resolveProviderCheckOutcome({
    providerKind: "BRELA",
    providerMode: "SANDBOX"
  });
  assert.equal(sandbox.outcome, "SANDBOX_SIMULATED");
  assert.equal(sandbox.grantsOfficialVerification, false);
});

test("PDPA DSR erasure enforces 5-year AML statutory retention hold on VERIFIED cases", () => {
  const verifiedHold = evaluateDataSubjectRequest({
    requestType: "ERASURE_ANONYMIZATION",
    caseStatus: "VERIFIED"
  });
  assert.equal(verifiedHold.status, "RETAINED_AML_HOLD");
  assert.equal(verifiedHold.legalBasis, "AML_STATUTORY_5YR");

  const withdrawn = evaluateDataSubjectRequest({
    requestType: "CONSENT_WITHDRAWAL",
    caseStatus: "VERIFIED"
  });
  assert.equal(withdrawn.status, "COMPLETED");
  assert.equal(withdrawn.wipeBiometricMedia, true);
});
