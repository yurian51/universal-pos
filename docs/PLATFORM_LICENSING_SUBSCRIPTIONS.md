# Universal POS Licensing & Subscriptions

## Scope delivered

The Firebase Functions service provides the first secure server-side licensing layer:

- Free, Pro and Enterprise feature catalogues (feature names only; prices are intentionally not invented).
- Platform-admin-only issuance of a one-time license key after payment has been independently verified.
- SHA-256 storage of license keys; the raw key is returned to the administrator only once.
- Account-bound activation and device-limit enforcement.
- Subscription status and entitlement lookup for signed-in users.
- Device deactivation.
- Idempotency protection for payment references so one reference cannot issue multiple licenses.
- Admin issuance audit events in `platform_admin/control_center/audit_events`.

## Callable Functions

All functions are deployed from `functions/index.js` in `us-central1`.

| Callable | Access | Purpose |
| --- | --- | --- |
| `listSubscriptionPlans` | Verified account | Returns plan feature catalogues and device limits |
| `issuePlatformLicense` | Verified platform-admin allowlist only | Issues a license for a named Firebase UID after payment confirmation |
| `activatePlatformLicense` | Verified account matching the assigned UID | Redeems a key and activates the current device |
| `getMyPlatformSubscription` | Verified account | Returns current entitlement and active device count |
| `deactivatePlatformLicenseDevice` | Verified account | Deactivates one of the account's devices |

### Issue a license

Only the existing platform administrator email allowlist is accepted. The admin supplies:

- `targetUid`: Firebase Authentication UID of the purchaser.
- `planId`: `PRO` or `ENTERPRISE`.
- `durationDays`: 1–1095.
- `maxDevices`: 1–20.
- `paymentReference`: unique provider transaction reference.

The endpoint does **not** accept a client-supplied `paid: true` flag. The administrator must confirm settlement using the provider's trusted merchant portal or verified settlement report before issuing. The payment reference is reserved transactionally to prevent duplicate issuance.

The returned key must be shown/copied at issuance time and delivered securely to the purchaser. Only its SHA-256 hash is stored in Firestore.

### Activate a license

The authenticated UID must match the UID to which the key was issued. The app supplies a locally generated opaque installation ID (16–128 characters) and optional device label. The server enforces the configured device cap transactionally.

A device ID should be generated once per app installation and stored in app-private storage. Do not use IMEI, serial number, phone number, advertising ID or other hardware tracking identifiers.

## Firestore server data

These collections are accessed through Firebase Admin SDK from Cloud Functions, not directly by client apps:

- `platform_license_keys/{sha256}`: assigned UID, plan, term, device cap and redemption state. Never stores the raw key.
- `platform_payment_references/{sha256}`: one-time payment-reference reservation.
- `platform_subscriptions/{uid}`: current entitlement, feature list, status and expiry.
- `platform_subscriptions/{uid}/devices/{deviceId}`: active device registrations.

Client-side Firestore access to these collections should remain denied. Clients should call the callable endpoints.

## Plan feature catalogue

- **FREE**: POS core, basic inventory and basic reports.
- **PRO**: POS, inventory, accounting, advanced reports, multi-user and backup export.
- **ENTERPRISE**: Pro features plus multi-branch, API access and priority support.

These are initial entitlement identifiers, not final commercial terms. Set final feature policy, prices, billing cycles, taxes and renewal rules before selling plans.

## Payment integration status — not live yet

This release does not connect M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa, bank or card merchant APIs. It does not create a payment request, receive a provider webhook, or automatically mark an order paid. License issuance is deliberately restricted to an administrator after independently confirming payment.

Before enabling automated sales, implement each provider adapter with:
1. Merchant credentials stored only in server-side secret management.
2. A server-created payment order and unique merchant reference.
3. Provider-specific callback signature/authentication and amount/currency/reference validation.
4. Idempotent settlement processing and reconciliation.
5. Automatic license issuance only after a trusted successful settlement event.

Never unlock Pro based on a screenshot, client callback, locally edited Firestore document or unverified payment status.

## Remaining client integration

The Android and Flutter clients still need to:
- Generate and persist an app-installation UUID.
- Call `getMyPlatformSubscription` after sign-in and refresh it after activation.
- Add a license activation and device-management screen.
- Gate Pro/Enterprise capabilities from the returned server entitlement.
- Cache the last verified entitlement for offline use with a bounded grace policy; do not treat a local boolean as proof of payment.
- Refresh entitlement on reconnect and handle expiry gracefully.

Until that client work and provider adapters are completed, this is a backend licensing foundation, not a fully launched paid-subscription product.
