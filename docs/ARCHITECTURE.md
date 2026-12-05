# Universal POS — Business Operating Intelligence Architecture

> Historical architecture diagram. The current Android Room schema is v16 and the current feature/validation status is maintained in [the current audit](./audit/ARCHITECTURE_AUDIT.md).

## 1. System Overview (Android Client + Firebase Runtime + Companion Blueprints)

```
+------------------------------------------------------------------------------+
| Jetpack Compose Material 3 Adaptive Shell (Light & Night Themes, 1.dp Borders)|
| - Wide (>=840dp): Grouped Telegram-style Left Navigation + Top Command Bar   |
| - Compact (<840dp): 5-Tab Bottom Bar + Full Grouped ModalNavigationDrawer    |
| - 14 Destinations covering POS, Inventory, Finance, & All 10 Innovation Engines|
+--------------------------------------+---------------------------------------+
                                       | StateFlow<PosUiState> + EngineUiState
                                       v
+------------------------------------------------------------------------------+
| PosViewModel + EngineViewModelDelegate                                       |
| - 20-Permission 14-Role RBAC Enforcement (UI + Firestore Security Rules)     |
| - Multi-Business & Multi-Branch Workspace Context Switching                  |
| - 10 Pure-Kotlin Domain Engines + AiOrchestrator (Firebase AI Logic + AppCheck)|
+--------------------+----------------------------------+----------------------+
                     |                                  |
                     v                                  v
+--------------------------------------+  +------------------------------------+
| Cloud Firestore (Named DB)           |  | Room SQLite v3 (PosLocalDatabase)  |
| - 26 Multi-Tenant Subcollections     |  | - MIGRATION_2_3 Non-Destructive    |
| - Atomic Transactions & Idempotency  |  | - CachedProduct/Customer, Parked   |
| - Zero-Trust Rules + Immutable Audit |  | - OfflineSaleQueue + OutboxEvents  |
+--------------------------------------+  +------------------------------------+
```

## 2. All 10 Innovation Engines
1. **Engine 01 — Business Intelligence (`BusinessIntelligenceEngine`, `AiOrchestrator`)**: Ledger-grounded KPIs (Net Revenue, COGS, Gross/Net Profit, Working Capital, AR/AP, slow movers, branch comparisons) + English/Swahili natural-language Q&A via Firebase AI Logic (`gemini-3.8-flash` JSON schema output) with deterministic fallback.
2. **Engine 02 — Business Digital Twin (`DigitalTwinEngine`)**: Non-authoritative Best/Base/Worst what-if scenario projector (Pricing, Expansion, Supplier Shock, Hiring/Opex, Promo Discounts) — never mutates live ledger or stock.
3. **Engine 03 — Profit Protection (`ProfitProtectionEngine`)**: Continuous guardrail checks for excessive discounts, negative/low margins, cash drawer variances, damaged/expired shrinkage, unreconciled mobile payments, and supplier cost spikes.
4. **Engine 04 — Universal Business DNA & Manufacturing (`BusinessDnaEngine`)**: Supports activating any combination of 15 industry profiles simultaneously (`Retail`, `Supermarket`, `Wholesale`, `Restaurant`, `Hospitality`, `Pharmacy`, `Healthcare`, `Hardware`, `Fashion`, `Electronics`, `Manufacturing`, `Distribution`, `Logistics`, `Services`, `E-Commerce`) + Manufacturing BOMs & atomic production orders.
5. **Engine 05 — Smart Voice Commerce (`VoiceCommerceParser`)**: Bilingual Swahili + English parser (`"Ongeza soda tano, maji matatu na sukari kilo mbili"`, `"Mteja ..."`, `"Fungua ripoti"`) backed by `RECORD_AUDIO` `SpeechRecognizer`, text fallback, AI disambiguation, and mandatory visual confirmation before mutation.
6. **Engine 06 — Universal Commerce Identity (`CommerceIdentityEngine`)**: SHA-256 verification hashes, UPI codes, non-PII public QR payloads, pure-Kotlin ISO-18004 QR matrix encoder rendered on Compose `Canvas`, and Digital Warranty certificate issuance/verification.
7. **Engine 07 — Autonomous Replenishment (`ReplenishmentEngine`)**: 30-day sales velocity calculation, days-of-cover, dynamic safety stock, vendor PO reorder quantities, and inter-branch stock surplus rebalancing suggestions.
8. **Engine 08 — Business Command Center (`CommandCenterScreen`, `EngineRepository`)**: Telegram-style workspace channels (`#General`, `#Operational Alerts`, `#Branch Dispatch`, custom channels) with replies, reactions, message pinning, linked receipts/alerts, and read-only `@PosBot` telemetry summaries. Per-user, per-business conversation mute preferences suppress popup notifications without hiding messages or changing unread state.
9. **Engine 09 — Business Health Score (`BusinessHealthEngine`)**: 10 weighted operational telemetry dimensions with explicit formulas, evidence summaries, confidence percentage, `"Insufficient Data"` honesty guard, and non-credit-rating disclaimer.
10. **Engine 10 — Universal POS Marketplace (`MarketplaceCatalogEngine`)**: Honest integration catalog (`CATALOG_ONLY`, `CONFIGURED`, `SANDBOX_TESTED`) with webhook endpoint storage, API key masking, and deterministic sandbox check payloads.

## 3. Multi-Tenant Zero-Trust Firestore Model
Every tenant document under `businesses/{businessId}` carries `businessId`, `ownerId`, and `memberUids`. Immutable append-only audit/ledger collections (`audit_logs`, `stock_movements`, `refunds`, `expenses`, `journal_entries`) reject updates and deletes in `firestore.rules`.
