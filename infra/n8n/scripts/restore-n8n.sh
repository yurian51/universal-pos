#!/usr/bin/env bash
set -euo pipefail

# Universal POS — n8n PostgreSQL Restore Script
if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <path-to-n8n_db_backup.dump>" >&2
  exit 1
fi

DUMP_FILE="$1"
PG_CONTAINER="${PG_CONTAINER:-upos_n8n_postgres}"
N8N_DB_USER="${N8N_DB_USER:-n8n}"
N8N_DB_NAME="${N8N_DB_NAME:-n8n}"

test -s "$DUMP_FILE" || { echo "Backup dump not found: $DUMP_FILE" >&2; exit 1; }

echo "==> Restoring $DUMP_FILE into container $PG_CONTAINER ($N8N_DB_NAME)..."
docker exec -i "$PG_CONTAINER" pg_restore -U "$N8N_DB_USER" -d "$N8N_DB_NAME" --clean --if-exists < "$DUMP_FILE"
echo "==> Restore complete. Restart n8n-main and n8n-worker containers to reload state."
