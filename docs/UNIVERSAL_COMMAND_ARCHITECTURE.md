# Universal Command — Platform Architecture

**Status:** Architecture baseline; first read-only Admin API slice implemented on the feature branch (not deployed)  
**Product:** Universal Command  
**Parent platform:** Universal POS  
**Decision:** Web + Android companion app; adaptive light/dark design; architecture-first delivery  
**Branch:** `feature/universal-command-architecture`

## 1. Executive decision

Universal Command is a separate platform-operations product for authorized platform staff. It is not a business workspace, and it must not be exposed as another tab in the merchant POS application.

It consists of:
- **Command Web:** responsive desktop-first web console for deep operations, analytics, configuration and investigations.
- **Command Android:** separately identified Android companion application for alerts, approvals, incident response and essential read/limited-write operations.
- **Admin API:** the only application-facing gateway for platform administration.
- **Platform data services:** tenant-safe read models, audit ledger, billing, monitoring, notification and feature-flag services.

The existing Universal POS merchant app remains independently deployable and retains its offline-first business workflows.

## 2. Repository findings (baseline inspected 2026-12-03)

The repository already contains:
- Native Android application code under `app/` using Kotlin and Jetpack Compose.
- `PlatformAdminScreen.kt`, an existing platform-admin screen inside the merchant application.
- Firebase Authentication and Cloud Firestore integration.
- `PlatformAdminFirestore.kt` and `PlatformAdminAccess` allowlist-oriented checks.
- Firestore security rules with a default-deny global rule and a platform-admin predicate.
- Business RBAC models under `RbacModels.kt`.
- Enterprise/business intelligence and other domain engines.
- PostgreSQL schema drafts, Docker assets and an OpenAPI contract under `infra/`.
- A server-side AI data analyst service under `services/ai-data-analyst/`.

Important operational distinction: `infra/` describes optional/reference infrastructure. Its presence does not prove that PostgreSQL, Redis, a companion API or monitoring are deployed in production. The existing admin screen and email allowlist are a starting point, not a complete isolated platform-control plane.

## 3. Product boundaries

### Merchant plane
Owns business operations and tenant-scoped data:
- Sales, purchases, inventory, accounting and reports.
- Branches, warehouses, employees and merchant roles.
- Offline Room database, local outbox and merchant sync.
- Business-level integrations and settings.

### Platform control plane
Owns the SaaS/platform lifecycle:
- Platform staff identities, roles and permissions.
- Business directory and lifecycle metadata.
- Plans, entitlements, subscriptions and platform billing records.
- Platform health, incidents, releases and feature rollout.
- Support cases, announcements and platform audit events.
- Aggregated, privacy-minimized analytics.

**Boundary rule:** a platform administrator does not become a business owner or tenant member merely by holding a platform role. Merchant data access for support or legal requests must be separately scoped, justified, time-limited and audited.

## 4. Target topology

```text
                 ┌──────────────────────────┐
                 │ Universal Command Web    │
                 │ Responsive / Adaptive UI │
                 └────────────┬─────────────┘
                              │
                 ┌────────────▼─────────────┐
                 │ Universal Command Android│
                 │ Separate app identity    │
                 └────────────┬─────────────┘
                              │ HTTPS
                 ┌────────────▼─────────────┐
                 │ Admin API Gateway        │
                 │ Token verify • RBAC      │
                 │ Rate limit • Audit       │
                 └────────────┬─────────────┘
                              │
       ┌──────────────────────┼────────────────────────┐
       │                      │                        │
┌──────▼────────┐   ┌─────────▼────────┐    ┌──────────▼─────────┐
│ Identity &    │   │ Platform domain  │    │ Read models &     │
│ authorization │   │ services         │    │ analytics          │
└───────────────┘   └──────────────────┘    └────────────────────┘
       │                      │                        │
       └──────────────────────┼────────────────────────┘
                              │
             ┌────────────────▼────────────────┐
             │ Existing Firebase / Firestore  │
             │ Merchant source data           │
             └────────────────┬────────────────┘
                              │ events / outbox
             ┌────────────────▼────────────────┐
             │ Platform projections, audit,   │
             │ billing ledger & observability │
             └─────────────────────────────────┘
```

