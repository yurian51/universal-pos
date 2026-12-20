# FimiPay Payment Gateway — Architecture, API Specification & Production Guide

**Project:** Universal POS (`space.altavox.universalpos`)
**Integration:** FimiPay Payment Gateway
**Documentation Authority:** `https://docs.fimipay.com/docs/#getting-started`
**Status:** Architecture & Integration Layer Implemented (live merchant credentials and authenticated OpenAPI route pack required before enabling live funds).

---

## 1. Documentation Authority Audit: VERIFIED vs UNVERIFIED

Full interactive endpoint schemas inside FimiPay's merchant portal sit behind authenticated access and are not publicly indexed. Universal POS **never invents undocumented provider endpoints or silently treats unverified API shapes as confirmed**.

### VERIFIED (Publicly documented at `docs.fimipay.com`)
| Item | Verified Fact |
|---|---|
| API Version | `1.0` |
| Unified Base URL | `https://fimipay.com/api/v1` (shared between test and production) |
| Environment Selection | Driven by secret key prefix: `sk_test_...` (sandbox, supports `test_outcome`: `pending` / `success` / `failed`, no real money or USSD push) vs `sk_live_...` (live funds after merchant verification) |
| Authentication Model | Server-to-server secret key sent on every request; **must never be shipped inside Android APKs, frontend code, or client storage** |
| Documented Workflows | Create Payment (mobile money push / hosted checkout), Order Status Inquiry, Create Payout (bank / mobile wallet), Payout Status, Webhook delivery with signature verification |
| Listed Tanzania Rails | M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, Instant Bank Transfer, Local Cards (still gated per-merchant by live capability flags) |

### UNVERIFIED (Pending authenticated FimiPay dashboard OpenAPI / live key verification)
All paths, headers, and programmatic capabilities below are **configurable via backend environment variables** and **disabled by default** in capability flags until verified against the merchant's live FimiPay portal:

| Item | Configurable Env Var | Default Value | Status |
|---|---|---|---|
| Create Payment sub-path | `FIMIPAY_PATH_CREATE_PAYMENT` | `/payments` | `UNVERIFIED` |
| Hosted Checkout sub-path | `FIMIPAY_PATH_HOSTED_CHECKOUT` | `/checkout/sessions` | `UNVERIFIED` |
| Order Status sub-path | `FIMIPAY_PATH_PAYMENT_STATUS` | `/payments/{reference}` | `UNVERIFIED` |
| Payment Link sub-path | `FIMIPAY_PATH_PAYMENT_LINK` | `/payment-links` | `UNVERIFIED` |
| Refund sub-path | `FIMIPAY_PATH_REFUND` | `/payments/{reference}/refunds` | `UNVERIFIED` |
| Payout sub-path | `FIMIPAY_PATH_PAYOUT` | `/payouts` | `UNVERIFIED` |
| Payout Status sub-path | `FIMIPAY_PATH_PAYOUT_STATUS` | `/payouts/{reference}` | `UNVERIFIED` |
| Settlements / Balance sub-path | `FIMIPAY_PATH_SETTLEMENTS` | `/settlements` | `UNVERIFIED` |
| Auth Header Style | `FIMIPAY_AUTH_HEADER_STYLE` | `bearer` (`Authorization: Bearer sk_...`) vs `x-api-key` | `UNVERIFIED` |
| Webhook Signature Header | `FIMIPAY_WEBHOOK_SIGNATURE_HEADER` | `x-fimipay-signature` | `UNVERIFIED` |
| Webhook Timestamp Header | `FIMIPAY_WEBHOOK_TIMESTAMP_HEADER` | `x-fimipay-timestamp` | `UNVERIFIED` |
| Programmatic Refund API | Capability flag `refundEnabled` | `false` (manual evidence-backed fallback active) | `UNVERIFIED` |
| Programmatic Payout API | Capability flag `payoutEnabled` | `false` | `UNVERIFIED` |
| Settlement Reporting API | Capability flag `settlementReportingEnabled` | `false` (manual ledger entry & reconciliation active) | `UNVERIFIED` |

---

