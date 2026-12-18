# UPESI SMS Cloud Run Gateway & Upstream API Reference

## Cloud Run Backend Routes (`/universal_pos/backend/`)
All routes require `Authorization: Bearer <Firebase ID Token>` and valid active business membership + corresponding `PosPermission` (except `/healthz` and `/readyz`).

| Method | Path | Required Permission | Purpose |
| :--- | :--- | :--- | :--- |
| `GET` | `/healthz` | Public (Health probe) | Liveness check |
| `GET` | `/readyz` | Public (Readiness probe) | Readiness + Firestore/Vault sanity |
| `GET` | `/api/v1/sms/settings?businessId=...` | `SMS_VIEW` or `SMS_MANAGE_SETTINGS` | Fetch masked connection state & defaults |
| `POST` | `/api/v1/sms/connect` | `SMS_MANAGE_SETTINGS` | Validate key via UPESI `/v1/me` & store encrypted key |
| `POST` | `/api/v1/sms/disconnect` | `SMS_MANAGE_SETTINGS` | Remove encrypted tenant key & disable gateway |
| `GET` | `/api/v1/sms/balance?businessId=...` | `SMS_VIEW` or `SMS_VIEW_REPORTS` | Proxy UPESI `GET /v1/account/balance` |
| `GET` | `/api/v1/sms/sender-ids?businessId=...` | `SMS_VIEW` or `SMS_MANAGE_SENDER_IDS` | Proxy UPESI `GET /v1/sender-ids` |
| `POST` | `/api/v1/sms/send` | `SMS_SEND` | Idempotent single SMS send (checks `reference`) |
| `POST` | `/api/v1/sms/bulk` | `SMS_SEND_BULK` | Batch dispatch with TZ E.164 validation & dedupe |
| `GET` | `/api/v1/sms/history/:id/refresh-status?businessId=...` | `SMS_VIEW` | Query UPESI `GET /v1/sms/{id}` and update status |
| `POST` | `/api/v1/sms/otp/send` | `SMS_SEND` | Trigger UPESI OTP send (returns `otp_id` only) |
| `POST` | `/api/v1/sms/otp/verify` | `SMS_SEND` | Verify OTP via UPESI `POST /v1/otp/verify` |

## Upstream UPESI SMS Endpoints Used (`https://upesisms.com/ai.md`)
- `GET /v1/me` — Verify API key & account status
- `GET /v1/account/balance` — Fetch live SMS credits balance
- `GET /v1/sender-ids` — List approved Sender IDs
- `POST /v1/sms/send` — Send single SMS with `to`, `message`, optional `sender_id` and `reference`
- `POST /v1/sms/bulk` — Send bulk SMS campaign
- `GET /v1/sms/{id}` / `GET /v1/sms/status` — Delivery status reconciliation
- `POST /v1/otp/send` & `POST /v1/otp/verify` — Server-managed OTP workflows

## Error Mapping
- `503 sending_paused` -> Backend maps to `503` with `code: "sending_paused"`; Android moves record to `AWAITING_RETRY` with 5-minute backoff (`nextAttemptEpochMs`) and sets `sendingPaused = true` without crashing.
- `402` -> Mapped to `INSUFFICIENT_CREDITS`; record marked `FAILED` for operator top-up.
- `422` -> Validation error (bad Tanzania E.164 phone or > 5 SMS parts).
- `429` -> Rate limited; Android schedules exponential retry preserving the original `reference`.
