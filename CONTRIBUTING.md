# Contributing

## Stack (keep it as is)

- Android app: Kotlin, Jetpack Compose, Room, Hilt, Firebase (`app/`)
- Flutter app: Dart, Riverpod, sqflite (`universal_pos/`)
- Firestore security rules: `firestore.rules`, tested by `firestore.test.js`

## Workflow

1. Branch from `main` (`feat/...`, `fix/...`).
2. Keep changes small and focused; add or update tests with each change.
3. Run the checks below before opening a pull request. CI runs the same checks and blocks merges on failure.

## Local checks

| Area | Command |
| --- | --- |
| Android lint | `gradle :app:lintDebug` |
| Android unit tests | `gradle :app:testDebugUnitTest` |
| Flutter analyze | `cd universal_pos && flutter analyze` |
| Flutter tests | `cd universal_pos && flutter test tests` |
| Firestore rules | `npm ci && npm run test:rules:emulator` (needs Java 21 and `firebase-tools`) |

## Rules

- Never commit secrets (see `SECURITY.md`).
- Room schema changes require a migration in `AppDatabase.kt`; never rely on destructive migration for financial data.
- Use the document numbering service for invoice and receipt numbers; do not build numbers from timestamps or counts.
