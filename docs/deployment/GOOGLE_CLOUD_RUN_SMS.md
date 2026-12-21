# Deploying Universal POS SMS Gateway to Google Cloud Run

## 1. Prerequisites
- Google Cloud SDK (`gcloud`) authenticated to your GCP / Firebase project
- APIs enabled: `run.googleapis.com`, `secretmanager.googleapis.com`, `cloudbuild.googleapis.com`, `artifactregistry.googleapis.com`

## 2. Create Google Secret Manager Secrets
```bash
# 32-byte base64 or hex key used for AES-256-GCM per-tenant key encryption
openssl rand -base64 32 | gcloud secrets create universal-pos-sms-enc-key --data-file=-

# Optional platform-wide UPESI SMS API key fallback (for tenants using Platform Managed mode)
printf '%s' 'usms_live_your_platform_key' | gcloud secrets create upesi-sms-api-key --data-file=-
```

## 3. Deploy Using Included Script
Run the automated Cloud Run script in `universal_pos/backend/deploy/deploy-cloud-run.sh`:
```bash
GCP_PROJECT_ID="your-gcp-project-id" \
GCP_REGION="europe-west1" \
CLOUD_RUN_SERVICE="universal-pos-sms-prod" \
FIRESTORE_DATABASE_ID="your-firestore-db-id" \
./universal_pos/backend/deploy/deploy-cloud-run.sh
```

The script:
1. Builds the multi-stage non-root Node.js 22 image (`universal_pos/backend/Dockerfile`).
2. Grants the Cloud Run runtime service account `roles/secretmanager.secretAccessor` for `APP_ENCRYPTION_KEY` and `UPESI_SMS_API_KEY`.
3. Deploys with `--no-allow-unauthenticated` (or HTTPS public endpoint enforcing Firebase Auth JWT inside Express middleware as needed for Android mobile clients).

## 4. Connect the Deployed Service in Universal POS
Copy the resulting `https://<service>-<hash>.a.run.app` URL into **SMS Center -> Connect UPESI** inside the Android app.
