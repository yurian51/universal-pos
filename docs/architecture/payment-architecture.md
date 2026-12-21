# Payment & Fiscalization Architecture (Tanzania Focus)

## Non-Negotiable Integrity Rules
- **Zero Fake Confirmations:** Never mark mobile money, card, or bank payments as `CONFIRMED` without verified provider callback/reconciliation or explicit cashier manual cash recording.
- **Integer Minor-Unit Arithmetic:** All amounts (`subtotalMinor`, `discountMinor`, `taxMinor`, `totalMinor`, `paidMinor`, `balanceMinor`) avoid floating-point rounding drift.
- **Distinct Statuses:** `CONFIRMED`, `PENDING_VERIFICATION`, `FAILED`, `RECONCILIATION_REQUIRED`, `CANCELLED` (enforced in `firestore.rules:850`).

## Supported Methods & Honest Readiness
| Method | Code Status | External Prerequisite |
| --- | --- | --- |
| Cash / Customer Credit / Partial / Split | `IMPLEMENTED_AND_VERIFIED` | None (works offline) |
| M-Pesa (`MPESA`) | `PARTIAL` (`MpesaBusinessHubScreen.kt` manual/ref reconciliation) | Vodacom M-Pesa OpenAPI + server webhook |
| Airtel Money / Mixx by Yas / HaloPesa / AzamPesa | `PROVIDER_REQUIRED` (schema enum ready in `firestore.rules:848`) | Merchant API contracts + webhook verification |
| Bank Transfer / Card / Stripe / PayPal / Fimipay | `PROVIDER_REQUIRED` | Certified acquirer SDK + server reconciliation |
| **TRA EFD / VFD** | `PROVIDER_REQUIRED` (`TRA-01..03` compliance checklist) | TRA VFD/EFDMS API certification, electronic signature & GCN QR rendering |
