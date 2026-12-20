import crypto from 'node:crypto';
import cors from 'cors';
import express, { type RequestHandler } from 'express';
import helmet from 'helmet';
import type { BusinessAuthorizationProvider } from './auth/businessAuthorization';
import { createAuthMiddleware, type TokenVerifier } from './auth/firebaseAuthMiddleware';
import type { AppEnvironment } from './config/environment';
import { createHealthRouter } from './health/health.routes';
import { CorsOriginError, errorHandler } from './middleware/errorHandler';
import { requestLogger } from './middleware/requestLogger';
import { FimiPayController } from './modules/fimipay/fimipay.controller';
import { createFimiPayRouter, createFimiPayWebhookRouter } from './modules/fimipay/fimipay.routes';
import { FimiPayService } from './modules/fimipay/fimipay.service';
import { SmsController } from './modules/sms/sms.controller';
import { createAdminSmsResellerRouter, createSmsRouter } from './modules/sms/sms.routes';
import { SmsService } from './modules/sms/sms.service';

export interface AppDependencies {
  env: AppEnvironment;
  tokenVerifier: TokenVerifier;
  authz: BusinessAuthorizationProvider;
  smsService: SmsService;
  fimiPayService?: FimiPayService;
  readyCheck?: () => Promise<boolean>;
}

function timingSafeSecretEquals(provided: string, expected: string): boolean {
  const a = Buffer.from(provided, 'utf8');
  const b = Buffer.from(expected, 'utf8');
  if (a.length !== b.length || a.length === 0) {
    return false;
  }
  return crypto.timingSafeEqual(a, b);
}

export function createApp(deps: AppDependencies) {
  const app = express();
  app.disable('x-powered-by');
  if (deps.env.trustProxyHops > 0) {
    app.set('trust proxy', deps.env.trustProxyHops);
  }
  app.use(helmet());

  app.use(
    cors({
      origin: (origin, callback) => {
        // Mobile native clients send no Origin header; browser portals must match allowlist.
        if (!origin) {
          callback(null, true);
          return;
        }
        if (deps.env.corsAllowedOrigins.includes(origin)) {
          callback(null, true);
          return;
        }
        callback(new CorsOriginError(origin));
      },
      methods: ['GET', 'POST', 'PATCH', 'DELETE', 'OPTIONS'],
      allowedHeaders: ['Authorization', 'Content-Type', 'X-Business-Id', 'Idempotency-Key', 'X-Correlation-Id'],
    }),
  );

  app.use(
    express.json({
      limit: '2mb',
      verify: (req, _res, buf) => {
        (req as { rawBody?: Buffer }).rawBody = Buffer.from(buf);
      },
    }),
  );
  app.use(requestLogger);

  app.get('/', (_req, res) => {
    res.status(200).json({
      status: 'ok',
      service: 'universal-pos-backend',
      apiBase: '/api/v1',
      health: {
        live: '/health/live',
        ready: '/health/ready',
      },
    });
  });

  app.use('/', createHealthRouter(deps.env, deps.readyCheck));

  // Cloud Scheduler / Cloud Tasks webhook for autoscaling-safe SMS retry processing.
  app.post('/internal/jobs/sms-retry', async (req, res, next) => {
    const expectedSecret = deps.env.internalJobSecret;
    if (!expectedSecret) {
      res.status(503).json({
        success: false,
        error: {
          code: 'job_secret_unconfigured',
          message: 'Internal scheduler secret is not configured.',
        },
      });
      return;
    }
    const provided = String(req.header('X-Internal-Job-Secret') || '').trim();
    if (!timingSafeSecretEquals(provided, expectedSecret)) {
      res.status(403).json({
        success: false,
        error: {
          code: 'forbidden',
          message: 'Invalid internal job credential.',
        },
      });
      return;
    }
    try {
      const summary = await deps.smsService.processRetryQueue();
      res.status(200).json({ success: true, data: summary });
    } catch (err) {
      next(err);
    }
  });

  const authMiddleware = createAuthMiddleware(deps.tokenVerifier) as unknown as RequestHandler;
  const controller = new SmsController(deps.smsService, deps.authz);

  app.use('/api/v1/sms', authMiddleware, createSmsRouter(controller));
  app.use('/api/v1/admin/sms', authMiddleware, createAdminSmsResellerRouter(controller));

  if (deps.fimiPayService) {
    const fimiController = new FimiPayController(deps.env, deps.fimiPayService, deps.authz);
    app.use('/api/v1/payments/fimipay', authMiddleware, createFimiPayRouter(fimiController));
    app.use('/api/v1/webhooks/fimipay', createFimiPayWebhookRouter(fimiController));
  }

  app.use((_req, res) => {
    res.status(404).json({
      success: false,
      error: {
        code: 'not_found',
        message: 'Requested endpoint does not exist.',
      },
    });
  });

  app.use(errorHandler);
  return app;
}
