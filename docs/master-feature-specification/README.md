# Master Feature Specification — Overview

**Spec Version:** `1.0.0`  
**Audit Date:** `2026-12-21`  
**Code Source of Truth:** `app/src/main/java/space/altavox/domain/catalog/MasterFeatureSpecCatalog.kt`  
**In-App Explorer:** `ENTERPRISE_V4_STUDIO` → Tab `Feature Spec` / `Katalogi`

## Files

- [`master-feature-catalog.md`](./master-feature-catalog.md) — 22 consolidated modules, 90 auditable specification entries mapped to ~595 benchmark capabilities.
- [`module-hierarchy.md`](./module-hierarchy.md) — Modular core, 18 industry profiles, 33 capability keys, and subscription tier boundaries.
- [`feature-dependencies.md`](./feature-dependencies.md) — Cross-module, database, auth, and external provider dependencies.
- [`acceptance-criteria.md`](./acceptance-criteria.md) — Verifiable acceptance gates before promoting any feature to `IMPLEMENTED_AND_VERIFIED`.
- [`implementation-status.md`](./implementation-status.md) — Real Gap Analysis using all 9 required status labels.
- [`security-requirements.md`](./security-requirements.md) — P0 findings discovered during repository audit (`firestore.rules`, `functions/index.js`, `RbacModels.kt`, secrets, DCL).
- [`offline-requirements.md`](./offline-requirements.md) — Operation-by-operation offline matrix (full offline vs queue-and-sync vs online-only).
