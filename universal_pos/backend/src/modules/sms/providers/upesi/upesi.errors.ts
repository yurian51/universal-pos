import { SmsDeliveryStatus } from '../../sms.types';

export type UpesiErrorCode =
  | 'missing_token'
  | 'invalid_token'
  | 'insufficient_credits'
  | 'permission_denied'
  | 'ip_not_allowed'
  | 'account_suspended'
  | 'reseller_suspended'
  | 'not_reseller'
  | 'not_found'
  | 'account_not_found'
  | 'sender_not_approved'
  | 'empty_message'
  | 'missing_template_variables'
  | 'missing_support_contact'
  | 'no_recipients'
  | 'nothing_to_send'
  | 'too_long'
  | 'too_many'
  | 'invalid_phone'
  | 'invalid_credits'
  | 'invalid_date'
  | 'documents_required'
  | 'rate_limited'
  | 'too_many_otps'
  | 'sending_paused'
  | 'server_error'
  | 'network_error'
  | 'timeout_error'
  | 'unknown_error';

const NON_RETRYABLE_CODES = new Set<string>([
  'missing_token',
  'invalid_token',
  'insufficient_credits',
  'permission_denied',
  'ip_not_allowed',
  'account_suspended',
  'reseller_suspended',
  'not_reseller',
  'not_found',
  'account_not_found',
  'sender_not_approved',
  'empty_message',
  'missing_template_variables',
  'missing_support_contact',
  'no_recipients',
  'nothing_to_send',
  'too_long',
  'too_many',
  'invalid_phone',
  'invalid_credits',
  'invalid_date',
  'documents_required',
]);

export class UpesiApiError extends Error {
  readonly httpStatus: number;
  readonly providerCode: string;
  readonly requestId: string;
  readonly retryable: boolean;
  readonly sendingPaused: boolean;
  readonly details: Record<string, unknown>;

  constructor(params: {
    httpStatus: number;
    providerCode: string;
    message: string;
    requestId?: string;
    details?: Record<string, unknown>;
  }) {
    super(params.message);
    this.name = 'UpesiApiError';
    this.httpStatus = params.httpStatus;
    this.providerCode = params.providerCode;
    this.requestId = params.requestId || '';
    this.details = params.details || {};
    this.sendingPaused = params.httpStatus === 503 && params.providerCode === 'sending_paused';
    this.retryable =
      this.sendingPaused ||
      params.httpStatus === 429 ||
      params.httpStatus >= 500 ||
      params.providerCode === 'rate_limited' ||
      params.providerCode === 'network_error' ||
      params.providerCode === 'timeout_error' ||
      (!NON_RETRYABLE_CODES.has(params.providerCode) && params.httpStatus === 0);
  }
}

export function mapUpesiProviderStatus(rawStatus: string | undefined | null): SmsDeliveryStatus {
  switch ((rawStatus || '').trim().toLowerCase()) {
    case 'queued':
      return 'QUEUED';
    case 'scheduled':
      return 'SCHEDULED';
    case 'submitted':
      return 'SUBMITTED';
    case 'sent':
      return 'SENT';
    case 'delivered':
      return 'DELIVERED';
    case 'failed':
      return 'FAILED';
    case 'rejected':
      return 'REJECTED';
    case 'expired':
      return 'EXPIRED';
    case 'dnd':
      return 'DND';
    case 'awaiting_approval':
      return 'AWAITING_APPROVAL';
    case 'unknown':
    default:
      return 'UNKNOWN';
  }
}

export function buildUserSafeProviderErrorMessage(err: UpesiApiError): string {
  switch (err.providerCode) {
    case 'missing_token':
    case 'invalid_token':
      return 'UPESI SMS API key is missing or invalid. Please reconnect in Settings -> SMS.';
    case 'insufficient_credits': {
      const needed = err.details.needed;
      const available = err.details.available;
      if (needed !== undefined && available !== undefined) {
        return `Insufficient UPESI SMS credits (needed ${needed}, available ${available}).`;
      }
      return 'Insufficient UPESI SMS credits. Top up your account before sending.';
    }
    case 'sender_not_approved':
      return 'Sender ID is not approved yet on UPESI SMS.';
    case 'too_long':
      return 'Message exceeds UPESI SMS maximum of 5 parts.';
    case 'invalid_phone':
      return 'Recipient phone number must be a valid Tanzanian number (255XXXXXXXXX).';
    case 'rate_limited':
    case 'too_many_otps':
      return 'Provider rate limit reached. Message will retry safely with backoff.';
    case 'sending_paused':
      return 'UPESI SMS sending is temporarily paused by provider. No credits charged; retrying automatically.';
    case 'account_suspended':
    case 'reseller_suspended':
      return 'UPESI SMS account is currently suspended.';
    default:
      return err.message || 'SMS provider request failed.';
  }
}
