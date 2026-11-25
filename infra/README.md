# Infrastructure reference assets

The files in this directory are deployment/reference assets for an optional companion
service. They are **not** part of the Android application's active runtime or CI
deployment pipeline unless a separate service deployment is explicitly configured.

## What is included

- `postgres/`: PostgreSQL schema and migration drafts for a future companion service.
- `docker-compose.yml` and `Dockerfile.api`: local container topology and API image
  definition, subject to environment-specific configuration.
- `openapi.yaml`: proposed HTTP contract for companion sync endpoints.
- `scripts/`: operational examples for backup and Cloud Run deployment.

## Operational status

The Android application currently uses Room for local/offline data and Firebase
Authentication / Cloud Firestore for configured cloud functionality. The PostgreSQL,
Redis, and companion API assets are reference infrastructure; their presence does not
mean that a production API, orchestration pipeline, or data-quality gate is deployed.

Before activating these assets in production:

1. Provide and validate environment-specific secrets through the deployment platform.
2. Review tenant isolation and migration behavior against production-like fixtures.
3. Add integration tests for migrations, idempotent sync, retries, and data integrity.
4. Add a separate CI deployment workflow with explicit approvals and rollback steps.
5. Document ownership, backup retention, restore drills, monitoring, and incident response.

Do not put credentials, private keys, production data, or populated environment files in
this directory or in source control.
