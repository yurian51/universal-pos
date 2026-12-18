export interface UpesiMeResponse {
  success: boolean;
  requestId: string;
  data: {
    id?: string;
    name?: string;
    email?: string;
    credits: number;
    sender_ids: string[];
    is_reseller?: boolean;
    status?: string;
  };
}

export interface UpesiBalanceResponse {
  success: boolean;
  requestId: string;
  data: {
    credits: number;
    currency?: string;
  };
}

export interface UpesiSenderIdItem {
  id?: string;
  sender_id: string;
  status: 'approved' | 'pending' | 'rejected' | string;
  sample_message?: string;
  rejection_reason?: string;
}

export interface UpesiSendRequest {
  to: string | string[];
  message: string;
  vars?: Record<string, string | number>;
  sender_id: string;
  reference: string;
  type?: 'transactional' | 'promotional';
}

export interface UpesiSendMessageResult {
  message_id: string;
  to: string;
  status: string;
  parts: number;
  credits: number;
}

export interface UpesiSendResponse {
  success: boolean;
  requestId: string;
  duplicate: boolean;
  statusCode: number;
  data: {
    batch_id: string;
    status: string;
    recipients: number;
    credits_deducted: number;
    balance: number;
    skipped: {
      invalid: string[];
      duplicates: string[];
      opted_out: string[];
    };
    messages: UpesiSendMessageResult[];
  };
}

export interface UpesiBulkRecipient {
  to: string;
  vars?: Record<string, string | number>;
}

export interface UpesiBulkPersonalizedMessage {
  to: string;
  message: string;
  reference?: string;
}

export interface UpesiBulkRequest {
  sender_id: string;
  reference: string;
  type?: 'transactional' | 'promotional';
  message?: string;
  recipients?: UpesiBulkRecipient[];
  messages?: UpesiBulkPersonalizedMessage[];
}

export interface UpesiBulkResponse {
  success: boolean;
  requestId: string;
  duplicate: boolean;
  statusCode: number;
  data: {
    batch_id?: string;
    status?: string;
    recipients?: number;
    credits_deducted?: number;
    balance?: number;
    results?: Array<{
      index: number;
      to: string;
      success: boolean;
      message_id?: string;
      status?: string;
      parts?: number;
      credits?: number;
      error?: { code?: string; message?: string };
    }>;
  };
}

export interface UpesiStatusItem {
  message_id: string;
  to?: string;
  reference?: string;
  status: string;
  parts?: number;
  credits?: number;
  sent_at?: string | null;
  delivered_at?: string | null;
  error_code?: string | null;
  error_message?: string | null;
}

export interface UpesiOtpSendRequest {
  to: string;
  brand: string;
  length?: number;
  expiry_minutes?: number;
}

export interface UpesiOtpSendResponse {
  success: boolean;
  requestId: string;
  data: {
    otp_id: string;
    message_id: string;
    expires_in: number;
  };
}

export interface UpesiOtpVerifyRequest {
  otp_id: string;
  code: string;
}

export interface UpesiOtpVerifyResponse {
  success: boolean;
  requestId: string;
  data: {
    verified: boolean;
    reason?: 'wrong_code' | 'expired' | 'too_many_attempts' | 'already_used' | string;
  };
}
