# shellcheck shell=bash
# Shared by deploy.sh and restore.sh.
# shellcheck disable=SC2034

PROJECT_ID="gigs-app-474018"
PROJECT_REGION="europe-west1"
BUCKET="gs://$PROJECT_ID-backups"
PASSWORD_SECRET="gigs-database-password"

env_file="$(dirname "${BASH_SOURCE[0]}")/.env"
if [ ! -f "$env_file" ]; then
  echo "backup/.env is missing: copy backup/.env.example and fill it in" >&2
  exit 1
fi
# shellcheck source=/dev/null
. "$env_file"
: "${DATABASE_HOST:?is empty in backup/.env}" "${DATABASE_NAME:?is empty in backup/.env}" "${DATABASE_USER:?is empty in backup/.env}"

cloud() { gcloud --project="$PROJECT_ID" --quiet "$@"; }
