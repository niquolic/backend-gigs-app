#!/usr/bin/env bash
# Backs up a small database with the real tables, then checks what is kept and what is refused. Needs Docker only.
set -euo pipefail
cd "$(dirname "$0")"
migrations="$PWD/../src/main/resources/db/migration"

run="showmory-backup-test-$$"
cleanup() {
  docker rm -f "$run" >/dev/null 2>&1 || true
  docker volume rm "$run" >/dev/null 2>&1 || true
  docker network rm "$run" >/dev/null 2>&1 || true
}
trap cleanup EXIT
fail() { echo "FAILED: $1" >&2; exit 1; }

docker build --quiet --tag "$run" . >/dev/null
docker network create "$run" >/dev/null
docker volume create "$run" >/dev/null
docker run --rm --user root --entrypoint chown -v "$run:/backups" "$run" postgres:postgres /backups
docker run --detach --name "$run" --network "$run" --network-alias database -e POSTGRES_PASSWORD=test postgres:18-alpine >/dev/null
sql() { docker exec -i "$run" psql -h localhost -U postgres -v ON_ERROR_STOP=1 -q "$@"; }
for _ in $(seq 30); do sql -c "select 1" >/dev/null 2>&1 && break; sleep 1; done

backup() {
  docker run --rm --network "$run" -v "$run:/backups" -e PGHOST=database -e PGDATABASE=postgres -e PGUSER=postgres \
    -e PGPASSWORD=test "$@" "$run"
}
# The test database has no certificate.
without_tls=(-e PGSSLMODE=disable -e PGSSLROOTCERT=)
kept() { docker run --rm --entrypoint sh -v "$run:/backups" "$run" -c 'ls /backups | wc -l'; }

while read -r migration; do sql < "$migration"; done < <(find "$migrations" -name 'V*.sql' | sort -V)

if output="$(backup "${without_tls[@]}" 2>&1)"; then fail "an empty database was accepted"; fi
grep -q "The copy is empty" <<< "$output" || fail "an empty database was refused for another reason: $output"
[ "$(kept)" -eq 0 ] || fail "an empty backup was kept"

sql <<'SQL'
insert into users (id, login, password_hash) values ('00000000-0000-0000-0000-000000000001', 'Zoé', 'x');
insert into venues (name, city, country) values ('Zénith', 'Lille', 'France');
insert into gigs (id, user_id, venue_id, gig_date)
select gen_random_uuid(), '00000000-0000-0000-0000-000000000001', id, '2026-12-29' from venues;
SQL

if backup 2>/dev/null; then fail "a connection without encryption was accepted"; fi
[ "$(kept)" -eq 0 ] || fail "a backup was kept after a refused connection"

output="$(backup "${without_tls[@]}")" || fail "the backup did not work"
grep -q "1 members, 1 gigs" <<< "$output" || fail "the backup does not have the expected content: $output"
[ "$(kept)" -eq 1 ] || fail "the backup was not kept"
echo "OK"
