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
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-30}"
BACKUP_STOP_APP="${BACKUP_STOP_APP:-true}"
BACKUP_SKIP_OBJECTS="${BACKUP_SKIP_OBJECTS:-false}"
BACKUP_ENCRYPTION_KEY_FILE="${BACKUP_ENCRYPTION_KEY_FILE:-}"
BACKUP_OFFSITE_DIR="${BACKUP_OFFSITE_DIR:-}"
APP_SERVICE="${APP_SERVICE-wcs-admin}"
MC_VERSION="RELEASE.2025-08-13T08-35-41Z"
MC_SHA256="01f866e9c5f9b87c2b09116fa5d7c06695b106242d829a8bb32990c00312e891"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Environment file not found: $ENV_FILE" >&2
  exit 1
fi

mkdir -p "$BACKUP_ROOT"
BACKUP_ROOT="$(cd "$BACKUP_ROOT" && pwd)"
MC_BIN="${MC_BIN:-$BACKUP_ROOT/.tools/mc-$MC_VERSION}"
MC_MOUNT_SOURCE="${MC_MOUNT_SOURCE:-$(dirname "$MC_BIN")}"

set -a
# shellcheck disable=SC1090
. <(sed 's/\r$//' "$ENV_FILE")
set +a

: "${MYSQL_DATABASE:?MYSQL_DATABASE is required}"
: "${MYSQL_USER:?MYSQL_USER is required}"
: "${MYSQL_PASSWORD:?MYSQL_PASSWORD is required}"

