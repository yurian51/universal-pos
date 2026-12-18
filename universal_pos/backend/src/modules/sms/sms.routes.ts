import { Router } from 'express';
import { requirePlatformAdmin } from '../../auth/firebaseAuthMiddleware';
import { createRateLimiter } from '../../middleware/rateLimiter';
import { SmsController } from './sms.controller';

export function createSmsRouter(controller: SmsController): Router {
  const router = Router();
  const sendLimiter = createRateLimiter({ windowMs: 60_000, maxRequests: 60, keyPrefix: 'sms_send' });
  const otpLimiter = createRateLimiter({ windowMs: 600_000, maxRequests: 10, keyPrefix: 'sms_otp' });

  router.get('/settings', controller.getSettings);
  router.patch('/settings', controller.updateSettings);
  router.post('/connect', controller.connect);
  router.post('/test-connection', controller.connect);
  router.delete('/connect', controller.disconnect);

  router.get('/balance', controller.getBalance);
  router.get('/sender-ids', controller.getSenderIds);
  router.get('/usage', controller.getUsage);

  router.post('/send', sendLimiter, controller.send);
  router.post('/bulk', sendLimiter, controller.sendBulk);
  router.get('/history', controller.getHistory);
  router.post('/history/:id/refresh-status', controller.refreshStatus);

  router.get('/templates', controller.listTemplates);
  router.post('/templates', controller.saveTemplate);
  router.patch('/templates/:id', controller.saveTemplate);
  router.delete('/templates/:id', controller.deleteTemplate);

  router.post('/otp/send', otpLimiter, controller.sendOtp);
  router.post('/otp/verify', otpLimiter, controller.verifyOtp);

  return router;
}

export function createAdminSmsResellerRouter(controller: SmsController): Router {
  const router = Router();
  router.use(requirePlatformAdmin);
  router.use('/reseller', controller.resellerProxy);
  return router;
}
