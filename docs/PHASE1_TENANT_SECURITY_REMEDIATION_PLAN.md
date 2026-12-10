# Phase 1 — Tenant Security Remediation Plan

**Status:** Proposed implementation plan; no security code changed in this commit.
**Base:** `v0/repository-audit-2026-12-03`
**Scope:** Platform-admin privilege separation, tenant isolation, membership lifecycle, and evidence-based verification.

## Non-negotiable invariants

1. Platform staff identity is not a tenant membership and does not grant merchant-data access.
2. Merchant access is deny-by-default and requires active tenant membership plus an explicit permission.
3. Any support access is short-lived, tenant-scoped, reason-bound, explicitly approved, auditable, and read-only by default. Break-glass access is separate and must be time-limited.
4. Platform-admin custom claims are provisioned/revoked only by trusted server-side code. Client writes to claims or privileged role fields are denied.
5. No hardcoded email address, client-side role, local cache, or UI visibility check is an authorization boundary.
6. Last active owner cannot be removed, suspended, or demoted unless a verified ownership transfer completes atomically.
7. All tenant-scoped documents validate immutable tenant identifiers on create/update; queries must not cross tenant boundaries.
8. Room/offline queued mutations retain tenant identity and authorization context; revalidate authorization at sync time and reject stale/unauthorized writes.

## Work packages

### A. Platform administrator lifecycle
- Implement trusted callable/admin endpoint for grant, revoke, and rotation.
- Verify actor has platform-security authority; require reason, ticket/reference, expiry, and audit event.
- Revoke claims and active sessions on removal; document token refresh/revocation semantics.
- Add tests for unauthorized grant, self-escalation, claim spoofing, expired grant, revoked claim, and audit completeness.

### B. Tenant isolation
- Remove platform-only roles from tenant membership role enums and helper predicates.
- Rules: default deny; tenant membership and explicit permissions only; no platform claim bypass on tenant paths.
- Add adversarial rules tests: platform admin without membership cannot read/write tenant docs, nested collections, exports, attachments, or analytics; cross-tenant IDs denied.
- Audit privileged server SDK endpoints because Admin SDK bypasses Firestore rules.

### C. Membership lifecycle / ownership
- Invitation state machine: pending → accepted/expired/revoked.
- Server-authoritative activation, suspension and removal.
- Enforce last-owner invariant transactionally and handle concurrent owner-removal attempts.
- Add tests for owner transfer, last-owner protection, duplicate invites, expired invite, suspended member and replay.

### D. Canonical authorization contract
- Define versioned permission catalog and role mapping in shared contract.
- Kotlin and Flutter consume generated/validated contract; platform roles are distinct from tenant roles.
- Fail closed for unknown permissions and schema versions.

### E. Offline and synchronization
- Store tenantId/businessId with every local record and queued command.
- On sync, re-check current membership, permission, tenant scope, command idempotency key and conflict policy.
- Never let offline UI success imply server authorization; surface rejected sync operations and preserve audit trail.

## Required verification gates

- Firestore Emulator rules tests pass, including explicit platform-admin negative tests.
- Kotlin unit/instrumentation tests and Flutter analyze/tests pass.
- Static analysis, dependency checks, secret scan and release build pass.
- No secrets are printed or committed; no checks are bypassed or weakened.
- Attach CI run links, test counts, changed-file list, and manual threat-model review to the PR.

## Out of scope for this phase
ERP module expansion, UI redesign, data migrations without a rollback plan, production claim grants, and merging/deploying to production.

## Acceptance criteria
Every invariant above has automated tests or a documented server-side control; all required CI gates are green; PR reviewed; no unresolved critical/high finding; migration and rollback plan attached where applicable.
