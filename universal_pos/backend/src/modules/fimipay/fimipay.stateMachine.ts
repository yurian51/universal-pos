import type { FimiPayTransactionStatus } from './fimipay.types';

const ALLOWED_TRANSITIONS: Record<FimiPayTransactionStatus, ReadonlySet<FimiPayTransactionStatus>> = {
  DRAFT: new Set(['PENDING_INITIATION', 'CANCELLED']),
  PENDING_INITIATION: new Set([
    'INITIATED',
    'AWAITING_CUSTOMER_ACTION',
    'PROCESSING',
    'FAILED',
    'CANCELLED',
    'EXPIRED',
    'REQUIRES_REVIEW',
  ]),
  INITIATED: new Set([
    'AWAITING_CUSTOMER_ACTION',
    'PROCESSING',
    'SUCCEEDED',
    'FAILED',
    'CANCELLED',
    'EXPIRED',
    'REQUIRES_REVIEW',
  ]),
  AWAITING_CUSTOMER_ACTION: new Set([
    'PROCESSING',
    'SUCCEEDED',
    'FAILED',
    'CANCELLED',
    'EXPIRED',
    'REQUIRES_REVIEW',
  ]),
  PROCESSING: new Set(['SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED', 'REQUIRES_REVIEW']),
  REQUIRES_REVIEW: new Set(['SUCCEEDED', 'FAILED', 'CANCELLED', 'PARTIALLY_REFUNDED', 'REFUNDED']),
  SUCCEEDED: new Set(['PARTIALLY_REFUNDED', 'REFUNDED']),
  PARTIALLY_REFUNDED: new Set(['PARTIALLY_REFUNDED', 'REFUNDED']),
  FAILED: new Set(),
  CANCELLED: new Set(),
  EXPIRED: new Set(),
  REFUNDED: new Set(),
};

export function canTransitionFimiPayStatus(
  from: FimiPayTransactionStatus,
  to: FimiPayTransactionStatus,
): boolean {
  if (from === to) return true;
  return ALLOWED_TRANSITIONS[from].has(to);
}

export function assertFimiPayTransition(
  from: FimiPayTransactionStatus,
  to: FimiPayTransactionStatus,
): void {
  if (!canTransitionFimiPayStatus(from, to)) {
    throw new Error(`Invalid FimiPay status transition: ${from} -> ${to}`);
  }
}

export function isTerminalFimiPayStatus(status: FimiPayTransactionStatus): boolean {
  return (
    status === 'FAILED' ||
    status === 'CANCELLED' ||
    status === 'EXPIRED' ||
    status === 'REFUNDED'
  );
}

export function mapProviderStatusToInternal(rawStatus: string | null | undefined): FimiPayTransactionStatus {
  const normalized = (rawStatus || '').trim().toLowerCase().replace(/[\s\-]+/g, '_');
  switch (normalized) {
    case 'initiated':
    case 'created':
    case 'accepted':
      return 'INITIATED';
    case 'awaiting_customer':
    case 'awaiting_action':
    case 'awaiting_payment':
    case 'awaiting_customer_action':
    case 'pending_confirmation':
      return 'AWAITING_CUSTOMER_ACTION';
    case 'pending':
    case 'processing':
    case 'in_progress':
    case 'queued':
      return 'PROCESSING';
    case 'succeeded':
    case 'success':
    case 'paid':
    case 'completed':
    case 'settled':
      return 'SUCCEEDED';
    case 'failed':
    case 'declined':
    case 'error':
    case 'rejected':
      return 'FAILED';
    case 'cancelled':
    case 'canceled':
    case 'aborted':
      return 'CANCELLED';
    case 'expired':
    case 'timeout':
    case 'timed_out':
      return 'EXPIRED';
    case 'partially_refunded':
    case 'partial_refund':
      return 'PARTIALLY_REFUNDED';
    case 'refunded':
    case 'reversed':
      return 'REFUNDED';
    default:
      // Unknown provider statuses never silently settle or fail — require human review.
      return 'REQUIRES_REVIEW';
  }
}

export function validatePositiveMinorAmount(amountMinor: number): void {
  if (!Number.isSafeInteger(amountMinor) || amountMinor <= 0) {
    throw new Error('Payment amount must be a positive integer in minor units.');
  }
}

export function validateRefundWithinRemaining(
  originalAmountMinor: number,
  alreadyRefundedMinor: number,
  requestedRefundMinor: number,
): void {
  validatePositiveMinorAmount(requestedRefundMinor);
  const remaining = originalAmountMinor - alreadyRefundedMinor;
  if (requestedRefundMinor > remaining) {
    throw new Error(`Refund amount (${requestedRefundMinor}) exceeds remaining refundable balance (${remaining}).`);
  }
}
