# Universal POS Research Agent (Ktor)

A small, standalone Kotlin/Ktor service that discovers engineering discussions and open issues from GitHub for Universal POS improvement research. It deliberately stores no corpus and does not scrape Telegram chats/channels.

## Requirements
- JDK 21
- Gradle 8.14+ (or compatible wrapper)
- Optional `GITHUB_TOKEN` to increase GitHub API rate limits

## Run
```bash
export GITHUB_TOKEN=ghp_your_read_only_token # optional; never commit this
gradle run
```
Service listens on `http://localhost:8787`.

## API
```bash
curl -s http://localhost:8787/health
curl -s -X POST http://localhost:8787/research/github \
  -H 'Content-Type: application/json' \
  -d '{"query":"Kotlin Room WorkManager offline sync","maxResults":8}'
```

Search returns title, repository, URL, update timestamp, labels and a bounded 500-character excerpt. Results are source links for human triage, not recommendations automatically applied to the POS.

## Research themes
Try Kotlin coroutines/Flow, Jetpack Compose performance, Room migrations, WorkManager retry/idempotency, offline-first synchronization, Ktor, POS inventory integrity, Android security and accessibility.

## Telegram
Only process Telegram material that a user/group explicitly submits with permission and purpose-limited consent. This service does not join groups, scrape channel history, or harvest message datasets.
