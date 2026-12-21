# Acceptance Criteria Standard (`IMPLEMENTED_AND_VERIFIED` Gate)

No feature may be promoted from `PARTIAL` / `UI_ONLY` / `REQUIRES_INTEGRATION` to `IMPLEMENTED_AND_VERIFIED` until **all 8 criteria** pass:

1. **UI / UX:** Compose screen (or Cloud Function API contract) exists, bilingual EN/SW, `48.dp` min touch targets, `testTag` assigned.
2. **Domain / Backend Logic:** Integer minor-unit / decimal-safe math; zero fake data or hardcoded KPIs.
3. **Persistence:** Durable Room entity/DAO (with additive migration) and/or verified Firestore collection rules.
4. **Permissions:** Enforced symmetrically in Kotlin (`RbacModels.kt`), `firestore.rules`, and Cloud Functions (`functions/`).
5. **Tenant Isolation:** Scoped by `businessId` + active membership; cross-tenant access test passes.
6. **Error Handling:** Explicit typed failure states, zero silent swallowing of financial or sync failures.
7. **Offline Behavior:** Defined honestly (`FULL_OFFLINE`, `QUEUE_AND_SYNC`, or `ONLINE_ONLY`); idempotent replay verified.
8. **Automated Tests:** Exact unit/Robolectric/Node test executed green in CI or local verification log.
