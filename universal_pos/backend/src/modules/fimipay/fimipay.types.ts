import type { EncryptedSecretEnvelope } from '../../infrastructure/cryptoVault';
import type { FimiPayEnvironment } from '../../config/environment';

export type FimiPayTransactionStatus =
  | 'DRAFT'
  | 'PENDING_INITIATION'
  | 'INITIATED'
  | 'AWAITING_CUSTOMER_ACTION'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'REQUIRES_REVIEW'
  | 'PARTIALLY_REFUNDED'
  | 'REFUNDED';

export type FimiPayChannel =
  | 'MPESA'
  | 'AIRTEL_MONEY'
  | 'MIXX_BY_YAS'
  | 'HALOPESA'
  | 'BANK_TRANSFER'
  | 'CARD'
  | 'HOSTED_CHECKOUT'
  | 'PAYMENT_LINK';

export type FimiPayPurpose = 'SALE_PAYMENT' | 'DEBT_REPAYMENT' | 'INVOICE_PAYMENT' | 'DEPOSIT';

export interface FimiPayCapabilityMatrix {
  mobileMoneyPushEnabled: boolean;
  hostedCheckoutEnabled: boolean;
  paymentLinksEnabled: boolean;
  bankTransferEnabled: boolean;
  cardEnabled: boolean;
  refundEnabled: boolean;
  payoutEnabled: boolean;
  settlementReportingEnabled: boolean;
}

export const DEFAULT_DISABLED_CAPABILITIES: FimiPayCapabilityMatrix = {
  mobileMoneyPushEnabled: false,
  hostedCheckoutEnabled: false,
  paymentLinksEnabled: false,
  bankTransferEnabled: false,
  cardEnabled: false,
  refundEnabled: false,
  payoutEnabled: false,
  settlementReportingEnabled: false,
};

export interface FimiPayTenantConfig {
  businessId: string;
  enabled: boolean;
  environment: FimiPayEnvironment;
  merchantDisplayName: string;
  defaultCurrency: string;
  publicId?: string;
  secretKeyEnvelope: EncryptedSecretEnvelope | null;
  webhookSecretEnvelope: EncryptedSecretEnvelope | null;
  capabilities: FimiPayCapabilityMatrix;
  updatedByUid: string;
  updatedAtIso: string;
  lastConnectionTestIso: string | null;
  lastConnectionTestOk: boolean | null;
}

export interface FimiPayTransactionRecord {
  id: string;
  businessId: string;
  branchId: string;
  idempotencyKey: string;
  internalReference: string;
  providerReference: string | null;
  purpose: FimiPayPurpose;
  saleId: string | null;
  customerId: string | null;
  invoiceId: string | null;
  channel: FimiPayChannel;
  amountMinor: number;
  feeMinor: number;
  currency: string;
  customerPhone: string | null;
  customerName: string | null;
  checkoutUrl: string | null;
  status: FimiPayTransactionStatus;
  rawProviderStatus: string | null;
  environment: FimiPayEnvironment;
  verifiedAtIso: string | null;
  failureReason: string | null;
  refundedMinor: number;
  createdByUid: string;
  correlationId: string;
  createdAtIso: string;
  updatedAtIso: string;
}

export interface FimiPayAttemptRecord {
  id: string;
  businessId: string;
  transactionId: string;
  action: 'INITIATE' | 'VERIFY_STATUS' | 'REFUND' | 'WEBHOOK_TRIGGER_VERIFY';
  requestId: string;
  httpStatus: number | null;
  outcome: 'ACCEPTED' | 'SUCCEEDED' | 'FAILED' | 'RETRYABLE_ERROR' | 'REJECTED';
  errorCode: string | null;
  errorMessage: string | null;
  createdAtIso: string;
}

export interface FimiPayWebhookEventRecord {
  id: string;
  businessId: string;
  providerEventId: string;
  providerReference: string | null;
  eventType: string;
  signatureValid: boolean;
  processedStatus: 'PROCESSED' | 'DUPLICATE_IGNORED' | 'REJECTED_SIGNATURE' | 'REJECTED_MISMATCH' | 'REQUIRES_REVIEW';
  payloadHash: string;
  receivedAtIso: string;
}

export interface FimiPayRefundRecord {
  id: string;
  businessId: string;
  transactionId: string;
  amountMinor: number;
  currency: string;
  reason: string;
  mode: 'API' | 'MANUAL_EVIDENCE';
  status: 'REQUESTED' | 'APPROVED' | 'COMPLETED' | 'REJECTED' | 'FAILED';
  evidenceReference: string | null;
  providerRefundReference: string | null;
  requestedByUid: string;
  approvedByUid: string | null;
  createdAtIso: string;
  updatedAtIso: string;
}

export interface FimiPaySettlementRecord {
  id: string;
  businessId: string;
  settlementReference: string;
  grossAmountMinor: number;
  feesMinor: number;
  netAmountMinor: number;
  currency: string;
  status: 'PENDING' | 'SETTLED' | 'DISPUTED';
  bankAccountHint: string | null;
  settledAtIso: string | null;
  recordedByUid: string;
  createdAtIso: string;
}

export interface FimiPayAuditLogRecord {
  id: string;
  businessId: string;
  actorUid: string;
  actorRole: string;
  action: string;
  entityType: 'CONFIG' | 'TRANSACTION' | 'WEBHOOK' | 'REFUND' | 'SETTLEMENT';
  entityId: string;
  summary: string;
  correlationId: string;
  createdAtIso: string;
}
