# Universal Command Admin API — Foundation

**Implementation status:** First read-only API slice committed; deployment and Firebase integration tests are still required.

## Runtime choice

The first Admin API endpoints are implemented as a separate module in the existing Firebase Functions v2 service (Node.js 22), rather than introducing a second API runtime before operational need is proven. The module uses Firebase Admin SDK and the existing named Firestore database. It is exported from `functions/index.js` and deployed with the existing Functions deployment.

This is a platform-control-plane API boundary. It is not a merchant-facing business API.

## Implemented callable endpoints

All callable endpoints require a signed-in Firebase identity, a verified email and an active server-provisioned record in `platform_admins/{uid}`. Authorization is checked on every call. Client-provided role or permission fields are ignored.

| Callable function | Required permission | Behavior |
|---|---|---|
| `getPlatformAdminProfile` | Active platform staff | Returns role and server-derived permissions |
| `getPlatformOverview` | `platform.overview.read` | Reads precomputed `platform_metrics/current` and `platform_health/current` |
| `listPlatformBusinesses` | `platform.businesses.read` | Cursor-paginated directory with a maximum page size of 50 and a minimal field allowlist |
| `getPlatformHealth` | `platform.health.read` | Reads health projection and up to 20 open/acknowledged incidents |

The API does not calculate platform-wide totals by scanning every business document. Until trusted metric projection jobs populate the summary documents, overview fields return `null` with `NOT_CONFIGURED` availability. This avoids fabricated zeroes and unbounded reads.

## Platform staff provisioning

Create `platform_admins/{FIREBASE_AUTH_UID}` through a trusted administrative channel only (Firebase Console with tightly controlled project access or a secured server-side provisioning tool). Example document:

```json
{
  "active": true,
  "role": "PLATFORM_OWNER",
  "displayName": "Platform Owner"
}
```

Supported roles:
- `PLATFORM_OWNER`
- `PLATFORM_ADMINISTRATOR`
- `SECURITY_ADMINISTRATOR`
- `FINANCE_ADMINISTRATOR`
- `TECHNICAL_OPERATOR`
- `SUPPORT_AGENT`
- `AUDITOR`

Do not provision by email address alone. Bind the record to the immutable Firebase Auth UID. Verify the UID through a trusted identity-administration process before creating the record. To revoke access, set `active: false` or delete the record; subsequent API calls are denied.

The `platform_admins`, `platform_audit_events`, `platform_metrics`, `platform_health` and `platform_incidents` collections must remain inaccessible to client SDK reads/writes. Firebase Admin SDK access is server-side only. Do not add permissive Firestore client rules for these collections.

## Audit behavior

Profile, overview, business directory and health reads write an append-only event to `platform_audit_events`. Events include actor UID, role, action, target, limited metadata, source and server timestamp. Do not store access tokens, raw request payloads, customer transaction details or secrets in audit metadata.

## Projection document contracts

### `platform_metrics/current`

Only populate with server-computed aggregate values:
- `businessesTotal`, `businessesActive`, `businessesCreatedToday`
- `activeUsersToday`, `transactionsToday`
- `subscriptionsFree`, `subscriptionsPro`, `subscriptionsEnterprise`
- `monthlyRecurringRevenueMinor` (integer minor units)
- `currency`, `asOf` (Firestore Timestamp)

### `platform_health/current`

Only populate from measured health checks:
- `status`, `uptimePercent`, `errorRate`, `asOf`
- `api`, `database`, `firebase`, `sync`, `backgroundJobs` component objects

Component objects may expose only `status`, `latencyMs`, `errorRate`, `queueDepth`, `lastCheckedAt`. The API allowlists these fields and does not return arbitrary nested objects.

### `platform_incidents/{incidentId}`

Minimum fields: `title`, `severity`, `status`, `createdAt`. Status values queried by the health endpoint are `OPEN` and `ACKNOWLEDGED`.

## Local checks

From the repository root:

```bash
cd functions
npm test
```

The platform authorization core tests use Node's built-in test runner and do not need production credentials. Firebase callable integration tests and emulator-backed Firestore tests are still required before production deployment.

## Existing legacy admin path — migration warning

The merchant Android app currently contains a legacy `PlatformAdminScreen`, a client-side email allowlist and Firestore rules with an email-based platform-admin predicate. This implementation is separate from the new Admin API and is not silently treated as secure RBAC.

Do not remove the legacy path until the separate Universal Command clients are implemented and an explicit migration is tested. Before production cutover:
1. Replace email-based authorization with the server-provisioned platform staff registry or equivalent verified custom claims.
2. Remove broad email-based platform bypasses from merchant Firestore rules.
3. Ensure the new Admin API is the only platform-admin access path.
4. Run Firestore rules tests and verify that merchants cannot access platform collections.
5. Review existing tenant data access and ensure support access is purpose-bound, time-limited and audited.

## Current limitations

- Read-only foundation; no business suspension, billing mutation, refunds, feature-flag writes or staff provisioning endpoint is exposed.
- Metric and health projection producers are not implemented by this slice.
- No production deployment is performed by committing source files.
- Existing Functions region and named Firestore database are retained to match the current project configuration; deployment topology should be confirmed before rollout.
