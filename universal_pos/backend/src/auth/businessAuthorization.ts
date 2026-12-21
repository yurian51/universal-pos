import type { Firestore } from 'firebase-admin/firestore';

export type SmsPermission =
  | 'SMS_VIEW'
  | 'SMS_SEND'
  | 'SMS_SEND_BULK'
  | 'SMS_MANAGE_TEMPLATES'
  | 'SMS_VIEW_REPORTS'
  | 'SMS_MANAGE_SETTINGS'
  | 'SMS_MANAGE_SENDER_IDS'
  | 'SMS_MANAGE_RESELLER';

const ROLE_DEFAULT_SMS_PERMS: Record<string, ReadonlySet<SmsPermission>> = {
  ORGANIZATION_OWNER: new Set([
    'SMS_VIEW',
    'SMS_SEND',
    'SMS_SEND_BULK',
    'SMS_MANAGE_TEMPLATES',
    'SMS_VIEW_REPORTS',
    'SMS_MANAGE_SETTINGS',
    'SMS_MANAGE_SENDER_IDS',
  ]),
  BUSINESS_OWNER: new Set([
    'SMS_VIEW',
    'SMS_SEND',
    'SMS_SEND_BULK',
    'SMS_MANAGE_TEMPLATES',
    'SMS_VIEW_REPORTS',
    'SMS_MANAGE_SETTINGS',
    'SMS_MANAGE_SENDER_IDS',
  ]),
  ADMIN: new Set([
    'SMS_VIEW',
    'SMS_SEND',
    'SMS_SEND_BULK',
    'SMS_MANAGE_TEMPLATES',
    'SMS_VIEW_REPORTS',
    'SMS_MANAGE_SETTINGS',
    'SMS_MANAGE_SENDER_IDS',
  ]),
  GENERAL_MANAGER: new Set([
    'SMS_VIEW',
    'SMS_SEND',
    'SMS_SEND_BULK',
    'SMS_MANAGE_TEMPLATES',
    'SMS_VIEW_REPORTS',
  ]),
  MANAGER: new Set([
    'SMS_VIEW',
    'SMS_SEND',
    'SMS_SEND_BULK',
    'SMS_MANAGE_TEMPLATES',
    'SMS_VIEW_REPORTS',
  ]),
  BRANCH_MANAGER: new Set(['SMS_VIEW', 'SMS_SEND', 'SMS_VIEW_REPORTS']),
  ACCOUNTANT: new Set(['SMS_VIEW', 'SMS_SEND', 'SMS_VIEW_REPORTS']),
  FINANCE_MANAGER: new Set(['SMS_VIEW', 'SMS_SEND', 'SMS_VIEW_REPORTS']),
  CASHIER: new Set(['SMS_VIEW', 'SMS_SEND']),
  SALESPERSON: new Set(['SMS_VIEW', 'SMS_SEND']),
  AUDITOR: new Set(['SMS_VIEW', 'SMS_VIEW_REPORTS']),
  CUSTOMER_SUPPORT: new Set(['SMS_VIEW', 'SMS_SEND']),
};

export type PaymentPermission =
  | 'FIMIPAY_VIEW'
  | 'FIMIPAY_INITIATE_PAYMENT'
  | 'FIMIPAY_VERIFY_TRANSACTION'
  | 'FIMIPAY_REQUEST_REFUND'
  | 'FIMIPAY_APPROVE_REFUND'
  | 'FIMIPAY_MANAGE_SETTLEMENTS'
  | 'FIMIPAY_EXPORT_AUDIT'
  | 'FIMIPAY_MANAGE_SETTINGS';

export type TenantPermission = SmsPermission | PaymentPermission;

const ROLE_DEFAULT_PAYMENT_PERMS: Record<string, ReadonlySet<PaymentPermission>> = {
  ORGANIZATION_OWNER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
    'FIMIPAY_APPROVE_REFUND',
    'FIMIPAY_MANAGE_SETTLEMENTS',
    'FIMIPAY_EXPORT_AUDIT',
    'FIMIPAY_MANAGE_SETTINGS',
  ]),
  BUSINESS_OWNER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
    'FIMIPAY_APPROVE_REFUND',
    'FIMIPAY_MANAGE_SETTLEMENTS',
    'FIMIPAY_EXPORT_AUDIT',
    'FIMIPAY_MANAGE_SETTINGS',
  ]),
  ADMIN: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
    'FIMIPAY_APPROVE_REFUND',
    'FIMIPAY_MANAGE_SETTLEMENTS',
    'FIMIPAY_EXPORT_AUDIT',
    'FIMIPAY_MANAGE_SETTINGS',
  ]),
  GENERAL_MANAGER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
  ]),
  MANAGER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
  ]),
  BRANCH_MANAGER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_INITIATE_PAYMENT',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
  ]),
  ACCOUNTANT: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
    'FIMIPAY_APPROVE_REFUND',
    'FIMIPAY_MANAGE_SETTLEMENTS',
    'FIMIPAY_EXPORT_AUDIT',
  ]),
  FINANCE_MANAGER: new Set([
    'FIMIPAY_VIEW',
    'FIMIPAY_VERIFY_TRANSACTION',
    'FIMIPAY_REQUEST_REFUND',
    'FIMIPAY_APPROVE_REFUND',
    'FIMIPAY_MANAGE_SETTLEMENTS',
    'FIMIPAY_EXPORT_AUDIT',
  ]),
  CASHIER: new Set(['FIMIPAY_VIEW', 'FIMIPAY_INITIATE_PAYMENT']),
  SALESPERSON: new Set(['FIMIPAY_VIEW', 'FIMIPAY_INITIATE_PAYMENT']),
  AUDITOR: new Set(['FIMIPAY_VIEW', 'FIMIPAY_EXPORT_AUDIT']),
};