compose=(docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE")
timestamp="${BACKUP_ID:-$(date -u +%Y%m%dT%H%M%SZ)}"
destination="$BACKUP_ROOT/$timestamp"
app_was_running=false
backup_complete=false

restart_app() {
  if [[ "$app_was_running" == true && -n "$APP_SERVICE" ]]; then
    "${compose[@]}" start "$APP_SERVICE" >/dev/null
  fi
}

finish() {
  local status=$?
  restart_app
  if [[ $status -ne 0 && -d "$destination" && "$backup_complete" != true ]]; then
    mv "$destination" "$destination.failed"
  fi
  exit $status
}
trap finish EXIT INT TERM

mkdir -p "$BACKUP_ROOT"
mkdir -p "$destination"

if [[ -n "$APP_SERVICE" ]] && "${compose[@]}" ps --status running --services | grep -qx "$APP_SERVICE"; then
  app_was_running=true
fi
if [[ "$BACKUP_STOP_APP" == true && "$app_was_running" == true ]]; then
  "${compose[@]}" stop "$APP_SERVICE" >/dev/null
fi

echo "Backing up database $MYSQL_DATABASE"
"${compose[@]}" exec -T -e MYSQL_PWD="$MYSQL_PASSWORD" mysql \
  mysqldump -u"$MYSQL_USER" --single-transaction --quick --routines --triggers \
  --events --no-tablespaces --default-character-set=utf8mb4 "$MYSQL_DATABASE" \
  | gzip -9 > "$destination/database.sql.gz.tmp"
mv "$destination/database.sql.gz.tmp" "$destination/database.sql.gz"
gzip -t "$destination/database.sql.gz"

download_mc() {
  if [[ -f "$MC_BIN" ]]; then
    echo "$MC_SHA256  $MC_BIN" | sha256sum -c -
    chmod 700 "$MC_BIN" 2>/dev/null || true
    return
  fi
  mkdir -p "$(dirname "$MC_BIN")"
  local temporary="$MC_BIN.tmp"
  curl -fL --retry 3 --connect-timeout 15 \
    "https://github.com/minio/mc/releases/download/$MC_VERSION/mc.linux-amd64.$MC_VERSION" \
    -o "$temporary"
  echo "$MC_SHA256  $temporary" | sha256sum -c -
  chmod 700 "$temporary"
  mv "$temporary" "$MC_BIN"
}

if [[ "$BACKUP_SKIP_OBJECTS" != true ]]; then
  : "${MINIO_ROOT_USER:?MINIO_ROOT_USER is required for object backup}"
  : "${MINIO_ROOT_PASSWORD:?MINIO_ROOT_PASSWORD is required for object backup}"
  : "${MINIO_BUCKET:?MINIO_BUCKET is required for object backup}"
  download_mc
  mkdir -p "$destination/objects"
  object_mount_source="${OBJECT_BACKUP_MOUNT_SOURCE:-$destination/objects}"
  mc_name="$(basename "$MC_BIN")"
  echo "Mirroring MinIO bucket $MINIO_BUCKET"
  "${compose[@]}" run --rm --no-deps \
    -e MC_USER="$MINIO_ROOT_USER" \
    -e MC_PASSWORD="$MINIO_ROOT_PASSWORD" \
    -e MC_BUCKET="$MINIO_BUCKET" \
    -e MC_NAME="$mc_name" \
    -v "$MC_MOUNT_SOURCE:/tools:ro" \
    -v "$object_mount_source:/backup:rw" \
    --entrypoint /bin/sh mysql -c '
      set -eu
      "/tools/$MC_NAME" alias set backup http://minio:9000 "$MC_USER" "$MC_PASSWORD" >/dev/null
      "/tools/$MC_NAME" mirror --overwrite "backup/$MC_BUCKET" /backup
    '
fi

restart_app
app_was_running=false

backup_encrypted=false
encrypt_file() {
  local source="$1"
  openssl enc -aes-256-cbc -salt -pbkdf2 -iter 200000 \
    -pass file:"$BACKUP_ENCRYPTION_KEY_FILE" -in "$source" -out "$source.enc"
  rm -f -- "$source"
}

if [[ -n "$BACKUP_ENCRYPTION_KEY_FILE" ]]; then
  [[ -f "$BACKUP_ENCRYPTION_KEY_FILE" ]] || {
    echo "Backup encryption key file not found: $BACKUP_ENCRYPTION_KEY_FILE" >&2
    exit 1
  }
  command -v openssl >/dev/null || { echo "openssl is required for encrypted backups" >&2; exit 1; }
  backup_encrypted=true
  encrypt_file "$destination/database.sql.gz"
  if [[ -d "$destination/objects" ]]; then
    while IFS= read -r -d '' file; do encrypt_file "$file"; done \
      < <(find "$destination/objects" -type f ! -name '*.enc' -print0)
  fi
fi

database_file="database.sql.gz"
if [[ "$backup_encrypted" == true ]]; then database_file="database.sql.gz.enc"; fi
database_sha256="$(sha256sum "$destination/$database_file" | awk '{print $1}')"
database_size="$(stat -c %s "$destination/$database_file")"
object_file_count=0
if [[ -d "$destination/objects" ]]; then
  object_file_count="$(find "$destination/objects" -type f | wc -l | tr -d ' ')"
fi
git_commit="$(git -C "$ROOT_DIR" rev-parse HEAD 2>/dev/null || true)"

cat > "$destination/manifest.json" <<EOF
{
  "formatVersion": 1,
  "backupId": "$timestamp",
  "createdAtUtc": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "database": "$MYSQL_DATABASE",
  "databaseFile": "$database_file",
  "databaseSha256": "$database_sha256",
  "databaseSizeBytes": $database_size,
  "encrypted": $backup_encrypted,
  "encryption": $([[ "$backup_encrypted" == true ]] && echo '"AES-256-CBC-PBKDF2"' || echo null),
  "objectsIncluded": $([[ "$BACKUP_SKIP_OBJECTS" == true ]] && echo false || echo true),
  "objectFileCount": $object_file_count,
  "minioBucket": "${MINIO_BUCKET:-}",
  "gitCommit": "$git_commit",
  "composeFile": "$(basename "$COMPOSE_FILE")"
}
EOF

(
  cd "$destination"
  sha256sum "$database_file" manifest.json > checksums.sha256
  if [[ -d objects ]]; then
    find objects -type f -print0 | sort -z | xargs -0 -r sha256sum >> checksums.sha256
  fi
)
chmod -R go-rwx "$destination"

if [[ -n "$BACKUP_OFFSITE_DIR" ]]; then
  mkdir -p "$BACKUP_OFFSITE_DIR"
  offsite="$(cd "$BACKUP_OFFSITE_DIR" && pwd)"
  case "$offsite/" in
    "$destination/"*|"$BACKUP_ROOT/"*) echo "BACKUP_OFFSITE_DIR must be outside BACKUP_ROOT" >&2; exit 1 ;;
  esac
  offsite_destination="$offsite/$timestamp"
  mkdir -p "$offsite_destination"
  if command -v rsync >/dev/null; then
    rsync -a "$destination/" "$offsite_destination/"
  else
    cp -a "$destination/." "$offsite_destination/"
  fi
  chmod -R go-rwx "$offsite_destination"
  echo "Offsite backup copy completed: $offsite_destination"
fi

if [[ "$BACKUP_RETENTION_DAYS" =~ ^[0-9]+$ ]] && (( BACKUP_RETENTION_DAYS > 0 )); then
  while IFS= read -r -d '' expired; do
    case "$expired" in
      "$BACKUP_ROOT"/*) rm -rf -- "$expired" ;;
      *) echo "Refusing to remove path outside backup root: $expired" >&2; exit 1 ;;
    esac
  done < <(find "$BACKUP_ROOT" -mindepth 1 -maxdepth 1 -type d -name '20*T*Z' -mtime "+$BACKUP_RETENTION_DAYS" -print0)
fi

backup_complete=true
echo "Backup completed: $destination"
