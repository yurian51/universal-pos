# Universal POS — n8n Automation Ecosystem & Global i18n/l10n Integration Guide

**Developer:** Altavox Tech | **Product:** Universal POS Ultimate Enterprise

---

## 1. Architecture Overview

- **External Orchestration:** Self-hosted n8n (single-node or PostgreSQL + Redis queue mode) or n8n Cloud connected via TLS HTTPS (`/api/v1/*`, `/webhook/*`, `/webhook-test/*`).
- **Authoritative POS Core:** All financial ledgers, Room offline queues, inventory deductions, RBAC enforcement, and payment verification remain authoritative inside Universal POS — n8n unavailability or failure never blocks offline checkout.
- **Transactional Outbox (`outbox_events`):** Events (`sale.completed`, `payment.confirmed`, `inventory.low_stock`, `language.translation_missing`, etc.) are persisted locally, deduplicated by `(organizationId, correlationId)`, dispatched with HMAC-SHA256 headers, retried up to `maxRetries`, quarantined to `DEAD_LETTER`, and manually replayable.

---

## 2. Deployment Options

### Option A — Single-Node (Small Installations)
```bash
cd infra/n8n
cp .env.n8n.example .env.n8n
docker compose --env-file .env.n8n -f docker-compose.n8n.single.yml up -d
```

### Option B — Scalable Queue Mode (PostgreSQL + Redis + Workers + Dedicated Webhook)
```bash
cd infra/n8n
cp .env.n8n.example .env.n8n
docker compose --env-file .env.n8n -f docker-compose.n8n.yml up -d --scale n8n-worker=3
```

### Import All 22 Production Workflows
```bash
docker exec -i upos_n8n_main n8n import:workflow --separate --input=/opt/upos-workflows
```

---

## 3. Connecting Universal POS & Testing

1. Open **n8n Automation -> Credentials** in Universal POS.
2. Select **Self-Hosted Docker / VM** or **n8n Cloud**, enter your `https://` Base URL, n8n API key, and Webhook HMAC-SHA256 signing secret (all secrets are encrypted at rest via `AndroidKeystoreVault` and never exposed to logs/UI).
3. Tap **Save Encrypted Credentials & Test Connection** to verify `GET /api/v1/workflows?limit=1` and load live workflows & executions.
4. Use **Test Webhook** (`/webhook-test/<slug>`) during validation and switch to **Production Webhook** (`/webhook/<slug>`) before live store rollout.

---

## 4. Security, Multi-Tenancy & Payment Callback Rules

- **HMAC-SHA256 & Replay Window:** Signed headers `X-UPOS-Signature-256`, `X-UPOS-Timestamp` (300s max skew), `X-UPOS-Nonce` (single-use cache), and `X-UPOS-Organization-Id`.
- **PII & Card Redaction:** Passwords, PINs, CVV, card numbers, tokens, and secrets are replaced with `[REDACTED]`; phones, emails, and TINs are masked before emission.
- **Payment Provider Verification:** Independent adapters for **M-Pesa Daraja API**, **Airtel Money**, **Mixx by Yas**, **HaloPesa**, **AzamPesa**, and **Bank Integrations** strictly reject unsigned, tampered, cross-tenant, amount-mismatched, or unqueried callbacks — never confirming a settlement from an unverified webhook.

---

## 5. Global i18n/l10n & Multi-Country Compliance

- **AI Governance Guardrail:** AI-suggested translations enter `AI_SUGGESTED` and **cannot** be published until human-reviewed (`APPROVED`), unless an organization admin explicitly opts into `allowAiAutoPublish = true` (with placeholder validation still enforced).
- **Multi-Country Profiles:** Supports Tanzania (`TZ`, TRA VFD 18%), Kenya (`KE`, KRA eTIMS 16%), Uganda (`UG`, URA EFRIS 18%), Rwanda (`RW`, RRA EBM 18%), UAE (`AE`, FTA 5%, Arabic RTL), UK (`GB`, HMRC MTD 20%), and US (`US`, tax-exclusive).

---

## 6. Backup & Recovery

- **Backup:** `./infra/n8n/scripts/backup-n8n.sh ./backups` (creates PostgreSQL custom dump, full workflow JSON export, and `SHA-256` manifest).
- **Restore:** `./infra/n8n/scripts/restore-n8n.sh ./backups/n8n_db_<timestamp>.dump`.
