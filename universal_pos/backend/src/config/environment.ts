import crypto from 'node:crypto';

export type UpesiEnvironment = 'sandbox' | 'production';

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

  return {
    port,
    nodeEnv,
    isProduction,
    upesiBaseUrl,
    upesiApiKey: (process.env.UPESI_SMS_API_KEY || '').trim(),
    upesiEnvironment,
    upesiDefaultSender: (process.env.UPESI_SMS_DEFAULT_SENDER || '').trim(),
    upesiTimeoutMs: Math.max(2000, Number.parseInt(process.env.UPESI_SMS_TIMEOUT_MS || '15000', 10) || 15000),
    appEncryptionKey: resolveEncryptionKey(nodeEnv),
    databaseUrl: (process.env.DATABASE_URL || '').trim(),
    firestoreDatabaseId: (
      process.env.FIRESTORE_DATABASE_ID ||
      'ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605'
    ).trim(),
    firebaseProjectId: (process.env.FIREBASE_PROJECT_ID || process.env.GOOGLE_CLOUD_PROJECT || '').trim(),
    corsAllowedOrigins,
    smsRetryBaseMs: Math.max(500, Number.parseInt(process.env.SMS_RETRY_BASE_MS || '2000', 10) || 2000),
    smsMaxRetries: Math.max(1, Math.min(8, Number.parseInt(process.env.SMS_MAX_RETRIES || '4', 10) || 4)),
  };
}