## 2. End-to-End Architecture

```
Android (Universal POS)                         Backend (Cloud Run Express 5)                  FimiPay API v1
───────────────────────                         ─────────────────────────────                  ──────────────
PosDialogs / FimiPayHubScreen
  │  (zero secret keys on device)
  ▼
FimiPayViewModel
  │
  ▼
FimiPayRepository ──► Room v29 (7 tables)
  │                     - fimipay_configs
  │                     - fimipay_transactions
  │                     - fimipay_attempts
  │                     - fimipay_webhook_events
  │                     - fimipay_refunds
  │                     - fimipay_settlements
  │                     - fimipay_audit_logs (SHA-256 hash chain)
  │
  ├──► AccountingEngine (balanced double-entry)
  │       - 1022 FimiPay Clearing Account (ASSET, DEBIT)
  │       - 6050 Payment Processing Fees (EXPENSE, DEBIT)
  │       - 1020 Bank & Mobile Money Clearing (settlement target)
  │       - 1200 Accounts Receivable (debt settlement credit)
  │
  ├──► FimiPaySyncWorker (WorkManager exponential backoff)
  │
  └──► FimiPayBackendClient (Firebase ID Token + X-Business-Id + Idempotency-Key)
                │
                ▼ HTTPS
         /api/v1/payments/fimipay/*  ──► authorizePayment(RBAC)
                                           │
                                           ▼
                                     FimiPayService ──► cryptoVault (AES-256-GCM)
                                           │
                                           ├──► FimiPayStore (Firestore / Postgres / InMemory)
                                           │
                                           └──► FimiPayClient ──► https://fimipay.com/api/v1
                                                                      (sk_test_ / sk_live_ server-only)
         /api/v1/webhooks/fimipay/:businessId
           ├── rawBody HMAC-SHA256 verification (crypto.timingSafeEqual)
           ├── replay window & event deduplication
           ├── merchant/amount/currency validation
           └── triggers authoritative server-side status verification BEFORE SUCCEEDED
```

---

## 3. 12-State Transaction Machine

```
DRAFT
  └─► PENDING_INITIATION
        ├─► INITIATED ───────────────► AWAITING_CUSTOMER_ACTION
        ├─► AWAITING_CUSTOMER_ACTION ─► PROCESSING
        ├─► PROCESSING ──────────────► SUCCEEDED | FAILED | CANCELLED | EXPIRED | REQUIRES_REVIEW
        ├─► FAILED / CANCELLED / EXPIRED (terminal unless new intent)
        ├─► REQUIRES_REVIEW ─────────► SUCCEEDED | FAILED | REFUNDED | PARTIALLY_REFUNDED
        └─► SUCCEEDED
              ├─► PARTIALLY_REFUNDED ─► REFUNDED
              └─► REFUNDED (terminal)
```

**Critical Financial Invariants:**
1. Initiation HTTP `200`/`201` NEVER transitions a transaction to `SUCCEEDED`.
2. Offline / queued operations stay in `DRAFT` or `PENDING_INITIATION` and NEVER mark sales or debts as paid.
3. Unknown provider status strings ALWAYS map to `REQUIRES_REVIEW`.
4. Webhooks NEVER blindly settle a transaction — they record the verified event and trigger an authoritative status verification check before posting `SUCCEEDED`.
5. Posted financial records cannot be deleted or amount-mutated.
6. Customer debt balance is only reduced after a verified `SUCCEEDED` payment event.

---

## 4. Double-Entry Accounting Mapping

| Event | Debit Account | Credit Account | Notes |
|---|---|---|---|
| Sale Payment Collection | `1022` FimiPay Clearing | `4000` Sales Revenue (+ `2100` VAT if applicable) | Not posted to Cash (`1010`) |
| Customer Debt Repayment | `1022` FimiPay Clearing | `1200` Accounts Receivable | Only after verified `SUCCEEDED` |
| Gateway Processing Fee | `6050` Payment Processing Fees | `1022` FimiPay Clearing | Recorded when provider fee is known |
| Settlement / Payout to Bank | `1020` Bank & Mobile Money | `1022` FimiPay Clearing | Reduces clearing balance |
| Refund / Reversal | `4000` Sales Revenue (or `1200` AR) | `1022` FimiPay Clearing | Capped at remaining refundable amount |

