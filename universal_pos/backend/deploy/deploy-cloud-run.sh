#!/usr/bin/env bash
set -euo pipefail

# Universal POS x UPESI SMS — Google Cloud Run Deployment Script
# Usage:
#   PROJECT_ID="your-gcp-project" REGION="europe-west1" ENV_NAME="dev" ./deploy/deploy-cloud-run.sh
#
# Pre-requisites:
#   1. gcloud auth login
#   2. gcloud services enable run.googleapis.com secretmanager.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com
#   3. Create Secret Manager secrets:
#        upesi-sms-api-key-<env>
#        upesi-app-encryption-key-<env>

PROJECT_ID="${PROJECT_ID:?Set PROJECT_ID}"
REGION="${REGION:-europe-west1}"
ENV_NAME="${ENV_NAME:-dev}" # dev or prod
SERVICE_NAME="universal-pos-sms-${ENV_NAME}"
UPESI_ENV="${UPESI_SMS_ENVIRONMENT:-$([ "$ENV_NAME" = "prod" ] && echo "production" || echo "sandbox")}"
FIRESTORE_DB_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605}"

echo "Deploying ${SERVICE_NAME} to Cloud Run (${REGION}) in project ${PROJECT_ID}..."

gcloud run deploy "${SERVICE_NAME}" \
  --project="${PROJECT_ID}" \
  --region="${REGION}" \
  --source="." \
  --platform="managed" \
  --no-allow-unauthenticated \
  --min-instances="$([ "$ENV_NAME" = "prod" ] && echo "1" || echo "0")" \
  --max-instances="10" \
  --cpu="1" \
  --memory="512Mi" \
  --timeout="30s" \
  --set-env-vars="NODE_ENV=production,UPESI_SMS_BASE_URL=https://upesisms.com,UPESI_SMS_ENVIRONMENT=${UPESI_ENV},FIRESTORE_DATABASE_ID=${FIRESTORE_DB_ID},FIREBASE_PROJECT_ID=${PROJECT_ID}" \
  --set-secrets="UPESI_SMS_API_KEY=upesi-sms-api-key-${ENV_NAME}:latest,APP_ENCRYPTION_KEY=upesi-app-encryption-key-${ENV_NAME}:latest"

echo "Cloud Run deployment command completed for ${SERVICE_NAME}."
echo "NOTE: Android clients authenticate with Firebase ID tokens; if using Cloud Run IAM invoker, grant/configure public HTTPS endpoint + Express Firebase ID token middleware."
