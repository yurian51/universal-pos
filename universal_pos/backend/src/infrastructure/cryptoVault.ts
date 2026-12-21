import crypto from 'node:crypto';

export interface EncryptedSecretEnvelope {
  ciphertextB64: string;
  ivB64: string;
  authTagB64: string;
  keyVersion: number;
  maskedPreview: string;
}

function deriveAes256Key(masterSecret: string): Buffer {
  return crypto.createHash('sha256').update(masterSecret, 'utf8').digest();
}

export function maskApiKey(apiKey: string): string {
  const clean = apiKey.trim();
  if (!clean) return '';
  if (clean.length <= 8) {
    return '••••' + clean.slice(-2);
  }
  const prefix = clean.startsWith('usms_live_')
    ? 'usms_live_'
    : clean.startsWith('usms_test_')
      ? 'usms_test_'
      : clean.slice(0, Math.min(6, clean.length - 4));
  const suffix = clean.slice(-4);
  return `${prefix}••••${suffix}`;
}

export function encryptTenantSecret(
  plaintext: string,
  masterSecret: string,
  businessId: string,
  keyVersion = 1,
): EncryptedSecretEnvelope {
  if (!plaintext.trim()) {
    throw new Error('Cannot encrypt an empty secret.');
  }
  if (!businessId.trim()) {
    throw new Error('businessId is required for AAD binding.');
  }
  const key = deriveAes256Key(masterSecret);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  cipher.setAAD(Buffer.from(`upesi-sms:${businessId}`, 'utf8'));
  const encrypted = Buffer.concat([cipher.update(plaintext.trim(), 'utf8'), cipher.final()]);
  const authTag = cipher.getAuthTag();
  return {
    ciphertextB64: encrypted.toString('base64'),
    ivB64: iv.toString('base64'),
    authTagB64: authTag.toString('base64'),
    keyVersion,
    maskedPreview: maskApiKey(plaintext),
  };
}

export function decryptTenantSecret(
  envelope: Pick<EncryptedSecretEnvelope, 'ciphertextB64' | 'ivB64' | 'authTagB64'>,
  masterSecret: string,
  businessId: string,
): string {
  const key = deriveAes256Key(masterSecret);
  const iv = Buffer.from(envelope.ivB64, 'base64');
  const ciphertext = Buffer.from(envelope.ciphertextB64, 'base64');
  const authTag = Buffer.from(envelope.authTagB64, 'base64');
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAAD(Buffer.from(`upesi-sms:${businessId}`, 'utf8'));
  decipher.setAuthTag(authTag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return decrypted.toString('utf8');
}

export function maskFimiPayKey(secretKey: string): string {
  const clean = secretKey.trim();
  if (!clean) return '';
  if (clean.length <= 8) {
    return '••••' + clean.slice(-2);
  }
  const prefix = clean.startsWith('sk_live_')
    ? 'sk_live_'
    : clean.startsWith('sk_test_')
      ? 'sk_test_'
      : clean.slice(0, Math.min(6, clean.length - 4));
  const suffix = clean.slice(-4);
  return `${prefix}••••${suffix}`;
}

export function encryptScopedSecret(
  plaintext: string,
  masterSecret: string,
  aadScope: string,
  maskFn: (raw: string) => string = maskFimiPayKey,
  keyVersion = 1,
): EncryptedSecretEnvelope {
  if (!plaintext.trim()) {
    throw new Error('Cannot encrypt an empty secret.');
  }
  if (!aadScope.trim()) {
    throw new Error('aadScope is required for AAD binding.');
  }
  const key = deriveAes256Key(masterSecret);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  cipher.setAAD(Buffer.from(aadScope.trim(), 'utf8'));
  const encrypted = Buffer.concat([cipher.update(plaintext.trim(), 'utf8'), cipher.final()]);
  const authTag = cipher.getAuthTag();
  return {
    ciphertextB64: encrypted.toString('base64'),
    ivB64: iv.toString('base64'),
    authTagB64: authTag.toString('base64'),
    keyVersion,
    maskedPreview: maskFn(plaintext),
  };
}

export function decryptScopedSecret(
  envelope: Pick<EncryptedSecretEnvelope, 'ciphertextB64' | 'ivB64' | 'authTagB64'>,
  masterSecret: string,
  aadScope: string,
): string {
  const key = deriveAes256Key(masterSecret);
  const iv = Buffer.from(envelope.ivB64, 'base64');
  const ciphertext = Buffer.from(envelope.ciphertextB64, 'base64');
  const authTag = Buffer.from(envelope.authTagB64, 'base64');
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAAD(Buffer.from(aadScope.trim(), 'utf8'));
  decipher.setAuthTag(authTag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return decrypted.toString('utf8');
}

