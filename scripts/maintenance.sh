#!/bin/bash
set -e

LOG_RETENTION_DAYS="${LOG_RETENTION_DAYS:-7}"

echo "[$(date)] Iniciando manutenção do banco..."

PGPASSWORD="$POSTGRES_PASSWORD" vacuumdb \
  -h "$POSTGRES_HOST" -p "$POSTGRES_PORT" \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  --analyze --verbose

PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h "$POSTGRES_HOST" -p "$POSTGRES_PORT" \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -c "REINDEX DATABASE \"$POSTGRES_DB\";"

find /postgres-logs -type f -name "*.log" -mtime +"$LOG_RETENTION_DAYS" -delete

echo "[$(date)] Manutenção concluída."
