import type { NextFunction, Request, Response } from 'express';
import { logger } from '../infrastructure/logging';
import { UpesiApiError, buildUserSafeProviderErrorMessage } from '../modules/sms/providers/upesi/upesi.errors';

export class CorsOriginError extends Error {
  readonly statusCode = 403;
  readonly code = 'cors_origin_denied';

  constructor(origin: string) {
    super(`Origin not allowed by CORS policy: ${origin}`);
    this.name = 'CorsOriginError';
  }
}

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

  if (err instanceof CorsOriginError) {
    res.status(403).json({
      success: false,
      error: {
        code: err.code,
        message: 'Origin is not permitted by CORS policy.',
      },
    });
    return;
  }

  const typedErr = err as { status?: number; statusCode?: number; type?: string; message?: string } | null;
  if (typedErr?.type === 'entity.parse.failed' || (err instanceof SyntaxError && typedErr?.status === 400)) {
    res.status(400).json({
      success: false,
      error: {
        code: 'invalid_json',
        message: 'Request body must be valid JSON.',
      },
    });
    return;
  }

  if (typedErr?.type === 'entity.too.large' || typedErr?.status === 413) {
    res.status(413).json({
      success: false,
      error: {
        code: 'payload_too_large',
        message: 'Request body exceeds the maximum allowed size.',
      },
    });
    return;
  }

  const statusCode =
    typeof typedErr?.statusCode === 'number' && typedErr.statusCode >= 400 && typedErr.statusCode < 500
      ? typedErr.statusCode
      : 500;
  const message = err instanceof Error ? err.message : 'Unexpected server error';
  if (statusCode >= 500) {
    logger.error('Unhandled API error', { message });
  } else {
    logger.warn('Client API error', { statusCode, message });
  }
  res.status(statusCode).json({
    success: false,
    error: {
      code: statusCode >= 500 ? 'internal_error' : 'bad_request',
      message: statusCode >= 500 ? 'Internal server error.' : 'Request could not be processed.',
    },
  });
}
