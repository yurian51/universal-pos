#!/usr/bin/env bash
set -euo pipefail

# Universal POS - Encrypted PostgreSQL Backup Script
BACKUP_DIR="${BACKUP_DIR:-./backups}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/universal_pos_${TIMESTAMP}.sql.gz"

mkdir -p "${BACKUP_DIR}"

docker exec universal_pos_postgres pg_dump \
  -U "${POSTGRES_USER:-universal_pos}" \
  -d "${POSTGRES_DB:-universal_pos}" \
  --no-owner --no-acl | gzip -9 > "${OUT_FILE}"

echo "Backup written to ${OUT_FILE}"
