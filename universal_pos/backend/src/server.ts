import { applicationDefault, getApps, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import { Pool } from 'pg';
import { createApp } from './app';
import { FirestoreBusinessAuthorizationProvider } from './auth/businessAuthorization';
import { createFirebaseTokenVerifier } from './auth/firebaseAuthMiddleware';
import { loadEnvironment } from './config/environment';
import { logger } from './infrastructure/logging';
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
  if (env.databaseUrl) {
    pgPool = new Pool({ connectionString: env.databaseUrl, max: 10 });
    store = new PostgresSmsStore(pgPool);
    logger.info('Initialized PostgreSQL SMS store');
  } else {
    store = new FirestoreSmsStore(firestore);
    logger.info('Initialized Firestore SMS store', { firestoreDatabaseId: env.firestoreDatabaseId });
  }

  const upesiClient = new UpesiSmsClient({
    baseUrl: env.upesiBaseUrl,
    timeoutMs: env.upesiTimeoutMs,
  });

  const smsService = new SmsService(env, store, upesiClient);

  const app = createApp({
    env,
    tokenVerifier: createFirebaseTokenVerifier(firebaseAuth),
    authz,
    smsService,
    readyCheck: async () => {
      if (pgPool) {
        await pgPool.query('SELECT 1');
      }
      return true;
    },
  });

  const retryTimer = setInterval(() => {
    smsService.processRetryQueue().catch((err) => {
      logger.warn('Retry queue cycle error', { error: err instanceof Error ? err.message : String(err) });
    });
  }, 60_000);
  retryTimer.unref();

  const server = app.listen(env.port, () => {
    logger.info('Universal POS SMS Cloud Run backend listening', {
      port: env.port,
      environment: env.upesiEnvironment,
    });
  });

  const shutdown = async () => {
    clearInterval(retryTimer);
    server.close();
    if (pgPool) {
      await pgPool.end().catch(() => undefined);
    }
    process.exit(0);
  };

  process.on('SIGTERM', shutdown);
  process.on('SIGINT', shutdown);
}

main().catch((err) => {
  logger.error('Fatal startup error', { error: err instanceof Error ? err.message : String(err) });
  process.exit(1);
});
