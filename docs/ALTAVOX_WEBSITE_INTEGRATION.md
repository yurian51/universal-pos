# Altavox Website ↔ Universal POS Integration Contract

**Status: design/implementation boundary — not a live service.**  
The Android client currently persists operational data in Room and synchronizes through Firebase/Firestore and its configured outbox. The PostgreSQL companion REST API described by `infra/openapi.yaml` is explicitly marked as not implemented/deployed. Do not point the public website at the placeholder `api.universalpos.example`.

## Intended topology

```
Altavox public website / authenticated merchant portal
             │ HTTPS, Firebase ID token or scoped server credential
             ▼
Universal POS Companion API (Node/TypeScript, port 8080)
             │ tenant-scoped transactions + RLS
             ▼
PostgreSQL 16  ── Redis (optional queues/cache)
             ▲
             │ idempotent sync / outbox
Universal POS Android app (Room offline queue + Firestore)
```

The browser must never connect directly to PostgreSQL, Redis, Firestore Admin, or a POS device. The website may only call the API gateway. Keep server secrets in deployment environment variables.

## Website capabilities, phased

1. **Public product page:** describe features, download/demo/contact links, and clearly label integrations as planned/configured/live based on deployment evidence.
2. **Merchant account linking:** Firebase-authenticated user initiates linking; backend verifies identity and tenant membership, then issues a revocable scoped connection. Never accept a client-supplied businessId as authorization.
3. **Read-only commerce portal:** product catalogue, stock availability, and sales summaries. Use branch/business scoping and pagination.
4. **Order intake:** website sends order intent with an idempotency key. API validates prices and stock server-side; POS records a pending online order, not a completed sale/payment.
5. **Payment confirmation:** only verified provider callbacks can mark paid; signed webhook, constant-time signature comparison, replay protection, exact currency/amount checks, and unique provider reference. Website return URLs are not proof of payment.
6. **Outbox/webhooks:** transactional outbox with delivery attempts, event IDs, timestamp, signature, retry/backoff, and replay-safe consumer. No dual-write from UI.

## Contract conventions

- Base path: `/api/v1` (deployment-specific; no production URL currently published).
- Authentication: verified Firebase ID token or platform JWT; short-lived credentials and least-privilege scopes.
- Tenant context: server-derived after membership authorization. `X-Business-Id` is a selector only, never authorization.
- Financial values: integer minor units, currency explicit (TZS default configuration), no floating-point arithmetic.
- Mutations: `Idempotency-Key` mandatory; duplicate key + same payload returns original result; conflicting payload returns 409.
- Stock: never trust cached browser stock for checkout; reserve/commit atomically in API/database.
- Errors: stable machine-readable `code`, human `message`, trace/correlation ID; no stack traces or secrets.
- Audit: record actor, tenant, action, entity, request ID, timestamp; redact PII and payment secrets.

## Required API surface before claiming the connection is live

- `GET /health` and `GET /ready` (readiness checks DB and required dependencies)
- `GET /v1/catalog/products`, `GET /v1/inventory/availability`
- `POST /v1/website/orders`, `GET /v1/website/orders/{id}`
- `POST /v1/merchant/link` / revoke connection
- `GET /v1/merchant/summary`
- webhook registration/verification and outbox delivery endpoints
- documented pagination, rate limits, scopes, tenant RLS, idempotency and audit tests

These are requirements for the companion service, not claims that those routes currently exist. The existing `infra/openapi.yaml` is a target contract and contains a placeholder server.

## Release gate

Before production linking: implement API service and auth middleware; align OpenAPI paths and DTOs with Kotlin/Room/Firebase domain models; migrate/validate PostgreSQL schema and RLS; add contract tests, replay/idempotency tests, tenant-isolation tests, rate limiting, secret rotation, backup/restore test; deploy API and publish real base URL; configure website environment variables; run end-to-end catalog/order tests against staging; only then display **Connected** in UI.

## Environment variables (server-side only)

- `UNIVERSAL_POS_API_BASE_URL` — actual deployed HTTPS API origin
- `UNIVERSAL_POS_CLIENT_ID` — integration identity
- `UNIVERSAL_POS_CLIENT_SECRET` — secret store reference/value, never NEXT_PUBLIC
- `UNIVERSAL_POS_WEBHOOK_SECRET` — secret used for signature verification/rotation

Do not configure these with placeholder/example URLs in production.
