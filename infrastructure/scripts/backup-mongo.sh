#!/usr/bin/env bash
set -euo pipefail
# Backup MongoDB from the DeskBridge Docker stack.
# Usage: ./backup-mongo.sh /path/to/backup-dir

BACKUP_DIR="${1:-./backups}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$BACKUP_DIR"

docker exec deskbridge-mongodb mongodump \
  --username "${MONGO_ROOT_USERNAME}" \
  --password "${MONGO_ROOT_PASSWORD}" \
  --authenticationDatabase admin \
  --archive="/tmp/deskbridge-${STAMP}.archive" \
  --gzip

docker cp "deskbridge-mongodb:/tmp/deskbridge-${STAMP}.archive" \
  "${BACKUP_DIR}/deskbridge-${STAMP}.archive"

docker exec deskbridge-mongodb rm -f "/tmp/deskbridge-${STAMP}.archive"
echo "Backup written to ${BACKUP_DIR}/deskbridge-${STAMP}.archive"
