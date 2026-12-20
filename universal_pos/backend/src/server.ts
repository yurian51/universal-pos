import { applicationDefault, getApps, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import { Pool } from 'pg';
import { createApp } from './app';
import { FirestoreBusinessAuthorizationProvider } from './auth/businessAuthorization';
import { createFirebaseTokenVerifier } from './auth/firebaseAuthMiddleware';
import { loadEnvironment } from './config/environment';
import { logger } from './infrastructure/logging';
import { FimiPayClient } from './modules/fimipay/fimipay.client';
import { FimiPayService } from './modules/fimipay/fimipay.service';
import { FirestoreFimiPayStore, PostgresFimiPayStore, type FimiPayStore } from './modules/fimipay/fimipay.store';
import { UpesiSmsClient } from './modules/sms/providers/upesi/upesi.client';
import { SmsService } from './modules/sms/sms.service';
import { FirestoreSmsStore, PostgresSmsStore, SmsStore } from './modules/sms/sms.store';

async function main() {
  const env = loadEnvironment();
  const firebaseApp = getApps().length === 0
    ? initializeApp({
        credential: applicationDefault(),
        ...(env.firebaseProjectId ? { projectId: env.firebaseProjectId } : {}),
      })
    : getApps()[0];

  const firebaseAuth = getAuth(firebaseApp);
  const firestore = getFirestore(firebaseApp, env.firestoreDatabaseId);
  const authz = new FirestoreBusinessAuthorizationProvider(firestore);

  let pgPool: Pool | null = null;
  let store: SmsStore;
  let fimiPayStore: FimiPayStore;
  if (env.databaseUrl) {
    const isCloudSqlSocket = env.databaseUrl.includes('/cloudsql/');
    pgPool = new Pool({
      connectionString: env.databaseUrl,
      max: 10,
      idleTimeoutMillis: 30_000,
      connectionTimeoutMillis: 5_000,
      ...(env.isProduction && !isCloudSqlSocket ? { ssl: { rejectUnauthorized: true } } : {}),
    });
    store = new PostgresSmsStore(pgPool);
    fimiPayStore = new PostgresFimiPayStore(pgPool);
    logger.info('Initialized PostgreSQL SMS and FimiPay stores');
  } else {
    store = new FirestoreSmsStore(firestore);
    fimiPayStore = new FirestoreFimiPayStore(firestore);
    logger.info('Initialized Firestore SMS and FimiPay stores', { firestoreDatabaseId: env.firestoreDatabaseId });
  }

  const upesiClient = new UpesiSmsClient({
    baseUrl: env.upesiBaseUrl,
    timeoutMs: env.upesiTimeoutMs,
  });

  const fimiPayClient = new FimiPayClient({
    baseUrl: env.fimiPay.baseUrl,
    authHeaderStyle: env.fimiPay.authHeaderStyle,
    timeoutMs: env.fimiPay.requestTimeoutMs,
    paths: env.fimiPay.paths,
  });

  const smsService = new SmsService(env, store, upesiClient);
  const fimiPayService = new FimiPayService(env, fimiPayStore, fimiPayClient);

  const app = createApp({
    env,
    tokenVerifier: createFirebaseTokenVerifier(firebaseAuth),
    authz,
    smsService,
    fimiPayService,
    readyCheck: async () => {
      if (pgPool) {
        await pgPool.query('SELECT 1');
      } else {
        await firestore.collection('_health').limit(1).get();
      }
      return true;
    },
  });

  // Disabled by default in autoscaling Cloud Run; use Cloud Scheduler -> POST /internal/jobs/sms-retry.
  let retryTimer: NodeJS.Timeout | null = null;
  if (env.enableInProcessRetryWorker) {
    retryTimer = setInterval(() => {
      smsService.processRetryQueue().catch((err) => {
        logger.warn('Retry queue cycle error', { error: err instanceof Error ? err.message : String(err) });
      });
    }, 60_000);
    retryTimer.unref();
    logger.info('Started optional in-process SMS retry timer (single-instance dev mode)');
  }

  const server = app.listen(env.port, '0.0.0.0', () => {
    logger.info('Universal POS Cloud Run backend listening', {
      host: '0.0.0.0',
      port: env.port,
      nodeEnv: env.nodeEnv,
      databaseMode: pgPool ? 'postgresql' : 'firestore',
      inProcessRetryWorker: env.enableInProcessRetryWorker,
    });
  });

  // Tune HTTP timeouts for Google Cloud Run / external HTTPS load balancer keep-alive behavior.
  server.keepAliveTimeout = 65_000;
  server.headersTimeout = 66_000;
  server.requestTimeout = 30_000;

  let shuttingDown = false;
  const shutdown = async (signal: string) => {
    if (shuttingDown) return;
    shuttingDown = true;
    logger.info('Graceful shutdown initiated', { signal });
    if (retryTimer) {
      clearInterval(retryTimer);
    }

    const forceExit = setTimeout(() => {
      logger.error('Forced shutdown after timeout', { signal });
      process.exit(1);
    }, 10_000);
    forceExit.unref();

    await new Promise<void>((resolve) => {
      server.close(() => resolve());
    });
    if (pgPool) {
      await pgPool.end().catch(() => undefined);
    }
    clearTimeout(forceExit);
    logger.info('Graceful shutdown completed', { signal });
    process.exit(0);
  };

  process.on('SIGTERM', () => {
    void shutdown('SIGTERM');
  });
  process.on('SIGINT', () => {
    void shutdown('SIGINT');
  });
}

main().catch((err) => {
  logger.error('Fatal startup error', { error: err instanceof Error ? err.message : String(err) });
  process.exit(1);
});
