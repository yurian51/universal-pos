# Startup Architecture Audit (2026-12-09)

Scope: Phase 1 and 2 of the startup redesign spec. This audit reads code only. No app code was changed. Gradle, a device, and Macrobenchmark were not available, so no timings are measured here.

## Current startup path

1. `UniversalPosApplication.onCreate` (`app/src/main/java/space/altavox/UniversalPosApplication.kt`) runs Hilt setup and, if a device backup restore is pending, installs it before anything opens Room.
2. `MainActivity.onCreate` (`MainActivity.kt`, line 88) runs, in order: `configureAppCheck`, a synchronous `FirebaseApp` init attempt, `enableEdgeToEdge`, then `setContent`.
3. `AppNavigation` (`MainActivity.kt`) gates in this order:
   - Firebase configured? If not, `MissingFirebaseConfigScreen`.
   - Signed in? If not, `AuthScreen`.
   - Per user: `LaunchedEffect` waits one frame, then on `Dispatchers.IO` opens `AppDatabase`, gets the Firestore instance, and resolves the lazy repository and export service. Only then is `workspaceWarm` set. Until then, `WorkspaceLoadingScreen` is shown.
   - Then `PosViewModel` is created, and its `uiState.isBootstrapping` flag decides what is shown.
4. `PosViewModel.bootstrapWorkspace` (`app/src/main/java/space/altavox/ui/PosViewModel.kt`, lines 600 to 643):
   - Calls `repository.ensureWorkspaceBootstrapped` inside `withTimeoutOrNull(15_000)`.
   - On success, calls `repository.resolvePlatformAdminUser(forceRefresh = true)`. This call is outside the timeout.
   - Reads the device language and loads the translation pack if needed.
   - Sets `isBootstrapping = false` and copies the profile into state.
   - On failure, sets `errorMessage`. `AppNavigation` then shows `BootstrapRecoveryScreen`.

## Findings

| # | Finding | Evidence | Severity |
|---|---|---|---|
| S1 | No platform SplashScreen API. The `androidx.core:core-splashscreen` dependency is absent, and `installSplashScreen` is not called. The first frame is the app's own UI. | Grep of `*.kts` and `*.toml` for `splashscreen` returned no matches. `MainActivity.onCreate` has no splash call. | Medium (spec requirement not met) |
| S2 | Workspace bootstrap requires network. Its success path depends on `ensureWorkspaceBootstrapped`, which can take up to 15 seconds before failing. The app cannot reach the POS on a cold start while offline, unless the repository serves a result from cache. Not verified: I did not read `ensureWorkspaceBootstrapped` itself. | `PosViewModel.kt` lines 602 to 606. | High (conflicts with offline-first requirement) |
| S3 | `resolvePlatformAdminUser(forceRefresh = true)` runs serially after bootstrap, with no timeout. A slow or offline network delays the POS. | `PosViewModel.kt` line 608, outside the `withTimeoutOrNull` block. | High |
| S4 | The Room and Firestore warm-up in `AppNavigation` runs before the ViewModel is created, on IO, and blocks the loading screen. This is correct for avoiding a first-use stall, but it is not measured. | `MainActivity.kt`, `LaunchedEffect(signedInUser.uid)`. | Medium (needs Macrobenchmark evidence) |
| S5 | `workspaceWarm` is held in Compose state keyed on the UID. Process death restarts the whole chain, and nothing persists which workspace was active. | `MainActivity.kt`, `key(signedInUser.uid)` and `remember(signedInUser.uid)`. | Medium |
| S6 | Recovery is a single screen for every failure. It shows the raw `localizedMessage` and offers retry or sign out. It doesn't classify auth, database, config, or sync errors, as the spec requires. | `BootstrapRecoveryScreen`, `MainActivity.kt`. | Medium |
| S7 | `setContent` reads `hasInternet` from a `callbackFlow` with `conflate`. This does not block startup. | `networkConnectivityFlow()` in `MainActivity.kt`. | Info |
| S8 | Bootstrap errors are logged with `Log.e` and the raw exception. Error text is shown in the UI unfiltered. | `PosViewModel.kt` lines 634 and 638. | Low (privacy review needed) |

## Not yet audited

- `ensureWorkspaceBootstrapped`, `resolvePlatformAdminUser`, and session expiry handling in the repository.
- Pending offline queue restoration: `observeOfflineQueue` is read, but its replay logic isn't.
- Macrobenchmark baseline. Warm-launch, cached-workspace, and cold-launch times have not been measured.
- Compose UI, accessibility, and localization for the startup screens.

## Recommended next steps

1. Move `resolvePlatformAdminUser` inside a bounded call, or run it after the POS is interactive. This removes S3 without changing its result.
2. Read `ensureWorkspaceBootstrapped` to confirm whether it can return from the local cache while offline. S2 depends on that answer.
3. Add `core-splashscreen`, then keep the splash visible only until `StartupState` is ready. Do not add delays.
4. Replace the single recovery screen with classified states, using the error categories in the spec.
5. Measure with Macrobenchmark on a device before any performance claim.
