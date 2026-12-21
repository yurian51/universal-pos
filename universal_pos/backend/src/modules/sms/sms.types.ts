export type SmsCategory =
  | 'TRANSACTIONAL'
  | 'DEBT_REMINDER'
  | 'PAYMENT_CONFIRMATION'
  | 'INVOICE_NOTIFICATION'
  | 'SALES_RECEIPT'
  | 'LOW_STOCK_ALERT'
  | 'OTP'
  | 'SECURITY_ALERT'
  | 'INTERNAL_ALERT'
  | 'BULK'
  | 'TEST';

export type SmsDeliveryStatus =
  | 'LOCALLY_QUEUED'
  | 'AWAITING_RETRY'
  | 'SUBMITTED'
  | 'QUEUED'
  | 'SCHEDULED'
  | 'SENT'
  | 'DELIVERED'
  | 'FAILED'
  | 'REJECTED'
  | 'EXPIRED'
  | 'DND'
  | 'UNKNOWN'
  | 'AWAITING_APPROVAL';

export const FINAL_TERMINAL_SMS_STATUSES: ReadonlySet<SmsDeliveryStatus> = new Set([
  'DELIVERED',
  'FAILED',
  'REJECTED',
  'EXPIRED',
  'DND',
  'UNKNOWN',
]);

export type UpesiMessageType = 'transactional' | 'promotional';

export interface SmsPartsMetrics {
  encoding: 'GSM' | 'UNICODE';
  charCount: number;
  effectiveLength: number;
  parts: number;
  maxAllowedParts: number;
  maxCharsForCurrentEncoding: number;
  withinLimit: boolean;
}

export interface BusinessSmsConfigRecord {
  businessId: string;
  isConnected: boolean;
  usePlatformFallbackKey: boolean;
  encryptedApiKey?: {
    ciphertextB64: string;
    ivB64: string;
    authTagB64: string;
    keyVersion: number;
    maskedPreview: string;
  } | null;
  providerAccountId?: string;
  providerAccountName?: string;
  defaultSenderId: string;
  approvedSenderIds: string[];
  lowCreditAlertThreshold: number;
  quietHoursEnabled: boolean;
  quietStartHour: number;
  quietEndHour: number;
  lastKnownCredits: number | null;
  lastBalanceCheckedAtMs: number | null;
  sendingPausedUntilMs: number | null;
  sendingPausedReason: string;
  updatedByUid: string;
  updatedAtMs: number;
}

export interface SmsRecord {
  id: string;
  businessId: string;
  branchId: string;
  reference: string;
  providerMessageId: string;
  providerBatchId: string;
  recipientRaw: string;
  recipientNormalized: string;
  customerId: string;
  customerName: string;
  senderId: string;
  category: SmsCategory;
  messageType: UpesiMessageType;
  renderedBody: string;
  encoding: 'GSM' | 'UNICODE';
  partsCount: number;
  creditsUsed: number;
  status: SmsDeliveryStatus;
  errorCode: string;
  errorMessage: string;
  requestId: string;
  retryCount: number;
  nextAttemptAtMs: number;
  createdByUid: string;
  createdByName: string;
  sourceEntityType: string;
  sourceEntityId: string;
  duplicateReplay: boolean;
  createdAtMs: number;
  updatedAtMs: number;
  sentAtMs: number | null;
}

export interface SmsTemplateRecord {
  id: string;
  businessId: string;
  code: string;
  titleEn: string;
  titleSw: string;
  category: SmsCategory;
  bodyEn: string;
  bodySw: string;
  isSystemProtected: boolean;
  isActive: boolean;
  updatedByUid: string;
  updatedAtMs: number;
}

export interface OtpAuditRecord {
  otpId: string;
  businessId: string;
  recipientNormalized: string;
  purpose: string;
  providerMessageId: string;
  expiresAtMs: number;
  verified: boolean;
  createdByUid: string;
  createdAtMs: number;
}
