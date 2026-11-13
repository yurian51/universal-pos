#!/usr/bin/env bash
set -euo pipefail

# Universal POS - Google Cloud Run Companion API Deployment Script
# Prerequisites: gcloud CLI authenticated, Cloud SQL PostgreSQL instance created,
# and secrets configured in Secret Manager.

PROJECT_ID="${PROJECT_ID:?Set PROJECT_ID}"
REGION="${REGION:-europe-west1}"
SERVICE_NAME="${SERVICE_NAME:-universal-pos-api}"
CLOUD_SQL_INSTANCE="${CLOUD_SQL_INSTANCE:?Set CLOUD_SQL_INSTANCE (project:region:instance)}"
IMAGE="gcr.io/${PROJECT_ID}/${SERVICE_NAME}:latest"

echo "Building container image ${IMAGE}..."
gcloud builds submit --project "${PROJECT_ID}" --tag "${IMAGE}" -f infra/Dockerfile.api .

echo "Deploying ${SERVICE_NAME} to Cloud Run (${REGION})..."
gcloud run deploy "${SERVICE_NAME}" \
  --project "${PROJECT_ID}" \
  --region "${REGION}" \
  --image "${IMAGE}" \
  --platform managed \
  --no-allow-unauthenticated \
  --add-cloudsql-instances "${CLOUD_SQL_INSTANCE}" \
  --set-env-vars "NODE_ENV=production,FIREBASE_PROJECT_ID=${PROJECT_ID}" \
  --min-instances 0 \
  --max-instances 10

echo "Deployment complete."
