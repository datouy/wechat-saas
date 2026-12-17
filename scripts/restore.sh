#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

if [[ "${OSTYPE:-}" == msys* ]]; then
  export MSYS_NO_PATHCONV=1
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/.env}"
COMPOSE_FILE="${COMPOSE_FILE:-$ROOT_DIR/docker-compose.yml}"
BACKUP_ROOT="${BACKUP_ROOT:-$ROOT_DIR/backups}"
BACKUP_DIR="${1:-${BACKUP_DIR:-}}"
RESTORE_DATABASE="${RESTORE_DATABASE:-true}"
RESTORE_OBJECTS="${RESTORE_OBJECTS:-true}"
RESTORE_OBJECTS_REMOVE="${RESTORE_OBJECTS_REMOVE:-false}"
APP_SERVICE="${APP_SERVICE-wcs-admin}"
MC_VERSION="RELEASE.2025-08-13T08-35-41Z"
MC_SHA256="01f866e9c5f9b87c2b09116fa5d7c06695b106242d829a8bb32990c00312e891"

if [[ "${CONFIRM_RESTORE:-}" != YES ]]; then
  echo "Refusing to restore. Set CONFIRM_RESTORE=YES after reviewing the target backup." >&2
  exit 2
fi
if [[ -z "$BACKUP_DIR" ]]; then
  echo "Usage: CONFIRM_RESTORE=YES $0 backups/<backup-id>" >&2
  exit 2
fi
if [[ ! -f "$ENV_FILE" ]]; then
  echo "Environment file not found: $ENV_FILE" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
. <(sed 's/\r$//' "$ENV_FILE")
set +a
: "${MYSQL_DATABASE:?MYSQL_DATABASE is required}"
: "${MYSQL_USER:?MYSQL_USER is required}"
: "${MYSQL_PASSWORD:?MYSQL_PASSWORD is required}"

mkdir -p "$BACKUP_ROOT"
BACKUP_ROOT="$(cd "$BACKUP_ROOT" && pwd)"
MC_BIN="${MC_BIN:-$BACKUP_ROOT/.tools/mc-$MC_VERSION}"
MC_MOUNT_SOURCE="${MC_MOUNT_SOURCE:-$(dirname "$MC_BIN")}"

if [[ "$BACKUP_DIR" != /* ]]; then
  BACKUP_DIR="$ROOT_DIR/$BACKUP_DIR"
fi
BACKUP_DIR="$(cd "$BACKUP_DIR" && pwd)"
if [[ "$BACKUP_DIR" != "$BACKUP_ROOT"/* ]]; then
  echo "Backup directory must be inside $BACKUP_ROOT" >&2
  exit 1
fi
if [[ ! -f "$BACKUP_DIR/manifest.json" || ! -f "$BACKUP_DIR/checksums.sha256" ]]; then
  echo "Backup manifest or checksums are missing" >&2
  exit 1
fi

echo "Verifying backup checksums"
(cd "$BACKUP_DIR" && sha256sum -c checksums.sha256)

compose=(docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE")
"${compose[@]}" up -d mysql
if [[ -n "$APP_SERVICE" ]]; then
  "${compose[@]}" stop "$APP_SERVICE" >/dev/null 2>&1 || true
fi

echo "Creating a pre-restore safety backup"
BACKUP_STOP_APP=false BACKUP_ID="pre-restore-$(date -u +%Y%m%dT%H%M%SZ)" \
  ENV_FILE="$ENV_FILE" COMPOSE_FILE="$COMPOSE_FILE" BACKUP_ROOT="$BACKUP_ROOT" \
  "$ROOT_DIR/scripts/backup.sh"

if [[ "$RESTORE_DATABASE" == true ]]; then
  echo "Restoring database $MYSQL_DATABASE"
  gzip -dc "$BACKUP_DIR/database.sql.gz" | \
    "${compose[@]}" exec -T -e MYSQL_PWD="$MYSQL_PASSWORD" mysql \
      mysql -u"$MYSQL_USER" --default-character-set=utf8mb4 "$MYSQL_DATABASE"
fi

if [[ "$RESTORE_OBJECTS" == true ]]; then
  if [[ ! -d "$BACKUP_DIR/objects" ]]; then
    echo "Object backup directory is missing: $BACKUP_DIR/objects" >&2
    exit 1
  fi
  : "${MINIO_ROOT_USER:?MINIO_ROOT_USER is required for object restore}"
  : "${MINIO_ROOT_PASSWORD:?MINIO_ROOT_PASSWORD is required for object restore}"
  : "${MINIO_BUCKET:?MINIO_BUCKET is required for object restore}"
  if [[ ! -f "$MC_BIN" ]]; then
    echo "MinIO client is missing. Run backup.sh once or provide MC_BIN." >&2
    exit 1
  fi
  echo "$MC_SHA256  $MC_BIN" | sha256sum -c -
  chmod 700 "$MC_BIN" 2>/dev/null || true
  echo "Restoring MinIO bucket $MINIO_BUCKET"
  remove_flag=""
  if [[ "$RESTORE_OBJECTS_REMOVE" == true ]]; then
    remove_flag="--remove"
  fi
  mc_name="$(basename "$MC_BIN")"
  object_mount_source="${OBJECT_RESTORE_MOUNT_SOURCE:-$BACKUP_DIR/objects}"
  "${compose[@]}" run --rm --no-deps \
    -e MC_USER="$MINIO_ROOT_USER" \
    -e MC_PASSWORD="$MINIO_ROOT_PASSWORD" \
    -e MC_BUCKET="$MINIO_BUCKET" \
    -e REMOVE_FLAG="$remove_flag" \
    -e MC_NAME="$mc_name" \
    -v "$MC_MOUNT_SOURCE:/tools:ro" \
    -v "$object_mount_source:/backup:ro" \
    --entrypoint /bin/sh mysql -c '
      set -eu
      "/tools/$MC_NAME" alias set backup http://minio:9000 "$MC_USER" "$MC_PASSWORD" >/dev/null
      # shellcheck disable=SC2086
      "/tools/$MC_NAME" mirror --overwrite $REMOVE_FLAG /backup "backup/$MC_BUCKET"
    '
fi

if [[ -n "$APP_SERVICE" ]]; then
  "${compose[@]}" up -d "$APP_SERVICE"
  for _ in $(seq 1 36); do
    status="$(docker inspect --format='{{.State.Health.Status}}' "$("${compose[@]}" ps -q "$APP_SERVICE")" 2>/dev/null || true)"
    if [[ "$status" == healthy ]]; then
      echo "Restore completed and $APP_SERVICE is healthy"
      exit 0
    fi
    sleep 5
  done

  "${compose[@]}" logs --no-color --tail=200 "$APP_SERVICE"
  echo "$APP_SERVICE did not become healthy after restore" >&2
  exit 1
fi

echo "Restore completed"
