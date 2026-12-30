#!/bin/bash
# Backs up every database of the PostgreSQL container to the encrypted restic repository from backup.env and deletes
# old backups. Run as root, daily by orlik-backup.timer; by hand: sudo /opt/orlik/backup.sh
#
# The privacy policy promises that deleted data leaves the backups within 30 days: the oldest backup kept is about
# 3 weeks old and the bucket keeps deleted files for 7 more days. Do not raise one without lowering the other.
set -euo pipefail
umask 077
cd "$(dirname "$(readlink -f "$0")")"

exec 9>/var/lock/orlik-backup.lock
flock -n 9 || { echo "Another backup is running" >&2; exit 1; }

healthcheck_url="$(sed -n 's/^HEALTHCHECK_URL=//p' backup.env)"
ping_healthcheck() {
  [[ -z "$healthcheck_url" ]] || curl -fsS -m 10 --retry 3 -o /dev/null "$healthcheck_url$1" || true
}

dumps="$(mktemp -d /var/tmp/orlik-backup.XXXXXX)"
finish() {
  local status=$?
  rm -rf "$dumps"
  if ((status == 0)); then ping_healthcheck ""; else ping_healthcheck /fail; fi
}
trap finish EXIT

# </dev/null: without it `exec` waits for the terminal's input and hangs
in_postgres() { docker compose exec -T postgres "$@" </dev/null; }
restic() { docker compose run --rm -T -v "$dumps:/dumps:ro" restic "$@" </dev/null; }

databases="$(in_postgres psql -U postgres -AtXc "SELECT datname FROM pg_database
  WHERE NOT datistemplate AND datname <> 'postgres' AND datname NOT LIKE '%\_restored' ORDER BY datname")"
[[ -n "$databases" ]] || { echo "No databases to back up" >&2; exit 1; }

# To files first: a dump broken halfway must not become a backup. Uncompressed, because restic compresses and stores
# only what changed since the previous day.
for database in $databases; do
  echo "Dumping $database"
  in_postgres pg_dump -U postgres -Fc -Z0 "$database" >"$dumps/$database.dump"
done

restic backup --host orlik /dumps
# --max-unused 0: rewrite partly used files too, otherwise deleted data could stay in them
restic forget --host orlik --keep-daily 7 --keep-weekly 3 --prune --max-unused 0
restic check --read-data
echo "Backup finished"