---

## 5. RBAC Permissions

| Permission | Owner / Super Admin / Admin | Finance Manager / Accountant | Branch Manager / Manager | Cashier / Salesperson | Auditor |
|---|---|---|---|---|---|
| `FIMIPAY_VIEW` | Yes | Yes | Yes | Yes | Yes |
| `FIMIPAY_INITIATE_PAYMENT` | Yes | No | Yes | Yes | No |
| `FIMIPAY_VERIFY_TRANSACTION` | Yes | Yes | Yes | No | No |
| `FIMIPAY_REQUEST_REFUND` | Yes | Yes | Yes | No | No |
| `FIMIPAY_APPROVE_REFUND` | Yes | Yes | No | No | No |
| `FIMIPAY_MANAGE_SETTLEMENTS` | Yes | Yes | No | No | No |
| `FIMIPAY_EXPORT_AUDIT` | Yes | Yes | No | No | Yes |
| `FIMIPAY_MANAGE_SETTINGS` | Yes | No | No | No | No |

---

## 6. Merchant Dependencies & Production Onboarding Checklist

Before switching from `sandbox` to `production`:
1. Verified FimiPay merchant account and approved live rails (M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, Bank, Cards).
2. Download the authenticated OpenAPI/endpoint pack from FimiPay's dashboard and confirm the exact values for every `UNVERIFIED` env var listed in Section 1.
3. Configure `FIMIPAY_SECRET_KEY` (`sk_test_...` for staging, `sk_live_...` for production) and `FIMIPAY_WEBHOOK_SECRET` in backend Secret Manager / Cloud Run environment (NEVER in Android APK or git).
4. Set `FIMIPAY_ENCRYPTION_MASTER_SECRET` (32+ bytes high entropy) in backend environment for AES-256-GCM tenant config encryption.
5. Configure the FimiPay webhook URL to `https://<your-backend-host>/api/v1/webhooks/fimipay/<businessId>`.
6. Run an end-to-end sandbox verification (`test_outcome=success`, `pending`, `failed`) including replay webhook test, amount mismatch test, partial debt payment, and refund reversal.
7. Enable only verified capabilities (`mobileMoneyPushEnabled`, `hostedCheckoutEnabled`, `refundEnabled`, etc.) in `Settings → Payment Providers → FimiPay`.

---

## 7. Security Assessment

- **Secret Isolation:** `sk_live_` / `sk_test_` and webhook secrets live exclusively on the backend, encrypted at rest with AES-256-GCM scoped per business (`fimipay:${businessId}`).
- **Raw-Body HMAC:** Webhook handler uses `express.json({ verify })` to preserve exact raw request bytes, computes HMAC-SHA256, and compares with `crypto.timingSafeEqual`.
- **Replay Protection:** Rejects webhook payloads outside configurable timestamp tolerance (default 5 minutes) and deduplicates event IDs durably.
- **No `test_outcome` in Production:** Backend client rejects any `test_outcome` field when `environment === 'production'` or key starts with `sk_live_`.
- **Tamper-Evident Audit Trail:** Android `fimipay_audit_logs` records are chained via `AuditHashChain` (SHA-256 previous hash linking).
- **Idempotency:** Payment initiation requires an `Idempotency-Key` header and persists a unique key per transaction intent to eliminate duplicate charges on retries or offline reconnects.

---

## 8. Rollback Plan

1. Set `enabled = false` in `Settings → Payment Providers → FimiPay` (or remove `FIMIPAY_SECRET_KEY` on backend) to immediately halt new initiations without dropping historical records.
2. Existing cash, manual mobile money, bank, card, and Daraja integrations remain completely independent and unaffected.
3. Room schema migration `28 → 29` is strictly additive (`CREATE TABLE IF NOT EXISTS` for 7 new tables) and never mutates or drops existing v28 tables.
4. Any pending FimiPay intents remain safely inspectable for manual reconciliation until resolved.
