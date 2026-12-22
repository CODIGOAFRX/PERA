#!/bin/sh
set -eu
set -o pipefail
umask 077
trap 'echo PERA_SECURITY BACKUP_FAILED >&2' EXIT
if [ ! -e /vault/config ]; then restic init; fi
while :; do
  batch="pera-$(date -u +%Y%m%dT%H%M%SZ)"
  for name in identity master_data sales finance operations activity licensing; do
    db="pera_$name"
    restic backup --tag "$batch" --stdin-filename "$db.dump" --stdin-from-command -- \
      pg_dump --format=custom --no-owner --exclude-table-data=public.login_sessions "$db"
    restic dump --tag "$batch" --path "/$db.dump" latest "/$db.dump" | pg_restore --file=/dev/null
  done
  restic backup --tag "$batch" /sources
  restic check --read-data
  touch /tmp/verified
  echo "PERA_BACKUP_VERIFIED $batch"
  [ "${ONCE:-0}" = "1" ] && break
  sleep 86400
done
trap - EXIT
