#!/bin/sh
# Checks a running BeepBite stack through nginx: the React build, the API and the photo route.
# Usage: deploy/smoke-test.sh [base URL], default http://localhost
# Read-only: it creates no entries and no products.
set -u

BASE_URL="${1:-http://localhost}"
failures=0

check() {
  name="$1"
  expected="$2"
  shift 2
  status=$(curl -s -o /dev/null -w '%{http_code}' --max-time 120 "$@")
  if [ "$status" = "$expected" ]; then
    echo "ok    $name ($status)"
  else
    echo "FAIL  $name (expected $expected, got $status)"
    failures=$((failures + 1))
  fi
}

# After "docker compose up" the backend needs a while to start (up to a minute on the Pi), and
# nginx answers 502 until then. Wait for it before checking.
waited=0
while [ "$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/targets/daily")" != "200" ]; do
  if [ "$waited" -ge 180 ]; then
    echo "backend did not answer within 180 s"
    break
  fi
  sleep 5
  waited=$((waited + 5))
done

check "web app" 200 "$BASE_URL/"
check "app route falls back to index.html" 200 "$BASE_URL/some/client/route"
check "daily summary" 200 "$BASE_URL/api/summary/daily"
check "daily targets" 200 "$BASE_URL/api/targets/daily"
check "water product" 200 "$BASE_URL/api/products/water"
check "bad barcode is refused by the backend" 400 \
  -X POST -H 'Content-Type: application/json' \
  -d '{"barcode":"123","source":"MANUAL"}' "$BASE_URL/api/scans"

if [ "$failures" -gt 0 ]; then
  echo "$failures check(s) failed"
  exit 1
fi
echo "all checks passed"
