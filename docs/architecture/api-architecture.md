# API & Integration Architecture

## 1. Verified Firebase Callable Cloud Functions (`functions/` — 17 Functions)

### `functions/index.js` (11 callables)
1. `setManagerOverridePin` — Hashes manager PIN & deletes legacy plaintext `managerOverridePin`.
2. `verifyManagerOverridePin` — Lockout-enforced (15-min) PIN verification.
3. `listMyBusinessIds` — Active verified membership discovery via `collectionGroup("members")`.
4. `getMyAccountPortalOverview` — Account overview + `platform_releases/android` info.
5. `reservePromoUse` — Transactional promo redemption reservation.
6. `releasePromoUse` — Releases unused promo reservation.
7. `previewCheckout` — Server-side checkout totals preview.
8. `completeCashSale` — Server-validated cash sale completion.
9. `reviewTrustCase` — Trust KYC/KYB case review action.
10. `runTrustProviderCheck` — Provider verification hook.
11. `submitTrustDataSubjectRequest` — PDPC/data-subject request submission.

### `functions/platform-admin.js` (6 callables)
12. `startSupportSession` — Issues time-boxed, revocable support read session.
13. `endSupportSession` — Revokes active support session.
14. `getPlatformAdminProfile`
15. `getPlatformOverview`
16. `listPlatformBusinesses`
17. `getPlatformHealth`

## 2. External Gateway Client (Android → Cloud Run)
- `UpesiSmsGatewayClient.kt` (OkHttp client): expects a server-side Cloud Run gateway so **UpesiSMS API keys never reside in the APK**. Live gateway deployment URL & credentials are external prerequisites.

## 3. Companion OpenAPI Contract
- `infra/openapi.yaml` (45 KB): **Proposed draft** for optional companion API service, not active runtime.
