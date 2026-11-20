#!/usr/bin/env bash
set -euo pipefail

# Universal POS — n8n PostgreSQL + Workflow Backup Script
BACKUP_DIR="${1:-./backups}"
TIMESTAMP="$(date -u +%Y%m%d_%H%M%SZ)"
PG_CONTAINER="${PG_CONTAINER:-upos_n8n_postgres}"
N8N_CONTAINER="${N8N_CONTAINER:-upos_n8n_main}"
N8N_DB_USER="${N8N_DB_USER:-n8n}"
N8N_DB_NAME="${N8N_DB_NAME:-n8n}"

mkdir -p "$BACKUP_DIR"

echo "==> Dumping n8n PostgreSQL database..."
docker exec "$PG_CONTAINER" pg_dump -U "$N8N_DB_USER" -Fc "$N8N_DB_NAME" > "${BACKUP_DIR}/n8n_db_${TIMESTAMP}.dump"

echo "==> Exporting n8n workflows JSON snapshot..."
docker exec "$N8N_CONTAINER" n8n export:workflow --all --output="/tmp/workflows_${TIMESTAMP}.json"
docker cp "${N8N_CONTAINER}:/tmp/workflows_${TIMESTAMP}.json" "${BACKUP_DIR}/workflows_${TIMESTAMP}.json"

sha256sum "${BACKUP_DIR}/n8n_db_${TIMESTAMP}.dump" "${BACKUP_DIR}/workflows_${TIMESTAMP}.json" > "${BACKUP_DIR}/backup_${TIMESTAMP}.sha256"
echo "==> Backup completed cleanly in $BACKUP_DIR"
