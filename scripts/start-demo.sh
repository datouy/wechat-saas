#!/usr/bin/env sh
set -eu

root_dir=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
env_file="$root_dir/.env.demo"

if [ ! -f "$env_file" ]; then
  umask 077
  if command -v openssl >/dev/null 2>&1; then
    admin_password=$(openssl rand -hex 24)
    platform_password=$(openssl rand -hex 24)
  else
    admin_password=$(python3 -c 'import secrets; print(secrets.token_hex(24))')
    platform_password=$(python3 -c 'import secrets; print(secrets.token_hex(24))')
  fi
  printf 'DEMO_ADMIN_PASSWORD=%s\nDEMO_PLATFORM_PASSWORD=%s\n' \
    "$admin_password" "$platform_password" > "$env_file"
fi

cd "$root_dir"
docker compose --env-file .env.demo -f docker-compose.demo.yml up -d --build
admin_password=$(sed -n 's/^DEMO_ADMIN_PASSWORD=//p' .env.demo)
platform_password=$(sed -n 's/^DEMO_PLATFORM_PASSWORD=//p' .env.demo)
printf '管理台: http://127.0.0.1:15173\n'
printf '租户: t-default / admin\n管理员密码: %s\n' "$admin_password"
printf '平台: t-platform / platform\n平台密码: %s\n' "$platform_password"