The web and Android clients must never use privileged Firebase Admin credentials or query all tenant documents directly. They call the Admin API. The API validates identity and authorization on every request.

## 5. Application boundaries and proposed repository layout

Keep the current merchant app stable. Add new deployable surfaces without folding platform administration into merchant navigation.

```text
admin/
  web/                         # Universal Command Web (new)
  android/                     # Separate Android app (new)
functions/
  platform-admin.js            # Implemented Firebase Functions v2 Admin API
  platform-admin-core.js       # Implemented server-side role/permission core
services/
  platform-events/             # Event ingestion/projections (new, when needed)
  ai-data-analyst/             # Existing AI analyst; integrate through server APIs
infra/
  postgres/
    admin/                     # Platform-control-plane migrations (new)
  observability/               # Dashboards/alerts as code (new)
docs/
  UNIVERSAL_COMMAND_ARCHITECTURE.md
```

Suggested technology direction:
- Web: React + TypeScript, responsive component system, route-level authorization and adaptive theme tokens. Select the exact framework after checking repository CI/deployment conventions.
- Android: Kotlin + Jetpack Compose, separate applicationId, signing configuration, Firebase project/app registration and release pipeline. Reuse safe design primitives only; do not share merchant session state.
- API: first slice is a dedicated JavaScript module in the existing Node.js 22 Firebase Functions v2 service, using Firebase Admin SDK and server-side staff registry authorization. A separate REST service can be introduced later if operational scale or client interoperability requires it.
- Platform operational store: PostgreSQL for platform-owned entities, immutable billing/audit records and analytics projections when the deployment is provisioned. Do not silently move merchant source-of-truth data.
- Existing Firestore: continue serving the current merchant application until an explicitly tested migration is approved.

## 6. Identity, authorization and privileged operations

### Authentication
1. Staff signs in using Firebase Authentication (or a later enterprise identity provider).
2. Admin API verifies the Firebase ID token server-side, including issuer, audience, expiry and verified identity.
3. A server-managed platform staff registry determines active status, role, permissions and tenant-support grants.
4. High-risk actions require recent re-authentication and MFA/step-up verification.
5. Short-lived sessions, device/session revocation and anomaly detection are supported.

Do not treat a client-side email check or a hidden UI control as authorization. Existing email allowlisting can be retained only as a bootstrap/recovery mechanism while a server-managed staff registry and controlled custom-claim issuance are introduced.

### Platform roles
- Platform Owner: break-glass governance; dual approval for critical actions.
- Platform Administrator: platform configuration and operational management.
- Security Administrator: identity, sessions, security incidents and access reviews.
- Finance Administrator: plans, invoices, payment reconciliation and refunds.
- Support Agent: ticket management; no default access to private merchant records.
- Technical Operator: health, deployments and incident response.
- Auditor: read-only audit and compliance access.

Use permission-based authorization, not role-name checks scattered across handlers. Example permissions:
`platform.businesses.read`, `platform.businesses.suspend`, `platform.billing.read`, `platform.billing.refund`, `platform.security.sessions.revoke`, `platform.features.publish`, `platform.incidents.manage`, `platform.audit.read`.

### Sensitive action policy
- Every mutation records actor, action, target, reason, timestamp, request/correlation ID and before/after metadata (redacted).
- Destructive or financial operations require confirmation and idempotency keys.
- High-impact actions require two-person approval.
- Support access to tenant content is time-boxed, purpose-bound and explicitly audited.
- No arbitrary database console, silent impersonation, or unlogged tenant-data export.

## 7. Domain modules and service contracts

