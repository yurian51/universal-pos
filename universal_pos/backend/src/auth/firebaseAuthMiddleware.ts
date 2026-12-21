import type { NextFunction, Request, Response } from 'express';
import type { Auth } from 'firebase-admin/auth';

export interface AuthenticatedPrincipal {
  uid: string;
  email: string;
  emailVerified: boolean;
  signInProvider: string;
  isPlatformAdmin: boolean;
}

export interface AuthenticatedRequest extends Request {
  principal?: AuthenticatedPrincipal;
}

const ALLOWED_PLATFORM_ADMIN_EMAILS = new Set([
  'altavoxtechnologies@gmail.com',
  'yurianarshad@gmail.com',
]);

export type TokenVerifier = (idToken: string) => Promise<AuthenticatedPrincipal>;

export function createFirebaseTokenVerifier(auth: Auth): TokenVerifier {
  return async (idToken: string): Promise<AuthenticatedPrincipal> => {
    const decoded = await auth.verifyIdToken(idToken, true);
    const email = (decoded.email || '').trim().toLowerCase();
    const emailVerified = Boolean(decoded.email_verified);
    const signInProvider = String(
      (decoded.firebase as Record<string, unknown> | undefined)?.sign_in_provider || '',
    );
    const isPlatformAdmin =
      emailVerified &&
      signInProvider === 'google.com' &&
      ALLOWED_PLATFORM_ADMIN_EMAILS.has(email);

    return {
      uid: decoded.uid,
      email,
      emailVerified,
      signInProvider,
      isPlatformAdmin,
    };
  };
}

export function createAuthMiddleware(verifier: TokenVerifier) {
  return async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    const header = (req.headers.authorization || '').trim();
    if (!header.toLowerCase().startsWith('bearer ')) {
      res.status(401).json({
        success: false,
        error: { code: 'unauthenticated', message: 'Missing Bearer authentication token.' },
      });
      return;
    }
    const token = header.slice(7).trim();
    if (!token || token.length < 16) {
      res.status(401).json({
        success: false,
        error: { code: 'invalid_token', message: 'Invalid authentication token.' },
      });
      return;
    }
    try {
      const principal = await verifier(token);
      if (!principal.uid) {
        res.status(401).json({
          success: false,
          error: { code: 'invalid_token', message: 'Token missing subject.' },
        });
        return;
      }
      req.principal = principal;
      next();
    } catch {
      res.status(401).json({
        success: false,
        error: { code: 'invalid_token', message: 'Authentication token rejected or expired.' },
      });
    }
  };
}

export function requirePlatformAdmin(req: AuthenticatedRequest, res: Response, next: NextFunction): void {
  if (!req.principal?.isPlatformAdmin) {
    res.status(403).json({
      success: false,
      error: {
        code: 'forbidden_platform_admin',
        message: 'Reseller & platform SMS administration requires verified platform admin access.',
      },
    });
    return;
  }
  next();
}
