#!/usr/bin/env bash
set -euo pipefail

# Universal POS — Google Cloud Run Deployment Script (UPESI SMS + FimiPay + Scheduler)
# Usage:
#   PROJECT_ID="your-gcp-project" REGION="europe-west1" ENV_NAME="dev" ./deploy/deploy-cloud-run.sh
#
# Pre-requisites:
#   1. gcloud auth login
#   2. gcloud services enable run.googleapis.com secretmanager.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com
#   3. Create Secret Manager secrets (replace <env> with dev or prod):
#        upesi-sms-api-key-<env>
#        upesi-app-encryption-key-<env>
#        internal-job-secret-<env>
#      Optional (when ENABLE_FIMIPAY_SECRETS=true):
#        fimipay-public-id-<env>
#        fimipay-secret-key-<env>
#        fimipay-webhook-secret-<env>
#        fimipay-encryption-master-secret-<env>
#      Optional (when USE_POSTGRES=true):
#        universal-pos-database-url-<env>

PROJECT_ID="${PROJECT_ID:?Set PROJECT_ID}"
REGION="${REGION:-europe-west1}"
ENV_NAME="${ENV_NAME:-dev}" # dev or prod
SERVICE_NAME="${SERVICE_NAME:-universal-pos-backend-${ENV_NAME}}"
UPESI_ENV="${UPESI_SMS_ENVIRONMENT:-$([ "$ENV_NAME" = "prod" ] && echo "production" || echo "sandbox")}"
FIMIPAY_ENV="${FIMIPAY_ENVIRONMENT:-$([ "$ENV_NAME" = "prod" ] && echo "production" || echo "sandbox")}"
FIRESTORE_DB_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605}"
DEFAULT_CORS="$([ "$ENV_NAME" = "prod" ] && echo "https://altavox.space,https://www.altavox.space" || echo "https://altavox.space,https://www.altavox.space,http://localhost:3000")"
CORS_ORIGINS="${CORS_ALLOWED_ORIGINS:-$DEFAULT_CORS}"
ALLOW_UNAUTHENTICATED="${ALLOW_UNAUTHENTICATED:-true}"
ENABLE_FIMIPAY_SECRETS="${ENABLE_FIMIPAY_SECRETS:-false}"
USE_POSTGRES="${USE_POSTGRES:-false}"

ENV_VARS="NODE_ENV=production,TRUST_PROXY_HOPS=1,ENABLE_IN_PROCESS_RETRY_WORKER=false,UPESI_SMS_BASE_URL=https://upesisms.com,UPESI_SMS_ENVIRONMENT=${UPESI_ENV},FIMIPAY_BASE_URL=https://fimipay.com/api/v1,FIMIPAY_ENVIRONMENT=${FIMIPAY_ENV},FIRESTORE_DATABASE_ID=${FIRESTORE_DB_ID},FIREBASE_PROJECT_ID=${PROJECT_ID},CORS_ALLOWED_ORIGINS=${CORS_ORIGINS}"

SECRETS="UPESI_SMS_API_KEY=upesi-sms-api-key-${ENV_NAME}:latest,APP_ENCRYPTION_KEY=upesi-app-encryption-key-${ENV_NAME}:latest,INTERNAL_JOB_SECRET=internal-job-secret-${ENV_NAME}:latest"

if [ "${ENABLE_FIMIPAY_SECRETS}" = "true" ]; then
  SECRETS="${SECRETS},FIMIPAY_PUBLIC_ID=fimipay-public-id-${ENV_NAME}:latest,FIMIPAY_SECRET_KEY=fimipay-secret-key-${ENV_NAME}:latest,FIMIPAY_WEBHOOK_SECRET=fimipay-webhook-secret-${ENV_NAME}:latest,FIMIPAY_ENCRYPTION_MASTER_SECRET=fimipay-encryption-master-secret-${ENV_NAME}:latest"
fi

if [ "${USE_POSTGRES}" = "true" ]; then
  SECRETS="${SECRETS},DATABASE_URL=universal-pos-database-url-${ENV_NAME}:latest"
fi

AUTH_FLAG="--no-allow-unauthenticated"
if [ "${ALLOW_UNAUTHENTICATED}" = "true" ]; then
  # Public HTTPS ingress; Express verifies Firebase ID tokens, HMAC webhooks, and internal job secrets.
  AUTH_FLAG="--allow-unauthenticated"
fi

echo "Deploying ${SERVICE_NAME} to Cloud Run (${REGION}) in project ${PROJECT_ID}..."

gcloud run deploy "${SERVICE_NAME}" \
  --project="${PROJECT_ID}" \
  --region="${REGION}" \
  --source="." \
  --platform="managed" \
  "${AUTH_FLAG}" \
  --port="8080" \
  --min-instances="$([ "$ENV_NAME" = "prod" ] && echo "1" || echo "0")" \
  --max-instances="$([ "$ENV_NAME" = "prod" ] && echo "20" || echo "10")" \
  --cpu="1" \
  --memory="512Mi" \
  --timeout="30s" \
  --set-env-vars="${ENV_VARS}" \
  --set-secrets="${SECRETS}"

SERVICE_URL="$(gcloud run services describe "${SERVICE_NAME}" --project="${PROJECT_ID}" --region="${REGION}" --format='value(status.url)')"
echo "Deployed URL: ${SERVICE_URL}"
echo "Verify health probes:"
echo "  curl -sf ${SERVICE_URL}/health/live"
echo "  curl -sf ${SERVICE_URL}/health/ready"
echo "Custom domain mapping (one-time per domain):"
echo "  gcloud beta run domain-mappings create --service=${SERVICE_NAME} --domain=$([ "$ENV_NAME" = "prod" ] && echo "api.altavox.space" || echo "api-dev.altavox.space") --region=${REGION} --project=${PROJECT_ID}"
