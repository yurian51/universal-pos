import type { NextFunction, Request, Response } from 'express';
import { logger } from '../infrastructure/logging';
import { UpesiApiError, buildUserSafeProviderErrorMessage } from '../modules/sms/providers/upesi/upesi.errors';

export function errorHandler(err: unknown, _req: Request, res: Response, _next: NextFunction): void {
  if (err instanceof UpesiApiError) {
    const status = err.httpStatus >= 400 && err.httpStatus <= 599 ? err.httpStatus : 502;
    res.status(status).json({
      success: false,
      error: {
        code: err.providerCode,
        message: buildUserSafeProviderErrorMessage(err),
        retryable: err.retryable,
        sendingPaused: err.sendingPaused,
        requestId: err.requestId || undefined,
      },
    });
    return;
  }

  const message = err instanceof Error ? err.message : 'Unexpected server error';
  logger.error('Unhandled API error', { message });
  res.status(500).json({
    success: false,
    error: {
      code: 'internal_error',
      message: 'Internal server error processing SMS operation.',
    },
  });
}
