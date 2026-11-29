#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

if ! command -v docker >/dev/null 2>&1 || ! docker compose version >/dev/null 2>&1; then
  printf 'Docker and the Docker Compose plugin are required.\n' >&2
  exit 1
fi
if ! docker info >/dev/null 2>&1; then
  printf 'Cannot access the Docker daemon. Start Docker and check your permissions.\n' >&2
  exit 1
fi

if [[ ! -e .env ]]; then
  if ! command -v openssl >/dev/null 2>&1; then
    printf 'OpenSSL is required to generate a local database password.\n' >&2
    exit 1
  fi
  printf 'Creating local configuration for a new database.\n'
  read -r -p 'Administrator username [admin]: ' admin_username
  admin_username=${admin_username:-admin}
  if [[ ! $admin_username =~ ^[A-Za-z0-9_-]+$ ]]; then
    printf 'Use letters, numbers, underscores or hyphens for the username.\n' >&2
    exit 1
  fi
  read -r -s -p 'Choose administrator password (12–72 ASCII letters, numbers, _ or -): ' admin_password
  printf '\n'
  if [[ ! $admin_password =~ ^[A-Za-z0-9_-]{12,72}$ ]]; then
    printf 'Password must contain 12–72 ASCII letters, numbers, underscores or hyphens.\n' >&2
    exit 1
  fi
  db_password=$(openssl rand -hex 24)
  umask 077
  # noclobber avoids replacing configuration created by another process.
  (set -o noclobber
    printf '%s\n' \
      'POSTGRES_DB=bigbang' 'POSTGRES_USER=bigbang' "POSTGRES_PASSWORD=$db_password" \
      'APP_PORT=8080' 'WEB_PORT=8088' "ADMIN_USERNAME=$admin_username" "ADMIN_PASSWORD=$admin_password" \
      'SESSION_TIMEOUT=30m' 'SESSION_COOKIE_SECURE=false' 'LOGIN_MAX_ATTEMPTS=5' 'LOGIN_WINDOW=15m' \
      'WS_ALLOWED_ORIGINS=http://localhost:8088,http://localhost:5173' > .env
  )
  unset admin_password db_password
  printf 'Created .env. Existing PostgreSQL data, if any, keeps its original credentials.\n'
else
  printf 'Using the existing .env without changing it.\n'
fi

docker compose config --quiet
docker compose up --build -d
printf '\nService status:\n'
docker compose ps
printf '\nDefault participant URL: http://localhost:8088/ (check WEB_PORT in .env)\n'
printf 'Default administrator login: http://localhost:8088/admin/login\n'
printf 'Use the administrator credentials configured for the existing database.\n'
printf 'Bootstrap credentials only create the account on first startup; they do not reset it.\n'
printf 'After successful bootstrap, remove ADMIN_USERNAME and ADMIN_PASSWORD from .env.\n'
printf 'To stop without deleting data: docker compose down\n'
