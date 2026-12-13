#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-http://127.0.0.1}"
BEARER_TOKEN="${2:-}"

echo "==> 1. Checking /api/v1/health and AWS provider readiness"
HEALTH_JSON="$(curl -fsS -H "Accept-Encoding: gzip" --compressed "$BASE_URL/api/v1/health")"
echo "$HEALTH_JSON"

echo "==> 2. Checking HTTP gzip header on Next.js /"
curl -sSI -H "Accept-Encoding: gzip" "$BASE_URL/" | grep -iE "HTTP/|content-encoding" || true

echo "==> 3. Checking unauthenticated /api/v1/me is rejected (IDOR / Auth gate)"
STATUS_CODE="$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/api/v1/me")"
echo "GET /api/v1/me without token -> HTTP $STATUS_CODE"
if [[ "$STATUS_CODE" != "401" && "$STATUS_CODE" != "403" ]]; then
  echo "Unexpected unauthenticated status code!" >&2
  exit 1
fi

if [[ -n "$BEARER_TOKEN" ]]; then
  echo "==> 4. Checking authenticated /api/v1/me with live Firebase token"
  curl -fsS -H "Authorization: Bearer $BEARER_TOKEN" "$BASE_URL/api/v1/me"
  echo ""
  echo "==> 5. Issuing S3 signed upload intent check"
  curl -fsS -X POST \
    -H "Authorization: Bearer $BEARER_TOKEN" \
    -H "Content-Type: application/json" \
    -d '{"purpose":"PROFILE_AVATAR","contentType":"image/jpeg"}' \
    "$BASE_URL/api/v1/me/uploads/presign"
  echo ""
fi

echo "==> Live smoke checks passed!"
