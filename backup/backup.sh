#!/usr/bin/env bash
# Saves the database into BACKUP_DIR, after checking that the copy can really be restored.
# The database comes from the usual PostgreSQL variables: PGHOST, PGDATABASE, PGUSER and PGPASSWORD.
# Deleting old backups is left to the storage. It must stay possible to run this outside Google Cloud.
set -euo pipefail
umask 077

: "${PGHOST:?}" "${PGDATABASE:?}" "${PGUSER:?}" "${PGPASSWORD:?}"
BACKUP_DIR="${BACKUP_DIR:-/backups}"

work="$(mktemp -d)"
cleanup() {
  if [ -f "$work/data/postmaster.pid" ]; then
    pg_ctl -D "$work/data" -m immediate stop >/dev/null || true
  fi
  rm -rf "$work"
}
trap cleanup EXIT

name="showmory-$(date -u +%Y-%m-%dT%H%M%SZ).dump"
echo "Saving the database"
pg_dump --format=custom --no-owner --no-privileges --file="$work/$name"

# From here, nothing may reach the real database: the check only knows a temporary one, without any network.
unset PGHOST PGPORT PGDATABASE PGUSER PGPASSWORD PGSSLMODE PGSSLROOTCERT
echo "Restoring the copy into a temporary database"
initdb -D "$work/data" --username=postgres --auth=trust --encoding=UTF8 --no-sync >/dev/null
pg_ctl -D "$work/data" -l "$work/postgres.log" -w start \
  -o "-c listen_addresses='' -c unix_socket_directories='$work' -c fsync=off" >/dev/null \
  || { cat "$work/postgres.log" >&2; exit 1; }
export PGHOST="$work" PGUSER=postgres
createdb verification
pg_restore --exit-on-error --no-owner --dbname=verification "$work/$name"
count() { psql -d verification -v ON_ERROR_STOP=1 -Atc "select count(*) from $1"; }
users="$(count users)"
gigs="$(count gigs)"
if [ "$users" -eq 0 ] || [ "$gigs" -eq 0 ]; then
  echo "The copy is empty ($users members, $gigs gigs): it is not kept" >&2
  exit 1
fi

cp "$work/$name" "$BACKUP_DIR/$name"
cmp "$work/$name" "$BACKUP_DIR/$name"
echo "Saved $name: $users members, $gigs gigs, $(wc -c < "$work/$name") bytes"

# Healthchecks.io sends an email when this message does not come. A failure therefore needs no code of its own.
if [ -n "${HEALTHCHECK_URL:-}" ]; then
  for attempt in 1 2 3; do
    if wget -q -T 10 -O /dev/null "$HEALTHCHECK_URL"; then exit; fi
    sleep "$attempt"
  done
  echo "The backup is saved, but Healthchecks.io could not be told" >&2
fi
