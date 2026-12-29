#!/usr/bin/env bash
# Restores a backup into a NEW database, next to the current one, which is never changed.
#   ./backup/restore.sh <new database>          last daily backup
#   ./backup/restore.sh <new database> <file>   a backup kept on this computer
set -euo pipefail

if [ $# -lt 1 ] || [ $# -gt 2 ]; then
  sed -n '2,4s/^# *//p' "$0" >&2
  exit 1
fi
target="$1"
file="${2:-}"
if ! [[ "$target" =~ ^[a-z][a-z0-9_]*$ ]]; then
  echo "The name of the database can only contain small letters, digits and _" >&2
  exit 1
fi
. "$(dirname "$0")/settings.sh"

if [ -z "$file" ]; then
  work="$(mktemp -d)"
  trap 'rm -rf "$work"' EXIT
  # The names contain the date, so the last one is the most recent.
  latest="$(cloud storage ls "$BUCKET/showmory-*.dump" | sort | tail -n 1)"
  file="$work/$(basename "$latest")"
  cloud storage cp "$latest" "$file"
fi
if [ ! -s "$file" ]; then
  echo "This file is missing or empty: $file" >&2
  exit 1
fi

PGPASSWORD="$(cloud secrets versions access latest --secret="$PASSWORD_SECRET")"
export PGPASSWORD
postgres() {
  docker run --rm -i -e PGPASSWORD -e PGHOST="$DATABASE_HOST" -e PGUSER="$DATABASE_USER" \
    -e PGSSLMODE="${PGSSLMODE:-verify-full}" -e PGSSLROOTCERT="${PGSSLROOTCERT-system}" -e PGCONNECT_TIMEOUT=30 \
    postgres:18-alpine "$@"
}

echo "Restoring $(basename "$file") into $target"
# Fails when the database already exists: nothing can be overwritten.
postgres createdb --maintenance-db="$DATABASE_NAME" "$target" </dev/null
# Everything or nothing. PostgreSQL 16 and older do not know the setting that is removed here.
# shellcheck disable=SC2016
postgres bash -o pipefail -c 'pg_restore --no-owner --no-privileges --file=- \
  | sed "/^SET transaction_timeout = 0;$/d" \
  | psql -d "$0" --quiet --single-transaction -v ON_ERROR_STOP=1 >/dev/null' "$target" < "$file"
postgres psql -d "$target" -c "select (select count(*) from users) as members, (select count(*) from gigs) as gigs, (select max(gig_date) from gigs) as last_gig" </dev/null
echo "Restored. The website still uses the former database: follow docs/backup.md to switch."
