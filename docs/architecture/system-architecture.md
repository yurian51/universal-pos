# System Architecture — Universal POS

**Inspected Date:** `2026-12-21`  
**Style:** Offline-First Modular Monolith (Android Primary + Firebase Cloud Functions + Optional Companion Reference Services)

## Verified Repository Topology

| Layer | Path | Real Size / Stack | Runtime Status |
| --- | --- | --- | --- |
| **Android App (Primary)** | `app/` (`space.altavox.universalpos`) | **383** main `.kt` files (**177,402** lines), **149** test `.kt` files; AGP `9.1.1`, Kotlin `2.2.10`, Compose BOM `2024.09.00`, Material 3, Hilt `2.59.2`, Room `2.7.0` (v32), WorkManager `2.10.0`, CameraX `1.5.0`, ML Kit Barcode/OCR/Translate, Firebase BOM `34.17.0`, OkHttp `4.10.0` | **ACTIVE & COMPILED** (`app-debug.apk` 164M) |
| **Cloud Functions** | `functions/` | Node.js CommonJS, **17** callable `onCall` functions + **8** `.test.js` files | **ACTIVE REPO CODE** (requires Firebase deployment) |
| **Firestore & Storage Rules** | `firestore.rules`, `storage.rules` | **3,694** lines (`91` collections), **94** lines storage rules | **ACTIVE REPO RULES** *(has P0 RBAC drift noted in `security-requirements.md`)* |
| **Hybrid Flutter Companion** | `universal_pos/` | **48** `.dart` files + 9 Pigeon native bridge channels (`space.altavox.nativebridge`) | **SCAFFOLD** (Android `:app` is primary runtime) |
| **Print Studio** | `print-studio/` | Plain HTML/CSS/Vanilla JS, 16 themes (portrait/landscape/tax/premium/thermal) | **STANDALONE LAB** (zero network/CDN) |
| **AI / Research Services** | `services/` | `ai-data-analyst/`, `pos-research-agent/` | **COMPANION MODULES** |
| **Self-Hosted Reference Infra** | `infra/` | Docker Compose, PostgreSQL drafts, `openapi.yaml` (45 KB), n8n templates | **REFERENCE DRAFT ONLY** (not active runtime per `infra/README.md`) |

## Architectural Recommendation
Keep the **Android offline-first modular monolith** + **Firebase Auth/Firestore/Functions** as the production core. Do **not** split into premature microservices; only introduce a dedicated PostgreSQL/Cloud Run service when **commercial SMS resale wallets**, **certified TRA VFD signing**, or **cross-tenant subscription metering** require strict server-side ACID ledgers and provider secret isolation.
