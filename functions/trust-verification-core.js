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

function normalizeKycSubmission(input, uid, todayEpochDay = Math.floor(Date.now() / 86400000)) {
  if (!input || typeof input !== "object" || Array.isArray(input)) throw new Error("KYC payload is invalid.");
  const businessId = typeof input.businessId === "string" ? input.businessId.trim() : "";
  const subjectUid = typeof input.subjectUid === "string" ? input.subjectUid.trim() : "";
  const fullLegalName = typeof input.fullLegalName === "string" ? input.fullLegalName.trim() : "";
  const dateOfBirthEpochDay = input.dateOfBirthEpochDay;
  const nationalityCode = typeof input.nationalityCode === "string" ? input.nationalityCode.trim().toUpperCase() : "";
  const phoneE164 = typeof input.phoneE164 === "string" ? input.phoneE164.trim() : "";
  const residentialAddress = typeof input.residentialAddress === "string" ? input.residentialAddress.trim() : "";
  const documentRefs = Array.isArray(input.documentRefs) ? input.documentRefs : [];

  if (!isSafeId(businessId)) throw new Error("A valid businessId is required.");
  if (!uid || subjectUid !== uid) throw new Error("KYC can only be submitted by the identity subject.");
  if (fullLegalName.length < 2 || fullLegalName.length > 160) throw new Error("A valid legal name is required.");
  if (!Number.isSafeInteger(dateOfBirthEpochDay) || dateOfBirthEpochDay > todayEpochDay + 1) {
    throw new Error("Date of birth is invalid.");
  }
  if (!/^[A-Z]{2}$/.test(nationalityCode)) throw new Error("Nationality code is invalid.");
  if (!/^\+[1-9][0-9]{7,14}$/.test(phoneE164)) throw new Error("Phone number must use E.164 format.");
  if (residentialAddress.length < 4 || residentialAddress.length > 300) {
    throw new Error("Residential address is invalid.");
  }
  const expectedPrefix = `users/${uid}/businesses/${businessId}/trust/kyc/${uid}/`;
  if (documentRefs.length < 1 || documentRefs.length > 5 ||
      documentRefs.some((path) => typeof path !== "string" ||
        !path.startsWith(expectedPrefix) || path.includes("..") || path.includes("://"))) {
    throw new Error("A private KYC document reference is required.");
  }

  return {
    businessId,
    subjectUid,
    fullLegalName,
    dateOfBirthEpochDay,
    nationalityCode,
    phoneE164,
    residentialAddress,
    documentRefs,
  };
}

