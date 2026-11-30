# Universal POS - AI Data Analyst

Huduma ya uchambuzi wa data (AI) ya mfumo wa Universal POS. Pakia CSV zilizotolewa kutoka kwenye app ya POS (mauzo, stock, wateja, wasambazaji, gharama), uliza swali la biashara, na Gemini Managed Agent itachambua data kwa Python/Pandas na kurudisha ripoti yenye chati.

An AI analytics service for Universal POS. Upload CSV exports from the POS apps, ask a business question, and a Gemini Managed Agent analyses the data with Python/Pandas and returns an interactive report.

## Mahali pake kwenye mfumo / Where it fits

| Sehemu | Lugha | Kazi |
| --- | --- | --- |
| `app/` | Kotlin (Jetpack Compose) | App ya Android; uchambuzi wa haraka ndani ya kifaa (`domain/analyst`) na export ya CSV |
| `universal_pos/` | Dart (Flutter) | Toleo la Flutter |
| `services/ai-data-analyst/` | TypeScript (Express + React) na Python (agent skills) | Uchambuzi wa kina kwa AI upande wa server |

The Android on-device analyst (`app/src/main/java/space/altavox/domain/analyst`) stays the offline path. This service is the online, deep-analysis path. The Gemini API key lives only on this server, never in the mobile apps.

## Kuendesha / Run locally

Requires Node.js 20+.

```bash
cd services/ai-data-analyst
npm ci
cp .env.example .env.local   # weka GEMINI_API_KEY
npm run dev                  # http://localhost:3000
```

## Docker

```bash
cd infra
docker compose --profile analyst up -d ai-data-analyst
```

## Environment variables

| Jina | Lazima | Maelezo |
| --- | --- | --- |
| `GEMINI_API_KEY` | Ndiyo | Gemini API key (server only) |
| `PORT` | Hapana | Default `3000` |
| `PUBLIC_SERVER_URL` | Hapana | Public URL used for chart links |
| `GCS_ALLOWED_BUCKETS` | Hapana | Comma-separated buckets allowed for `gs://` datasets larger than 1 MB |
| `DAILY_QUOTA_LIMIT` | Hapana | Daily analysis limit per client in production |

## API

- `POST /api/upload` - multipart field `file`, CSV up to 1 MB inline
- `POST /api/analyze` - start an analysis (streamed)
- `POST /api/abort/:generationId` - cancel a running analysis
- `GET /api/quota` - remaining daily quota
- `GET /api/health` - health check

## Checks

```bash
npm run lint   # tsc --noEmit
npm test       # node --test
```