| Domain | Core responsibilities | Initial API surface |
|---|---|---|
| Overview | Platform KPIs and growth snapshots | `GET /v1/admin/overview` |
| Business directory | Search, status, plan and health metadata | `GET /v1/admin/businesses` |
| Business lifecycle | Suspend/reactivate with reason and approval | `POST /v1/admin/businesses/{id}/actions` |
| Subscription & revenue | Plans, entitlements, invoices, payments, renewals | `/v1/admin/billing/*` |
| System health | API/dependency health, sync lag, job failures | `GET /v1/admin/health` |
| Incidents | Incident lifecycle, ownership and postmortems | `/v1/admin/incidents/*` |
| Security | Staff, sessions, access reviews and alerts | `/v1/admin/security/*` |
| Feature management | Flags, targeting, staged rollout and rollback | `/v1/admin/features/*` |
| Release management | Versions, deployment metadata and rollout status | `/v1/admin/releases/*` |
| Support | Cases, assignment, SLA and scoped support grants | `/v1/admin/support/*` |
| Communication | Announcements and delivery status | `/v1/admin/announcements/*` |
| Audit | Append-only platform audit search and export | `GET /v1/admin/audit-events` |
| AI Copilot | Grounded, permission-filtered analytics and summaries | `/v1/admin/copilot/*` |

REST paths in the table are target contracts, not deployed routes. The first implementation currently exposes Firebase callable functions: `getPlatformAdminProfile`, `getPlatformOverview`, `listPlatformBusinesses` and `getPlatformHealth`. Use cursor pagination, bounded filters, response schemas, rate limits and consistent error envelopes.

## 8. Data ownership and multi-tenancy

### Platform-owned tables (proposed)
- `platform_staff`, `platform_roles`, `platform_permissions`, `platform_staff_sessions`
- `platform_business_registry` (minimal directory metadata and source identifiers)
- `subscription_plans`, `plan_entitlements`, `subscriptions`
- `billing_invoices`, `payment_attempts`, `payment_allocations`, `refund_requests`
- `platform_audit_events` (append-only)
- `platform_feature_flags`, `feature_rollout_rules`
- `platform_incidents`, `platform_health_snapshots`
- `support_cases`, `support_access_grants`
- `platform_announcements`, `notification_deliveries`
- `platform_event_inbox`, `projection_checkpoints`

Every tenant-related projection carries an immutable `business_id`; all queries enforce scope. PostgreSQL Row-Level Security is defense in depth, not a substitute for API authorization. Never put all tenant records into an unrestricted global admin query.

### Event-driven projections
Use a transactional outbox where the producer owns the transaction. Events include stable event ID, schema version, occurred-at timestamp, business ID, producer and correlation ID. Consumers are idempotent, retry safely, dead-letter poison events and expose lag metrics.

The admin analytics store contains only fields needed for platform operations. Avoid copying customer names, transaction line items or other sensitive merchant content when counts and aggregate metrics are sufficient.

### Billing integrity
Store money in integer minor units with explicit ISO currency. Keep invoice, payment attempt, settlement and refund states distinct. Do not infer successful payment from a client callback. Reconcile against verified provider webhooks and immutable ledger entries. Provider credentials remain server-side.

## 9. Health, observability and resilience

Instrument the Admin API and workers with:
- Request rate, latency percentiles, error rate and saturation.
- Dependency checks for Firebase/Auth/Firestore, PostgreSQL, queue and storage.
- Sync queue depth, oldest event age, retry rate and dead-letter count.
- Worker heartbeat and scheduled-job freshness.
- Deployment version and release health.
- Structured logs with PII/secret redaction, traces and correlation IDs.

Separate liveness from readiness. A health page must display measured timestamps and stale-data state; it must not present cached values as live. Alert routing includes severity, deduplication, acknowledgement, owner, runbook and incident timeline.

## 10. Adaptive design system

One design system supports light and dark themes using semantic tokens:
- `surface`, `surface-elevated`, `text-primary`, `text-muted`, `border`
- `status-success`, `status-warning`, `status-critical`, `accent`
- Typography, spacing, radius, elevation and focus-ring tokens.

