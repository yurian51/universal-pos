import crypto from 'node:crypto';

export type UpesiEnvironment = 'sandbox' | 'production';

export type FimiPayEnvironment = 'sandbox' | 'production';
export type FimiPayAuthHeaderStyle = 'bearer' | 'x-api-key';

export interface FimiPayEndpointPaths {
  createPayment: string;
  hostedCheckout: string;
  paymentStatus: string;
  paymentLink: string;
  refund: string;
  payout: string;
  payoutStatus: string;
  settlements: string;
}

export interface FimiPayEnvironmentConfig {
  baseUrl: string;
  environment: FimiPayEnvironment;
  publicId: string;
  secretKey: string;
  webhookSecret: string;
  encryptionMasterSecret: string;
  authHeaderStyle: FimiPayAuthHeaderStyle;
  webhookSignatureHeader: string;
  webhookTimestampHeader: string;
  webhookToleranceSeconds: number;
  requestTimeoutMs: number;
  paths: FimiPayEndpointPaths;
}

export interface AppEnvironment {
  port: number;
  nodeEnv: string;
  isProduction: boolean;
  upesiBaseUrl: string;
  upesiApiKey: string;
  upesiEnvironment: UpesiEnvironment;
  upesiDefaultSender: string;
  upesiTimeoutMs: number;
  appEncryptionKey: string;
  databaseUrl: string;
  firestoreDatabaseId: string;
  firebaseProjectId: string;
  corsAllowedOrigins: string[];
  smsRetryBaseMs: number;
  smsMaxRetries: number;
  enableInProcessRetryWorker: boolean;
  internalJobSecret: string;
  trustProxyHops: number;
  fimiPay: FimiPayEnvironmentConfig;
}

let ephemeralDevEncryptionKey: string | null = null;

function resolveEncryptionKey(nodeEnv: string): string {
  const configured = (process.env.APP_ENCRYPTION_KEY || '').trim();
  if (configured.length >= 16) {
    return configured;
  }
  if (nodeEnv === 'production') {
    throw new Error('APP_ENCRYPTION_KEY must be configured (>= 16 chars) in production.');
  }
  if (!ephemeralDevEncryptionKey) {
    ephemeralDevEncryptionKey = crypto.randomBytes(32).toString('hex');
  }
  return ephemeralDevEncryptionKey;
}

export function validateUpesiBaseUrl(rawUrl: string, allowHttpLocalhost = false): string {
  const trimmed = (rawUrl || '').trim().replace(/\/+$/, '');
  const parsed = new URL(trimmed);
  const host = parsed.hostname.toLowerCase();
  if (allowHttpLocalhost && parsed.protocol === 'http:' && (host === '127.0.0.1' || host === 'localhost')) {
    return parsed.origin + parsed.pathname.replace(/\/+$/, '');
  }
  if (parsed.protocol !== 'https:') {
    throw new Error(`UPESI_SMS_BASE_URL must use HTTPS: ${parsed.protocol}`);
  }
  const allowedHosts = new Set(['upesisms.com', 'www.upesisms.com', 'api.upesisms.com']);
  if (!allowHttpLocalhost && !allowedHosts.has(host)) {
    throw new Error(`Untrusted UPESI_SMS_BASE_URL host: ${host}`);
  }
  return parsed.origin + parsed.pathname.replace(/\/+$/, '');
}

export function validateFimiPayBaseUrl(rawUrl: string, allowHttpLocalhost = false): string {
  const trimmed = (rawUrl || '').trim().replace(/\/+$/, '');
  const parsed = new URL(trimmed);
  const host = parsed.hostname.toLowerCase();
  if (allowHttpLocalhost && parsed.protocol === 'http:' && (host === '127.0.0.1' || host === 'localhost')) {
    return parsed.origin + parsed.pathname.replace(/\/+$/, '');
  }
  if (parsed.protocol !== 'https:') {
    throw new Error(`FIMIPAY_BASE_URL must use HTTPS: ${parsed.protocol}`);
  }
  const allowedHosts = new Set(['fimipay.com', 'www.fimipay.com', 'api.fimipay.com']);
  if (!allowHttpLocalhost && !allowedHosts.has(host)) {
    throw new Error(`Untrusted FIMIPAY_BASE_URL host: ${host}`);
  }
  return parsed.origin + parsed.pathname.replace(/\/+$/, '');
}

function normalizePath(raw: string | undefined, fallback: string): string {
  const clean = (raw || fallback).trim();
  return clean.startsWith('/') ? clean : `/${clean}`;
}

