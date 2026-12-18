import type { NextFunction, Request, Response } from 'express';
import type { AuthenticatedRequest } from '../auth/firebaseAuthMiddleware';

interface RateBucket {
  timestamps: number[];
}

export function createRateLimiter(options: {
  windowMs: number;
  maxRequests: number;
  keyPrefix: string;
}) {
  const buckets = new Map<string, RateBucket>();

  return (req: Request, res: Response, next: NextFunction): void => {
    const authReq = req as AuthenticatedRequest;
    const identity = authReq.principal?.uid || req.ip || 'anonymous';
    const businessId = String(req.headers['x-business-id'] || req.body?.businessId || req.query?.businessId || '');
    const key = `${options.keyPrefix}:${identity}:${businessId}`;
    const now = Date.now();
    const bucket = buckets.get(key) ?? { timestamps: [] };
    bucket.timestamps = bucket.timestamps.filter((t) => now - t < options.windowMs);

    if (bucket.timestamps.length >= options.maxRequests) {
      res.status(429).json({
        success: false,
        error: {
          code: 'rate_limited',
          message: 'Too many SMS API requests. Please wait briefly before retrying.',
        },
      });
      return;
    }

    bucket.timestamps.push(now);
    buckets.set(key, bucket);
    next();
  };
}