Desktop uses a persistent navigation rail/sidebar, dense data tables, command search and multi-panel investigation layouts. Mobile prioritizes alerts, approvals, business lookup and incident actions. Theme selection follows system preference by default with an explicit user override. Never encode status by color alone; include labels/icons and accessible contrast.

## 11. AI Admin Copilot safety and grounding

The Copilot is an analytics assistant, not an unrestricted database agent.
- It calls allowlisted, typed analytics tools through the Admin API.
- It inherits the operator's permissions and business-data scopes.
- Answers show the data window, freshness timestamp and source metrics.
- It may draft an action but cannot execute high-impact changes without explicit approval.
- Prompt injection in support tickets, imported files and business content is treated as untrusted input.
- Sensitive personal and financial details are minimized or masked.
- Every tool invocation and approved action is audited.

Start with deterministic metrics and summaries before adding forecasting. Forecasts must expose assumptions, confidence and historical evaluation.

## 12. Delivery sequence and acceptance gates

### Stage 0 — Architecture and safeguards
- Approve this boundary and data ownership model.
- Record existing admin screen and allowlist behavior.
- Define threat model, role-permission matrix, OpenAPI conventions and data retention.
- Decide deployment environments and secret management.

**Gate:** no merchant workflows or tenant rules are weakened.

### Stage 1 — Admin API foundation
- Separate service, token verification, platform staff registry and RBAC middleware.
- Append-only audit events, request IDs, rate limits and security tests.
- Read-only health and overview endpoints with fixture-backed tests.

**Gate:** unauthenticated, inactive and underprivileged users are denied server-side.

### Stage 2 — Web console foundation
- Separate web app, adaptive design tokens, login/session flow.
- Overview, business directory and audit explorer using API-only data.
- Loading, empty, stale and error states.

**Gate:** no direct privileged Firestore access from browser code.

### Stage 3 — Android companion foundation
- Separate application identity and Firebase registration.
- Secure session handling, adaptive Compose UI and push alerts.
- Read-only overview/business lookup and approval inbox.

**Gate:** app can be released independently from merchant POS.

### Stage 4 — Platform operations
- Business lifecycle, subscription ledger, feature flags, announcements and support.
- Dual approval for financial/destructive operations.
- Event projections, reconciliation and operational dashboards.

**Gate:** idempotency, audit coverage and rollback/recovery tests pass.

### Stage 5 — Intelligence and scale
- AI Copilot, forecasting, cohort analytics and capacity planning.
- Load tests for expected growth, queue replay and disaster recovery drills.

**Gate:** measured SLOs and tested recovery objectives are approved before production launch.

## 13. Non-goals and explicit safeguards

- Do not replace the offline-first merchant data layer.
- Do not expose platform credentials in either client.
- Do not make Firestore rules more permissive to make admin screens work.
- Do not assume a 300-business limit; design for horizontal growth and verify with load tests.
- Do not claim real-time health, payment status or AI predictions without measured sources.
- Do not silently impersonate merchants or inspect tenant records without scoped authorization.

## 14. Definition of architecture complete

Architecture is ready for implementation when:
1. Web, Android and API ownership boundaries are agreed.
2. Admin identity and permission model is reviewed.
3. Platform-owned data schema and event contracts are approved.
4. Existing Firestore/merchant data remains protected.
5. OpenAPI baseline and threat model are reviewed.
6. Deployment, secrets, backup and observability owners are assigned.
7. CI checks can test API authorization, tenant isolation, idempotency and audit coverage.


## 15. Implementation update (2026-12-03)

The first read-only Admin API slice is now committed on `feature/universal-command-architecture` in the existing Firebase Functions v2 runtime. It includes server-side staff registry authorization, a fixed role/permission catalog, bounded business-directory pagination, privacy-minimized health/overview responses and append-only audit writes. See `docs/UNIVERSAL_COMMAND_ADMIN_API.md` for the exact contracts and limitations. No deployment or production staff provisioning has been performed.
