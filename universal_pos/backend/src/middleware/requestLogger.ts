import crypto from 'node:crypto';
import type { NextFunction, Request, Response } from 'express';
import { logger } from '../infrastructure/logging';

export function requestLogger(req: Request, res: Response, next: NextFunction): void {
  const correlationId = (req.headers['x-correlation-id'] as string) || crypto.randomUUID();
  res.setHeader('X-Correlation-Id', correlationId);
  const startMs = Date.now();

  res.on('finish', () => {
    logger.info('HTTP request completed', {
      correlationId,
      method: req.method,
      path: req.path,
      statusCode: res.statusCode,
      durationMs: Date.now() - startMs,
    });
  });

  next();
}
