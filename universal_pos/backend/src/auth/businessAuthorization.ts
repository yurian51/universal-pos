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

export interface BusinessAuthorizationProvider {
  authorize(params: {
    uid: string;
    businessId: string;
    requiredPermission: SmsPermission;
    isPlatformAdmin: boolean;
  }): Promise<{ allowed: boolean; role: string; branchId: string; reason?: string }>;
}

export class FirestoreBusinessAuthorizationProvider implements BusinessAuthorizationProvider {
  constructor(private readonly db: Firestore) {}

  async authorize(params: {
    uid: string;
    businessId: string;
    requiredPermission: SmsPermission;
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

    const allowed =
      explicitPerms.length > 0
        ? explicitPerms.includes(params.requiredPermission) ||
          (params.requiredPermission === 'SMS_MANAGE_SETTINGS' && explicitPerms.includes('MANAGE_SETTINGS'))
        : Boolean(ROLE_DEFAULT_SMS_PERMS[role]?.has(params.requiredPermission));

    return allowed
      ? { allowed: true, role, branchId }
      : { allowed: false, role, branchId, reason: `Missing permission ${params.requiredPermission}` };
  }
}
