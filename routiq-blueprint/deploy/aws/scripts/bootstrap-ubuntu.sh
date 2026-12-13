#!/usr/bin/env bash
set -euo pipefail

# Bootstrap Ubuntu 24.04 LTS EC2 instance for Routiq (Java 21, Node 24, Nginx, PostgreSQL + PostGIS, Certbot, UFW)
sudo apt-get update -y
sudo apt-get install -y curl gnupg ca-certificates nginx certbot python3-certbot-nginx postgresql postgresql-contrib postgis unzip

# Java 21 (Temurin / OpenJDK 21)
sudo apt-get install -y openjdk-21-jdk

# Node 24 LTS
if ! command -v node >/dev/null 2>&1 || [[ "$(node -v)" != v24* ]]; then
  curl -fsSL https://deb.nodesource.com/setup_24.x | sudo -E bash -
  sudo apt-get install -y nodejs
fi

# Database initialization (skip if using Amazon RDS for PostgreSQL)
sudo -u postgres psql -tc "SELECT 1 FROM pg_roles WHERE rolname = 'routiq'" | grep -q 1 || \
  sudo -u postgres psql -c "CREATE USER routiq WITH PASSWORD 'CHANGE_THIS_DB_PASSWORD';"
sudo -u postgres psql -tc "SELECT 1 FROM pg_database WHERE datname = 'routiq'" | grep -q 1 || \
  sudo -u postgres psql -c "CREATE DATABASE routiq OWNER routiq;"
sudo -u postgres psql -d routiq -c "CREATE EXTENSION IF NOT EXISTS postgis; CREATE EXTENSION IF NOT EXISTS pgcrypto;"

# Firewall: close internal ports (3000, 8080, 5432); allow only SSH + HTTP/HTTPS
sudo ufw allow OpenSSH
sudo ufw allow 'Nginx Full'
sudo ufw --force enable

sudo mkdir -p /opt/routiq /etc/routiq
sudo chown -R ubuntu:ubuntu /opt/routiq

echo "Ubuntu EC2 bootstrap complete."
echo "Next: populate /etc/routiq/routiq.env, install systemd + nginx configs, and run deploy-ubuntu.sh."
