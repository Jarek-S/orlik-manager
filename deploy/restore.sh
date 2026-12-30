#!/bin/bash
# Restores a backup next to the live data: database `orlik` into a new database `orlik_restored`. The live databases
# are not touched. Run as root:
#
#   sudo /opt/orlik/restore.sh             # the latest backup
#   sudo /opt/orlik/restore.sh 1a2b3c4d    # a chosen one; list: sudo docker compose run --rm restic snapshots
#
# After a trial drop the copy:
#   sudo docker compose exec postgres dropdb -U postgres orlik_restored
# To go live with it stop the backend, then rename both databases (ALTER DATABASE … RENAME TO …) and start it again.
set -euo pipefail
umask 077
cd "$(dirname "$(readlink -f "$0")")"

snapshot="${1:-latest}"
dumps="$(mktemp -d /var/tmp/orlik-restore.XXXXXX)"
trap 'rm -rf "$dumps"' EXIT

docker compose run --rm -T -v "$dumps:/restore" restic restore "$snapshot" --host orlik --target /restore </dev/null

for dump in "$dumps"/dumps/*.dump; do
  database="$(basename "$dump" .dump)"
  copy="${database}_restored"
  echo "Restoring $database into $copy"
  # Fails when the copy of an earlier restore still exists
  docker compose exec -T postgres createdb -U postgres -T template0 "$copy" </dev/null
  docker compose exec -T postgres psql -U postgres -qXc "REVOKE ALL ON DATABASE \"$copy\" FROM PUBLIC" </dev/null
  docker compose exec -T postgres pg_restore -U postgres --exit-on-error -d "$copy" <"$dump"
  # Going live needs the same owner as the original
  docker compose exec -T postgres psql -U postgres -qXv ON_ERROR_STOP=1 -c "DO \$\$ BEGIN
    EXECUTE format('ALTER DATABASE %I OWNER TO %I', '$copy',
      (SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = '$database'));
    END \$\$" </dev/null
  docker compose exec -T postgres psql -U postgres -d "$copy" -qXc "ANALYZE" -c "SELECT relname AS table,
    n_live_tup AS rows FROM pg_stat_user_tables ORDER BY relname" </dev/null
done