export interface BusinessAuthorizationProvider {
  authorize(params: {
    uid: string;
    businessId: string;
    requiredPermission: TenantPermission;
    isPlatformAdmin: boolean;
  }): Promise<{ allowed: boolean; role: string; branchId: string; reason?: string }>;
}

export class FirestoreBusinessAuthorizationProvider implements BusinessAuthorizationProvider {
  constructor(private readonly db: Firestore) {}

  async authorize(params: {
    uid: string;
    businessId: string;
    requiredPermission: TenantPermission;
    isPlatformAdmin: boolean;
  }): Promise<{ allowed: boolean; role: string; branchId: string; reason?: string }> {
    const cleanBiz = (params.businessId || '').trim();
    if (!cleanBiz || !/^[a-zA-Z0-9_\-]{1,128}$/.test(cleanBiz)) {
      return { allowed: false, role: '', branchId: '', reason: 'Invalid businessId format.' };
    }
    if (params.requiredPermission === 'SMS_MANAGE_RESELLER') {
      return params.isPlatformAdmin
        ? { allowed: true, role: 'PLATFORM_ADMIN', branchId: '' }
        : { allowed: false, role: '', branchId: '', reason: 'Platform admin required.' };
    }

    const bizRef = this.db.collection('businesses').doc(cleanBiz);
    const [bizSnap, memberSnap] = await Promise.all([
      bizRef.get(),
      bizRef.collection('members').doc(params.uid).get(),
    ]);

    if (!bizSnap.exists) {
      return { allowed: false, role: '', branchId: '', reason: 'Business not found.' };
    }
    const bizData = bizSnap.data() || {};
    if (bizData.isSuspended === true) {
      return { allowed: false, role: '', branchId: '', reason: 'Business workspace is suspended.' };
    }

    if (bizData.ownerId === params.uid) {
      return { allowed: true, role: 'BUSINESS_OWNER', branchId: '' };
    }

    const memberUids = Array.isArray(bizData.memberUids) ? (bizData.memberUids as string[]) : [];
    if (!memberUids.includes(params.uid) || !memberSnap.exists) {
      return { allowed: false, role: '', branchId: '', reason: 'Not a member of this business.' };
    }

    const member = memberSnap.data() || {};
    if (member.isActive !== true) {
      return { allowed: false, role: '', branchId: '', reason: 'Membership is inactive.' };
    }
    const role = String(member.role || 'CASHIER').toUpperCase();
    const branchId = String(member.branchId || '');
    if (role === 'PLATFORM_SUPER_ADMIN') {
      return { allowed: false, role, branchId, reason: 'Legacy platform role cannot access tenant ops.' };
    }

    const explicitPerms = Array.isArray(member.permissions) ? (member.permissions as string[]) : [];
    if (role === 'ORGANIZATION_OWNER' || role === 'BUSINESS_OWNER' || role === 'ADMIN') {
      return { allowed: true, role, branchId };
    }

    const isPaymentPerm = params.requiredPermission.startsWith('FIMIPAY_');
    const roleDefaultAllowed = isPaymentPerm
      ? Boolean(ROLE_DEFAULT_PAYMENT_PERMS[role]?.has(params.requiredPermission as PaymentPermission))
      : Boolean(ROLE_DEFAULT_SMS_PERMS[role]?.has(params.requiredPermission as SmsPermission));

    const allowed =
      explicitPerms.length > 0
        ? explicitPerms.includes(params.requiredPermission) ||
          (params.requiredPermission === 'SMS_MANAGE_SETTINGS' && explicitPerms.includes('MANAGE_SETTINGS')) ||
          (params.requiredPermission === 'FIMIPAY_MANAGE_SETTINGS' && explicitPerms.includes('MANAGE_SETTINGS'))
        : roleDefaultAllowed;

    return allowed
      ? { allowed: true, role, branchId }
      : { allowed: false, role, branchId, reason: `Missing permission ${params.requiredPermission}` };
  }
}

export function isPaymentPermissionAllowedForRole(role: string, perm: PaymentPermission): boolean {
  return Boolean(ROLE_DEFAULT_PAYMENT_PERMS[role.toUpperCase()]?.has(perm));
}

