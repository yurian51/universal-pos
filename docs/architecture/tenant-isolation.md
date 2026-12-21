# Multi-Tenant Isolation Architecture

## Verified Enforcement Layers
1. **Firestore Default-Deny:** `firestore.rules:9-11` denies all unmatched paths.
2. **Tenant Subdocument Scoping:** `hasBusinessTenantFields(data, businessId)` verifies `businessId`, `ownerId`, and `memberUids` match the parent business doc and `isOperationalTenant(businessId)` blocks suspended tenants.
3. **Support Sessions:** Platform admins cannot read arbitrary tenant operational subcollections by default; read access requires a server-issued, unexpired, unrevoked `support_sessions/{adminUid}_{businessId}` doc (`firestore.rules:88-101`).
4. **Storage Vault Isolation:** `storage.rules` scopes all assets under `/users/{uid}/businesses/{businessId}/...` with `isVerifiedOwner(uid)`, filename regexes, and byte limits.
5. **Room Local Isolation:** Queries filter explicitly by `businessId` (and `branchId` where applicable); backups bind owner scope via AES-GCM AAD (`PortableBackupArchive.ownerScopeId(ownerUid)`).

## P0 Remediation Status (Updated `2026-12-21`)
- **[FIXED]** Removed `'SUPER_ADMIN'` from tenant privileged/manager lists in `firestore.rules`, `functions/index.js`, `functions/checkout-preview.js`, and `functions/universal-trust-core.js` (now matches Kotlin's fail-closed `PLATFORM_SUPER_ADMIN`).
- **[FIXED]** Raised `data.permissions.size()` cap from `<= 30` to `<= 64` across `isValidMember`, `isValidBusinessInvitation`, and `isValidRoleTemplate` in `firestore.rules` (covers all **52** permissions).
- **[FIXED]** Added `'COMPLIANCE_OFFICER'` and `'VERIFICATION_AGENT'` to `isValidMember` and `isValidStaffRoleName` in `firestore.rules`, and removed the duplicate `conversation_preferences` match block.
- **[PENDING VERIFICATION]** Run `firestore.test.js` against the Firestore emulator and install `functions/node_modules` to execute the 3 SDK-dependent Cloud Functions test files (`checkout-preview.test.js`, `complete-cash-sale.test.js`, `index.test.js`).