export function loadEnvironment(): AppEnvironment {
  const nodeEnv = (process.env.NODE_ENV || 'development').trim();
  const isProduction = nodeEnv === 'production';
  const port = Number.parseInt(process.env.PORT || '8080', 10);
  if (!Number.isFinite(port) || port < 1 || port > 65535) {
    throw new Error(`Invalid PORT: ${process.env.PORT}`);
  }

  const rawEnv = (process.env.UPESI_SMS_ENVIRONMENT || (isProduction ? 'production' : 'sandbox')).trim().toLowerCase();
  const upesiEnvironment: UpesiEnvironment = rawEnv === 'production' ? 'production' : 'sandbox';
  const upesiBaseUrl = validateUpesiBaseUrl(
    process.env.UPESI_SMS_BASE_URL || 'https://upesisms.com',
    !isProduction,
  );
  const corsRaw = (process.env.CORS_ALLOWED_ORIGINS || '').trim();
  const corsAllowedOrigins = corsRaw
    ? corsRaw.split(',').map((s) => s.trim()).filter(Boolean)
    : [];

  const appEncryptionKey = resolveEncryptionKey(nodeEnv);
  const rawFimiEnv = (process.env.FIMIPAY_ENVIRONMENT || (isProduction ? 'production' : 'sandbox')).trim().toLowerCase();
  const fimiEnvironment: FimiPayEnvironment = rawFimiEnv === 'production' ? 'production' : 'sandbox';
  const rawAuthStyle = (process.env.FIMIPAY_AUTH_HEADER_STYLE || 'bearer').trim().toLowerCase();
  const authHeaderStyle: FimiPayAuthHeaderStyle = rawAuthStyle === 'x-api-key' ? 'x-api-key' : 'bearer';
  const fimiBaseUrl = validateFimiPayBaseUrl(
    process.env.FIMIPAY_BASE_URL || 'https://fimipay.com/api/v1',
    !isProduction,
  );
  const fimiEncryptionMaster = (process.env.FIMIPAY_ENCRYPTION_MASTER_SECRET || '').trim();
  const smsMaxRetriesRaw = Number.parseInt(process.env.SMS_MAX_RETRIES ?? '2', 10);
  const smsMaxRetries = Number.isFinite(smsMaxRetriesRaw)
    ? Math.max(0, Math.min(2, smsMaxRetriesRaw))
    : 2;

  return {
    port,
    nodeEnv,
    isProduction,
    upesiBaseUrl,
    upesiApiKey: (process.env.UPESI_SMS_API_KEY || '').trim(),
    upesiEnvironment,
    upesiDefaultSender: (process.env.UPESI_SMS_DEFAULT_SENDER || '').trim(),
    upesiTimeoutMs: Math.max(2000, Number.parseInt(process.env.UPESI_SMS_TIMEOUT_MS || '15000', 10) || 15000),
    appEncryptionKey,
    databaseUrl: (process.env.DATABASE_URL || '').trim(),
    firestoreDatabaseId: (
      process.env.FIRESTORE_DATABASE_ID ||
      'ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605'
    ).trim(),
    firebaseProjectId: (process.env.FIREBASE_PROJECT_ID || process.env.GOOGLE_CLOUD_PROJECT || '').trim(),
    corsAllowedOrigins,
    smsRetryBaseMs: Math.max(500, Number.parseInt(process.env.SMS_RETRY_BASE_MS || '2000', 10) || 2000),
    smsMaxRetries,
    enableInProcessRetryWorker: (process.env.ENABLE_IN_PROCESS_RETRY_WORKER || (isProduction ? 'false' : 'false')).trim().toLowerCase() === 'true',
    internalJobSecret: (process.env.INTERNAL_JOB_SECRET || '').trim(),
    trustProxyHops: Math.max(0, Number.parseInt(process.env.TRUST_PROXY_HOPS || (isProduction ? '1' : '0'), 10) || 0),
    fimiPay: {
      baseUrl: fimiBaseUrl,
      environment: fimiEnvironment,
      publicId: (process.env.FIMIPAY_PUBLIC_ID || '').trim(),
      secretKey: (process.env.FIMIPAY_SECRET_KEY || '').trim(),
      webhookSecret: (process.env.FIMIPAY_WEBHOOK_SECRET || '').trim(),
      encryptionMasterSecret: fimiEncryptionMaster.length >= 16 ? fimiEncryptionMaster : appEncryptionKey,
      authHeaderStyle,
      webhookSignatureHeader: (process.env.FIMIPAY_WEBHOOK_SIGNATURE_HEADER || 'x-fimipay-signature').trim().toLowerCase(),
      webhookTimestampHeader: (process.env.FIMIPAY_WEBHOOK_TIMESTAMP_HEADER || 'x-fimipay-timestamp').trim().toLowerCase(),
      webhookToleranceSeconds: Math.max(30, Number.parseInt(process.env.FIMIPAY_WEBHOOK_TOLERANCE_SECONDS || '300', 10) || 300),
      requestTimeoutMs: Math.max(2000, Number.parseInt(process.env.FIMIPAY_REQUEST_TIMEOUT_MS || '15000', 10) || 15000),
      paths: {
        createPayment: normalizePath(process.env.FIMIPAY_PATH_CREATE_PAYMENT, '/payments'),
        hostedCheckout: normalizePath(process.env.FIMIPAY_PATH_HOSTED_CHECKOUT, '/checkout/sessions'),
        paymentStatus: normalizePath(process.env.FIMIPAY_PATH_PAYMENT_STATUS, '/payments/{reference}'),
        paymentLink: normalizePath(process.env.FIMIPAY_PATH_PAYMENT_LINK, '/payment-links'),
        refund: normalizePath(process.env.FIMIPAY_PATH_REFUND, '/payments/{reference}/refunds'),
        payout: normalizePath(process.env.FIMIPAY_PATH_PAYOUT, '/payouts'),
        payoutStatus: normalizePath(process.env.FIMIPAY_PATH_PAYOUT_STATUS, '/payouts/{reference}'),
        settlements: normalizePath(process.env.FIMIPAY_PATH_SETTLEMENTS, '/settlements'),
      },
    },
  };
}
