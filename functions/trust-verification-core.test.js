"use strict";

const assert = require("node:assert/strict");
const test = require("node:test");
const {
  normalizeTrustCaseRequest,
  resolveTrustReviewTransition,
  normalizeEvidenceRequest,
} = require("./trust-verification-core");

test("KYC and KYB review request accepts supported case types and actions", () => {
  assert.deepEqual(
    normalizeTrustCaseRequest({
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "kyc",
      action: "start_review",
    }),
    {
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "KYC",
      action: "START_REVIEW",
      reasonCode: "",
      evidenceId: "",
    }
  );
});

test("review request rejects unknown types, unsafe identifiers and missing reason codes", () => {
  assert.throws(() => normalizeTrustCaseRequest({
    businessId: "../other",
    caseId: "kyc_1",
    caseType: "KYC",
    action: "START_REVIEW",
  }), /businessId/);

  assert.throws(() => normalizeTrustCaseRequest({
    businessId: "biz_1",
    caseId: "kyc_1",
    caseType: "KYC",
    action: "REQUEST_INFORMATION",
  }), /reason code/);

  assert.throws(() => normalizeTrustCaseRequest({
    businessId: "biz_1",
    caseId: "kyc_1",
    caseType: "KYC",
    action: "REJECT",
    reasonCode: "IDENTITY_MISMATCH",
  }), /evidence/);
});

test("only a submitted case can enter manual review", () => {
  assert.deepEqual(
    resolveTrustReviewTransition("SUBMITTED", "START_REVIEW"),
    { nextStatus: "UNDER_REVIEW", action: "START_REVIEW" }
  );
  assert.throws(
    () => resolveTrustReviewTransition("DRAFT", "START_REVIEW"),
    /transition is not permitted/
  );
});

test("approval requires positive recorded evidence", () => {
  assert.deepEqual(
    resolveTrustReviewTransition("UNDER_REVIEW", "APPROVE", "MATCHED"),
    { nextStatus: "VERIFIED", action: "APPROVE" }
  );
  assert.throws(
    () => resolveTrustReviewTransition("UNDER_REVIEW", "APPROVE", "UNAVAILABLE"),
    /positive recorded/
  );
});

test("rejection requires a recorded mismatch or invalidity outcome", () => {
  assert.deepEqual(
    resolveTrustReviewTransition("UNDER_REVIEW", "REJECT", "NO_MATCH"),
    { nextStatus: "REJECTED", action: "REJECT" }
  );
  assert.throws(
    () => resolveTrustReviewTransition("UNDER_REVIEW", "REJECT", "MATCHED"),
    /mismatch or invalidity/
  );
});

test("verified and rejected cases cannot be silently reopened", () => {
  assert.throws(
    () => resolveTrustReviewTransition("VERIFIED", "START_REVIEW"),
    /transition is not permitted/
  );
  assert.throws(
    () => resolveTrustReviewTransition("REJECTED", "APPROVE", "MATCHED"),
    /transition is not permitted/
  );
});

test("evidence payload accepts only enumerated evidence types and outcomes", () => {
  assert.deepEqual(
    normalizeEvidenceRequest({
      businessId: "biz_1",
      caseId: "kyb_1",
      caseType: "KYB",
      evidenceType: "GOVERNMENT_LOOKUP",
      outcome: "MATCHED",
      summaryCode: "REGISTRATION_MATCHED",
      externalReference: "BRELA:lookup_123",
    }),
    {
      businessId: "biz_1",
      caseId: "kyb_1",
      caseType: "KYB",
      evidenceType: "GOVERNMENT_LOOKUP",
      outcome: "MATCHED",
      summaryCode: "REGISTRATION_MATCHED",
      externalReference: "BRELA:lookup_123",
    }
  );

  assert.throws(() => normalizeEvidenceRequest({
    businessId: "biz_1",
    caseId: "kyb_1",
    caseType: "KYB",
    evidenceType: "MADE_UP",
    outcome: "MATCHED",
    summaryCode: "REGISTRATION_MATCHED",
  }), /evidence type/);
});


test("document access requests reject public URLs and traversal paths", () => {
  const { normalizeTrustDocumentAccessRequest } = require("./trust-verification-core");
  assert.deepEqual(
    normalizeTrustDocumentAccessRequest({
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "KYC",
      documentPath: "users/user_1/businesses/biz_1/trust/kyc/user_1/id.jpg",
    }),
    {
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "KYC",
      documentPath: "users/user_1/businesses/biz_1/trust/kyc/user_1/id.jpg",
    }
  );
  assert.throws(() => normalizeTrustDocumentAccessRequest({
    businessId: "biz_1",
    caseId: "kyc_1",
    caseType: "KYC",
    documentPath: "https://example.com/id.jpg",
  }), /document reference/);
  assert.throws(() => normalizeTrustDocumentAccessRequest({
    businessId: "biz_1",
    caseId: "kyc_1",
    caseType: "KYC",
    documentPath: "users/user_1/../../private.pdf",
  }), /document reference/);
});
