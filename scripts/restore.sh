#!/bin/bash
set -e

BACKUP_FILE="$1"
[ -z "$BACKUP_FILE" ] && echo "Uso: /scripts/restore.sh /backups/arquivo.sql.gz" && exit 1
[ ! -f "$BACKUP_FILE" ] && echo "Arquivo não encontrado: $BACKUP_FILE" && exit 1

PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h "$POSTGRES_HOST" -p "$POSTGRES_PORT" \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -c "DROP SCHEMA public CASCADE; CREATE SCHEMA public;"

gunzip -c "$BACKUP_FILE" | PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h "$POSTGRES_HOST" -p "$POSTGRES_PORT" \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB"

echo "[$(date)] Restore concluído a partir de: $BACKUP_FILE"