function normalizeKybSubmission(input, uid) {
  if (!input || typeof input !== "object" || Array.isArray(input)) throw new Error("KYB payload is invalid.");
  const businessId = typeof input.businessId === "string" ? input.businessId.trim() : "";
  const legalName = typeof input.legalName === "string" ? input.legalName.trim() : "";
  const tradingName = typeof input.tradingName === "string" ? input.tradingName.trim() : "";
  const entityType = typeof input.entityType === "string" ? input.entityType.trim().toUpperCase() : "";
  const registrationNumber = typeof input.registrationNumber === "string" ? input.registrationNumber.trim() : "";
  const taxIdentificationNumber = typeof input.taxIdentificationNumber === "string" ? input.taxIdentificationNumber.trim() : "";
  const businessLicenceNumber = typeof input.businessLicenceNumber === "string" ? input.businessLicenceNumber.trim() : "";
  const countryCode = typeof input.countryCode === "string" ? input.countryCode.trim().toUpperCase() : "";
  const registeredAddress = typeof input.registeredAddress === "string" ? input.registeredAddress.trim() : "";
  const ownershipDisclosureComplete = input.ownershipDisclosureComplete === true;
  const owners = Array.isArray(input.owners) ? input.owners : [];
  const documentRefs = Array.isArray(input.documentRefs) ? input.documentRefs : [];

  if (!isSafeId(businessId)) throw new Error("A valid businessId is required.");
  if (legalName.length < 2 || legalName.length > 180) throw new Error("Business legal name is invalid.");
  if (tradingName.length > 180) throw new Error("Trading name is too long.");
  if (!["SOLE_PROPRIETORSHIP", "PARTNERSHIP", "LIMITED_COMPANY", "OTHER"].includes(entityType)) {
    throw new Error("Business entity type is invalid.");
  }
  if (entityType !== "SOLE_PROPRIETORSHIP" && !registrationNumber) {
    throw new Error("Business registration number is required for this entity type.");
  }
  if (taxIdentificationNumber.length > 100 || businessLicenceNumber.length > 100) {
    throw new Error("Business registration identifiers are invalid.");
  }
  if (!/^[A-Z]{2}$/.test(countryCode)) throw new Error("Business country code is invalid.");
  if (registeredAddress.length < 4 || registeredAddress.length > 300) {
    throw new Error("Registered business address is invalid.");
  }
  if (owners.length < 1 || owners.length > 20) throw new Error("At least one and no more than 20 owners must be disclosed.");

  const normalizedOwners = owners.map((owner) => {
    if (!owner || typeof owner !== "object" || Array.isArray(owner)) throw new Error("Owner record is invalid.");
    const ownerId = typeof owner.ownerId === "string" ? owner.ownerId.trim() : "";
    const fullName = typeof owner.fullLegalName === "string" ? owner.fullLegalName.trim() : "";
    const ownershipBasisPoints = owner.ownershipBasisPoints;
    if (!isSafeId(ownerId)) throw new Error("Owner reference is invalid.");
    if (fullName.length < 2 || fullName.length > 160) throw new Error("Owner legal name is invalid.");
    if (!Number.isInteger(ownershipBasisPoints) || ownershipBasisPoints < 0 || ownershipBasisPoints > 10000) {
      throw new Error("Owner ownership percentage is invalid.");
    }
    if (typeof owner.isBeneficialOwner !== "boolean") throw new Error("Beneficial owner declaration is required.");
    return { ownerId, fullLegalName: fullName, ownershipBasisPoints, isBeneficialOwner: owner.isBeneficialOwner };
  });

  const ownerIds = normalizedOwners.map((owner) => owner.ownerId);
  if (new Set(ownerIds).size !== ownerIds.length) throw new Error("Duplicate owner records are not allowed.");
  const totalOwnership = normalizedOwners.reduce((sum, owner) => sum + owner.ownershipBasisPoints, 0);
  if (totalOwnership > 10000) throw new Error("Disclosed ownership cannot exceed 100 percent.");
  if (!normalizedOwners.some((owner) => owner.isBeneficialOwner)) {
    throw new Error("At least one beneficial owner must be identified.");
  }
  if (ownershipDisclosureComplete && totalOwnership !== 10000) {
    throw new Error("Complete ownership disclosure must total 100 percent.");
  }

  const expectedPrefix = `users/${uid}/businesses/${businessId}/trust/kyb/`;
  if (!uid || documentRefs.length < 1 || documentRefs.length > 10 ||
      documentRefs.some((path) => typeof path !== "string" ||
        !path.startsWith(expectedPrefix) || path.includes("..") || path.includes("://"))) {
    throw new Error("At least one private KYB document reference is required.");
  }

  return {
    businessId,
    legalName,
    tradingName,
    entityType,
    registrationNumber,
    taxIdentificationNumber,
    businessLicenceNumber,
    countryCode,
    registeredAddress,
    owners: normalizedOwners,
    ownershipDisclosureComplete,
    documentRefs,
  };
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
  normalizeKycSubmission,
  normalizeKybSubmission,
  normalizeTrustCaseRequest,
  resolveTrustReviewTransition,
  normalizeEvidenceRequest,
  normalizeTrustDocumentAccessRequest,
};
