#!/usr/bin/env bash
# Installs the daily backup on Google Cloud, then makes a first one. Can be run again after any change.
set -euo pipefail
cd "$(dirname "$0")"
. ./settings.sh
: "${HEALTHCHECK_URL:?is empty in backup/.env: without it, nobody is told about a missing backup}"

JOB="showmory-backup"
ACCOUNT="$JOB@$PROJECT_ID.iam.gserviceaccount.com"
IMAGE="$PROJECT_REGION-docker.pkg.dev/$PROJECT_ID/gigs-app-frontend/$JOB:latest"

# A new account takes a few seconds to be known everywhere.
retry() {
  local attempt
  for attempt in 1 2 3 4 5; do
    "$@" >/dev/null && return
    echo "   new try in 10 seconds ($attempt/5)"
    sleep 10
  done
  return 1
}

echo "1/6 Google Cloud services"
cloud services enable run.googleapis.com cloudscheduler.googleapis.com secretmanager.googleapis.com storage.googleapis.com

echo "2/6 Account of the backup, which can only read the password, write backups and start itself"
cloud iam service-accounts describe "$ACCOUNT" >/dev/null 2>&1 \
  || cloud iam service-accounts create "$JOB" --display-name="Daily backup of the database"
retry cloud secrets add-iam-policy-binding "$PASSWORD_SECRET" \
  --member="serviceAccount:$ACCOUNT" --role=roles/secretmanager.secretAccessor

echo "3/6 Private storage in Belgium: 30 days, then 7 more days in the bin"
cloud storage buckets describe "$BUCKET" >/dev/null 2>&1 \
  || cloud storage buckets create "$BUCKET" --location="$PROJECT_REGION" \
    --uniform-bucket-level-access --public-access-prevention
cloud storage buckets update "$BUCKET" --uniform-bucket-level-access --public-access-prevention \
  --lifecycle-file=lifecycle.json --soft-delete-duration=7d
retry cloud storage buckets add-iam-policy-binding "$BUCKET" \
  --member="serviceAccount:$ACCOUNT" --role=roles/storage.objectUser

echo "4/6 Image"
docker buildx build --builder desktop-linux --platform linux/amd64 -t "$IMAGE" --push .

echo "5/6 Job and its schedule, every night at 3:30 in Paris"
# 70 is the "postgres" user of the image.
cloud run jobs deploy "$JOB" --region="$PROJECT_REGION" --image="$IMAGE" --service-account="$ACCOUNT" \
  --cpu=1 --memory=1Gi --task-timeout=15m --max-retries=1 \
  --set-secrets="PGPASSWORD=$PASSWORD_SECRET:latest" \
  --set-env-vars="^|^PGHOST=$DATABASE_HOST|PGDATABASE=$DATABASE_NAME|PGUSER=$DATABASE_USER|HEALTHCHECK_URL=$HEALTHCHECK_URL" \
  --add-volume="name=backups,type=cloud-storage,bucket=${BUCKET#gs://},mount-options=uid=70;gid=70" \
  --add-volume-mount="volume=backups,mount-path=/backups"
retry cloud run jobs add-iam-policy-binding "$JOB" --region="$PROJECT_REGION" \
  --member="serviceAccount:$ACCOUNT" --role=roles/run.invoker

action=create
if cloud scheduler jobs describe "$JOB" --location="$PROJECT_REGION" >/dev/null 2>&1; then action=update; fi
cloud scheduler jobs "$action" http "$JOB" --location="$PROJECT_REGION" \
  --schedule="30 3 * * *" --time-zone="Europe/Paris" --http-method=POST --max-retry-attempts=3 \
  --uri="https://run.googleapis.com/v2/projects/$PROJECT_ID/locations/$PROJECT_REGION/jobs/$JOB:run" \
  --oauth-service-account-email="$ACCOUNT"

echo "6/6 First backup"
cloud run jobs execute "$JOB" --region="$PROJECT_REGION" --wait
cloud storage ls --long "$BUCKET"
echo "Done."
