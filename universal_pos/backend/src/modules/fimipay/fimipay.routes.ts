import { Router } from 'express';
import { FimiPayController } from './fimipay.controller';

export function createFimiPayRouter(controller: FimiPayController): Router {
  const router = Router();
  router.get('/config', controller.getConfig);
  router.post('/config', controller.saveConfig);
  router.post('/config/test', controller.testConnection);
  router.get('/transactions', controller.listTransactions);
  router.post('/payments', controller.initiatePayment);
  router.post('/transactions/:txId/verify', controller.verifyTransaction);
  router.post('/transactions/:txId/refunds', controller.requestRefund);
  router.post('/refunds/:refundId/approve', controller.approveRefund);
  router.post('/settlements', controller.recordSettlement);
  router.get('/reconciliation', controller.getReconciliation);
  router.get('/audit-logs', controller.listAuditLogs);
  return router;
}

export function createFimiPayWebhookRouter(controller: FimiPayController): Router {
  const router = Router();
  router.post('/:businessId', controller.handleWebhook);
  return router;
}
