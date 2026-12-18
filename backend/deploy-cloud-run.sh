#!/usr/bin/env bash
set -euo pipefail

: "${GCP_PROJECT_ID:?Set GCP_PROJECT_ID to your Google Cloud project ID}"
: "${GCP_REGION:?Set GCP_REGION to your Cloud Run region}"
: "${GCP_SERVICE_ACCOUNT:?Set GCP_SERVICE_ACCOUNT to the Cloud Run service account email}"

service="${CLOUD_RUN_SERVICE:-ai-calorie-tracker}"
anthropic_version="${ANTHROPIC_SECRET_VERSION:-1}"
backend_version="${BACKEND_SECRET_VERSION:-1}"

if [[ ! "$anthropic_version" =~ ^[1-9][0-9]*$ || ! "$backend_version" =~ ^[1-9][0-9]*$ ]]; then
    echo "Secret versions must be positive version numbers, not 'latest'." >&2
    exit 1
fi

backend_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"

gcloud run deploy "$service" \
    --project="$GCP_PROJECT_ID" \
    --region="$GCP_REGION" \
    --source="$backend_dir" \
    --service-account="$GCP_SERVICE_ACCOUNT" \
    --set-secrets="ANTHROPIC_API_KEY=anthropic-api-key:$anthropic_version,BACKEND_API_KEY=calorie-tracker-backend-key:$backend_version" \
    --allow-unauthenticated \
    --min-instances=0 \
    --max-instances=1 \
    --concurrency=2 \
    --memory=512Mi \
    --timeout=120 \
    --quiet
