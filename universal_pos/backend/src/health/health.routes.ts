import { Router } from 'express';
import type { AppEnvironment } from '../config/environment';

export function createHealthRouter(env: AppEnvironment, isReadyCheck: () => Promise<boolean> = async () => true): Router {
  const router = Router();

  const sendLive = (_req: unknown, res: { status: (code: number) => { json: (body: unknown) => void } }) => {
    res.status(200).json({
      status: 'ok',
      service: 'universal-pos-backend',
      environment: env.nodeEnv,
      timestamp: new Date().toISOString(),
    });
  };

  const sendReady = async (_req: unknown, res: { status: (code: number) => { json: (body: unknown) => void } }) => {
    const ready = await isReadyCheck().catch(() => false);
    if (!ready) {
      res.status(503).json({
        status: 'not_ready',
        service: 'universal-pos-backend',
        timestamp: new Date().toISOString(),
      });
      return;
    }
    res.status(200).json({
      status: 'ready',
      service: 'universal-pos-backend',
      databaseMode: env.databaseUrl ? 'postgresql' : 'firestore',
      smsFallbackConfigured: Boolean(env.upesiApiKey),
      fimiPayConfigured: Boolean(env.fimiPay.secretKey),
      timestamp: new Date().toISOString(),
    });
  };

  router.get('/health', sendLive);
  router.get('/health/live', sendLive);
  router.get('/health/ready', sendReady);
  router.get('/ready', sendReady);

  return router;
}
