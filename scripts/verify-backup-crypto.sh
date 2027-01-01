#!/usr/bin/env bash
set -Eeuo pipefail

work_dir="$(mktemp -d "${TMPDIR:-/tmp}/wechat-saas-backup-crypto.XXXXXX")"
cleanup() { cd /; rm -rf -- "$work_dir"; }
trap cleanup EXIT
cd "$work_dir"

printf '0123456789abcdef0123456789abcdef' > key
printf 'wrong-key-wrong-key-wrong-key-0000' > wrong-key
head -c 4096 /dev/urandom > plain.bin

openssl enc -aes-256-cbc -salt -pbkdf2 -iter 200000 \
  -pass file:key -in plain.bin -out cipher.bin
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
  -pass file:key -in cipher.bin -out decrypted.bin
cmp plain.bin decrypted.bin

if openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
    -pass file:wrong-key -in cipher.bin -out invalid.bin >/dev/null 2>&1; then
  echo "encrypted backup decrypted with the wrong key" >&2
  exit 1
fi

echo "Backup encryption round-trip verified"
