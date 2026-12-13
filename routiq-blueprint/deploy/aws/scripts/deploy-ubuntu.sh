#!/usr/bin/env bash
set -euo pipefail

REPO_DIR="${1:-/opt/routiq}"
APP_DIR="$REPO_DIR/routiq-blueprint"

if [[ ! -d "$APP_DIR" ]]; then
  echo "Expected repository at $APP_DIR" >&2
  exit 1
fi

set -a
source /etc/routiq/routiq.env
set +a

echo "==> Building Spring Boot API JAR"
cd "$APP_DIR/services/api"
chmod +x ./gradlew
./gradlew clean bootJar -x test --no-daemon
cp build/libs/*-SNAPSHOT.jar /opt/routiq/api.jar

echo "==> Installing and building Next.js web PWA"
cd "$APP_DIR/apps/web"
npm ci
npm run build

echo "==> Installing systemd units & Nginx config"
sudo cp "$APP_DIR/deploy/aws/systemd/routiq-api.service" /etc/systemd/system/routiq-api.service
sudo cp "$APP_DIR/deploy/aws/systemd/routiq-web.service" /etc/systemd/system/routiq-web.service
sudo systemctl daemon-reload
sudo systemctl enable --now routiq-api routiq-web
sudo systemctl restart routiq-api routiq-web

echo "==> Reloading Nginx"
sudo nginx -t
sudo systemctl reload nginx

echo "==> Waiting for API health"
for i in {1..20}; do
  if curl -fsS http://127.0.0.1:8080/api/v1/health >/dev/null; then
    echo "API healthy!"
    curl -sS http://127.0.0.1:8080/api/v1/health
    echo ""
    exit 0
  fi
  sleep 2
done

echo "API did not become healthy in time; inspect journalctl -u routiq-api -n 100" >&2
exit 1
