import cors from 'cors';
import express, { type RequestHandler } from 'express';
import helmet from 'helmet';
import type { BusinessAuthorizationProvider } from './auth/businessAuthorization';
import { createAuthMiddleware, type TokenVerifier } from './auth/firebaseAuthMiddleware';
import type { AppEnvironment } from './config/environment';
import { createHealthRouter } from './health/health.routes';
import { errorHandler } from './middleware/errorHandler';
import { requestLogger } from './middleware/requestLogger';
import { SmsController } from './modules/sms/sms.controller';
import { createAdminSmsResellerRouter, createSmsRouter } from './modules/sms/sms.routes';
import { SmsService } from './modules/sms/sms.service';

export interface AppDependencies {
  env: AppEnvironment;
  tokenVerifier: TokenVerifier;
  authz: BusinessAuthorizationProvider;
  smsService: SmsService;
  readyCheck?: () => Promise<boolean>;
}

export function createApp(deps: AppDependencies) {
  const app = express();
  app.disable('x-powered-by');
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
        callback(new Error('Origin not allowed by CORS policy'));
      },
      methods: ['GET', 'POST', 'PATCH', 'DELETE', 'OPTIONS'],
      allowedHeaders: ['Authorization', 'Content-Type', 'X-Business-Id', 'Idempotency-Key', 'X-Correlation-Id'],
    }),
  );

  app.use(express.json({ limit: '2mb' }));
  app.use(requestLogger);

  app.use('/', createHealthRouter(deps.env, deps.readyCheck));

  const authMiddleware = createAuthMiddleware(deps.tokenVerifier) as unknown as RequestHandler;
  const controller = new SmsController(deps.smsService, deps.authz);

  app.use('/api/v1/sms', authMiddleware, createSmsRouter(controller));
  app.use('/api/v1/admin/sms', authMiddleware, createAdminSmsResellerRouter(controller));

  app.use(errorHandler);
  return app;
}
