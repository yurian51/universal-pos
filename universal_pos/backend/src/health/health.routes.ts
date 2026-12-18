import { Router } from 'express';
import type { AppEnvironment } from '../config/environment';

export function createHealthRouter(env: AppEnvironment, isReadyCheck: () => Promise<boolean> = async () => true): Router {
  const router = Router();

  router.get('/health', (_req, res) => {
    res.status(200).json({
      status: 'ok',
      service: 'universal-pos-sms-backend',
      environment: env.upesiEnvironment,
      timestamp: new Date().toISOString(),
    });
  });

  router.get('/ready', async (_req, res) => {
    const ready = await isReadyCheck().catch(() => false);
    if (!ready) {
      res.status(503).json({
        status: 'not_ready',
        service: 'universal-pos-sms-backend',
      });
      return;
    }
    res.status(200).json({
      status: 'ready',
      service: 'universal-pos-sms-backend',
      platformFallbackConfigured: Boolean(env.upesiApiKey),
    });
  });

  return router;
}
