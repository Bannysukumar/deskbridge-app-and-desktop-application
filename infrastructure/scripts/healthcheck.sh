#!/usr/bin/env bash
set -euo pipefail
# Quick production health probe for DeskBridge services.

API_URL="${API_URL:-http://127.0.0.1:8080/api/v1/health}"

echo "Checking backend: $API_URL"
curl -fsS "$API_URL" | tee /tmp/deskbridge-health.json
echo
docker ps --filter name=deskbridge- --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'
