# UPESI SMS Setup Guide

## Prerequisites
1. An active **UPESI SMS** account (`https://upesisms.com`) with an API key (`usms_live_...` or sandbox key) and approved Sender ID(s).
2. A deployed **Cloud Run SMS Gateway** instance built from `universal_pos/backend/` (see `docs/deployment/GOOGLE_CLOUD_RUN_SMS.md`).
3. A Firebase user account with `SMS_MANAGE_SETTINGS` permission (Business Owner, Admin, or Manager).

## Connecting Inside Universal POS (Android)
1. Navigate to **SMS Center -> Connect UPESI** (or **Settings -> Integrations -> Open UPESI SMS Setup** / **Settings -> Business OS -> Configure UPESI Cloud SMS Gateway**).
2. Enter your Cloud Run HTTPS service URL (e.g. `https://universal-pos-sms-prod-xxxx.a.run.app`).
3. Choose key mode:
   - **Own UPESI API Key:** Paste your UPESI key once and tap **Save & Verify Live**. The Android app sends it over TLS with your Firebase ID token to `POST /api/v1/sms/connect`, where the Cloud Run service verifies it against `GET /v1/me` & `GET /v1/sender-ids`, encrypts it using AES-256-GCM, and returns only a masked key preview (`usms_liv...xxxx`).
   - **Platform-Managed Key:** Enable **Use Platform-Managed UPESI Account** to route requests through the backend Secret Manager `UPESI_SMS_API_KEY`.
4. Select your default approved **Sender ID** (1–11 alphanumeric characters).
5. Use **Send Live Test SMS** to verify Tanzania phone delivery (`07XXXXXXXX` / `255XXXXXXXXX`).

## Configuring Automation Rules & Templates
- Open **SMS Center -> Templates & Rules**:
  - Enable/pause automatic triggers (`DEBT_REMINDER`, `PAYMENT_CONFIRMATION`, `SALES_RECEIPT`, `INVOICE_NOTIFICATION`, `LOW_STOCK_ALERT`, `SECURITY_ALERT`).
  - Configure per-customer cooldown minutes, EAT quiet hours (`21:00–07:00`), and optional manager phone override for operational alerts.
  - Customize EN/SW copy or restore factory defaults. System-protected `OTP` templates cannot be deleted.
