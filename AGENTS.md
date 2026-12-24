# AGENTS.md — Routine Manager (Android & Wear OS)

Authoritative guide for autonomous AI agents and contributors working in this multi-module repository (`applicationId = "com.routinemanager.app"`, debug suffix `".debug"`, phone Kotlin namespace `com.forge.workout`, watch Kotlin namespace `com.forge.workout.wear`).

## 1. Repository & Module Map

| Module / Path | Type | Responsibility |
|---|---|---|
| `:app` (`app/`) | Android Application (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 37` minor `2`) | Phone app: Room v7 persistence, DataStore, Supabase Auth/Sync/Coaching, Gemini AI, foreground service, home-screen widget, Wear OS bridge, Warm Monolith Compose UI |
| `:wear` (`wear/`) | Android Wear OS App (`minSdk = 30`, `targetSdk = 36`, `compileSdk = 37` minor `2`) | Companion watch app: Data Layer sync, clock-skew-safe monotonic rest alerts, Ongoing Activity timer, modular Wear Compose Material 3 UI |
| `:wear-protocol` (`wear-protocol/`) | Pure Kotlin JVM (`jvmToolchain(17)`) | Android-free wire DTOs (`WearWorkoutSnapshot`, `WearCommand`, `WearProtocolPaths`, `WearProtocolCodec`) shared by `:app` and `:wear` |
| `scripts/` | Release & Store CLI | `play-publish.mjs` (Google Play AAB upload), `play-upload-graphics.mjs` (Play Store graphics), `generate-play-store-assets.py` (HTML/SVG → PNG asset generator) |
| `.github/workflows/` | CI / Release | `ci.yml` (`verifyAll`), `release.yml` (`testAll` + signed phone & Wear AABs), `play-store-graphics.yml` |
| `docs/` | Technical & Historical Docs | See **Sources of Truth** below — do NOT treat historical v1 baseline docs as current code |

## 2. Stack & Toolchain

Canonical versions live in [gradle/libs.versions.toml](gradle/libs.versions.toml) and [gradle/wrapper/gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties). Current snapshot:

- **Build**: Gradle `9.9.3`, AGP `9.5.3`, Kotlin `2.5.0`, KSP `2.3.15`, Java/JVM bytecode target `17`
- **Phone UI**: Jetpack Compose BOM `2026.12.00`, Material 3, Navigation Compose `2.10.2`, Coil `2.7.0`
- **Persistence & Network**: Room `2.8.5` (`exportSchema = true`), DataStore `1.3.0`, Kotlinx Serialization `1.13.0`, OkHttp `5.5.1`, AndroidX Browser `1.10.0`
- **Wear OS**: Wear Compose `1.5.0`, Wear Ongoing `1.1.1`, Play Services Wearable `20.0.1`
- **Play Bundle Locale Rule**: Both `app/build.gradle.kts` and `wear/build.gradle.kts` set `bundle.language.enableSplit = false` so the in-app runtime ES/EN switcher always has both locales available in AAB installs.

## 3. Sources of Truth

### Authoritative Code & Config (Always Trust Over Docs)
- Dependencies & versions: `gradle/libs.versions.toml`
- DI graph & lifecycle startup: `app/src/main/java/com/forge/workout/di/AppContainer.kt` and `ForgeApplication.kt`
- Database schema & migrations: `app/src/main/java/com/forge/workout/data/local/ForgeDatabase.kt` (`version = 7`), `Entities.kt`, `SyncEntities.kt`, and `app/schemas/com.forge.workout.data.local.ForgeDatabase/7.json`
- Theme tokens & default accent: `app/src/main/java/com/forge/workout/ui/theme/Color.kt`, `Theme.kt`, `domain/model/MetricsModels.kt`, `wear/.../ui/WearTheme.kt` (**default is `ThemeColor.VIBRANT`**, NOT `COBALT`)
- Active workout external actions: `app/src/main/java/com/forge/workout/service/ActiveWorkoutActionController.kt`
- RemoteViews strings & theme style: `app/src/main/java/com/forge/workout/service/LockScreenNotificationUiSupport.kt`
- Keystore encryption helper: `app/src/main/java/com/forge/workout/data/security/KeystoreAesGcmCipher.kt`
- Cloud wire codec: `app/src/main/java/com/forge/workout/data/sync/PwaSyncCodec.kt`
- Watch wire protocol: `wear-protocol/src/main/kotlin/com/forge/workout/wear/protocol/WearProtocol.kt`

### Living Technical Docs (Keep Updated With Code)
- `docs/ARCHITECTURE.md` — package map, DI, Room v1–v7 migrations, services, widget, Wear OS
- `docs/BACKEND_INTEGRATION.md` — Supabase Auth PKCE, 8-table sync, Realtime, Coaching, Gemini proxy/BYOK, deep links
- `docs/DESIGN_SYSTEM.md` — Warm Monolith tokens, typography, `ThemeColor.VIBRANT` default, Wear OLED palette
- `docs/RELEASE_AND_SIGNING.md` — keystore, local/CI signing, R8/ProGuard, `assetlinks.json`, Play publishing
- `docs/TESTING_GUIDE.md` — emulator/device QA guide (`.debug` package) and verification commands
- `docs/UX_REDESIGN.md` — current 4-tab UX blueprint

### Historical Baseline Docs (NOT Authoritative for Current Code)
- `docs/PRODUCT_SPEC.md`, `docs/IMPLEMENTATION_PLAN.md`, `docs/USER_FLOWS.md`, `docs/DOMAIN_MODEL.md`, `docs/FEATURE_PARITY_MATRIX.md`
- Treat these solely as historical v1/milestone context; they contain retired names/themes/schemas (`Precision Atelier`, Room v1/v5, Cobalt default, v1 tab layout).

## 4. Architecture & Layer Boundaries

- **Manual DI only**: Everything is wired in `AppContainer.kt` and held by `ForgeApplication`. Do not introduce Hilt/Dagger unless explicitly requested.
- **Phone (`:app`)**:
  - `domain/` — pure Kotlin models and engines (`WorkoutEngine`, `WorkoutModalityRunnerController`, `StatsEngine`, `MesocycleEngine`, `RoutineGeneratorEngine`, `StandaloneTimersController`, `PlateCalculator`, `ActiveWorkoutFocusStore`, `RestTimerCompletionClaimer`, `LockScreenWorkoutNotificationFormatter`, `WearWorkoutSnapshotMapper`, `ForgeExporters`, `RoutineShareCodec`). Keep free of Android UI dependencies.
  - `data/` — `local/` (Room v7), `preferences/` (DataStore), `repository/` (including `AssetExerciseCatalogRepository`), `security/` (`KeystoreAesGcmCipher`), `backup/` (`ForgeBackupManager` v2, `SetCounterBackupImporter`, `LegacyMigrationHelper`), `auth/` (Supabase PKCE), `sync/` (offline-first LWW outbox + Realtime), `coaching/`, `ai/` (Gemini + `ExerciseAiAutofillService`).
  - `service/` — `ActiveWorkoutActionController` (single `Mutex` for notification, widget, and watch actions), `RestTimerForegroundService` (hosts both active-workout lock-screen notification and rest timer countdown via shared `runRestCountdownWatch`), `ActiveWorkoutNotificationCoordinator` (also refreshes home-screen widget), `LockScreenNotificationUiSupport`, `ModalityTimerNotificationHelper`, `AlertPlayer`, `VoiceCuePlayer`, `WearWorkoutSyncBridge`, `WearWorkoutCommandProcessor`, `WearWorkoutCommandListenerService`.
  - `widget/` — `ActiveWorkoutWidgetProvider` (exported ONLY for `APPWIDGET_UPDATE`) and `ActiveWorkoutWidgetActionReceiver` (`android:exported="false"` for all interactive widget button broadcasts).
  - `ui/` — Compose screens, ViewModels, `ui/theme/` (Warm Monolith, `VIBRANT` default), `ui/components/`, `ui/navigation/`, `ui/i18n/`. Keep high-frequency clocks isolated (`produceState` in leaf composables, never in root ViewModel `uiState`).
- **Watch (`:wear`)**:
  - `data/` — `WearWorkoutRepository` (monotonic `updatedAtEpochMs` dedup, cached `nodeId` retry, debounced `requestSync`), `WearClockAnchor` (anchors phone timestamps to `SystemClock.elapsedRealtime()` against watch↔phone skew), `WearDataListenerService` (releases `DataEventBuffer` in `finally`), `WearRestAlertScheduler` (`ELAPSED_REALTIME_WAKEUP`), `WearRestAlertReceiver` (validates snapshot before alerting, reuses `WearApplication.alertPlayer`), `WearOngoingActivityHelper` (`Status.TimerPart` countdown), `WearAlertPlayer` (`STREAM_ALARM`, `Dispatchers.IO`), `WearHaptics`, `WearLocalization`.
  - `ui/` — `WearWorkoutScreen` (root pager + `RESUMED`-only alert loop), `WearRestWatchView` (isolated 4 Hz ticker), `WearQuickAdjustPage` (`RotaryStepAccumulator`), `WearOutlineWatchPage`, `WearWorkoutComponents`, `WearFormatters`, `WearStrings`, `WearTheme`.

## 5. Change Impact Matrix

| If you change… | You MUST also update / verify… |
|---|---|
| Any Room `@Entity`, `@Database`, column, or index | 1) Bump `version` in `ForgeDatabase.kt` (currently `7` → `8`) — **never** use `fallbackToDestructiveMigration()`. 2) Add explicit `Migration(old, new)` in `ForgeDatabase.create(...)`. 3) Compile so KSP exports `app/schemas/.../<new>.json` and commit it. 4) Add migration test in `DatabaseMigrationTest.kt`. 5) Check `ForgeBackupManager` (`CURRENT_SCHEMA_VERSION = 2`) and `PwaSyncCodec.kt`. |
| Workout/rest control action (complete set, prev/next, rest start/adjust/pause/resume/skip, weight/reps) | Change it once in `ActiveWorkoutActionController.kt`, then check callers (`RestTimerForegroundService`, `ActiveWorkoutWidgetActionReceiver`, `WearWorkoutCommandProcessor`). Update `ActiveWorkoutActionControllerTest`. |
| `ExerciseKind`, `ModalityConfig`, or granular `MuscleGroup` | Keep PWA wire compatibility in `PwaSyncCodec.kt` by writing safe base values to `kind` (`toPwaBaseWire()`) and `muscleGroups` (`broadGroup`), and storing extensions in additive `forge*` fields (`forgeExerciseKind`, `forgeModalityConfig`, `forgeGranularMuscles`). |
| User-visible strings (EN/ES) | Update **both** `values/strings.xml` and `values-es/strings.xml` (in `:app` or `:wear`). Non-translatable brand strings use `translatable="false"`. For Wear Compose labels, update both `EN` and `ES` in `WearStrings.kt`. `LocalizationTest` enforces XML key parity across both modules, and `WearStringsTest` validates `WearUiStrings`. |
| Wear wire DTOs (`:wear-protocol`) | Keep `:wear-protocol` Android-free. Maintain backward-compatible defaults for `kotlinx.serialization`. Verify keep rules in **both** `app/proguard-rules.pro` and `wear/proguard-rules.pro`. Run `:app:assembleRelease :wear:assembleRelease`. |
| Home-screen widget actions | Route all interactive `PendingIntent.getBroadcast` calls to non-exported `ActiveWorkoutWidgetActionReceiver` (`android:exported="false"`), never to `ActiveWorkoutWidgetProvider`. |
| Foreground service type / subtype | Keep `RestTimerForegroundService` subtype `"active_workout_and_rest_timer"` aligned with Play Console declarations and `docs/RELEASE_AND_SIGNING.md`. |
| RemoteViews notification/widget layout or `ThemeColor` | Share style & string builders via `LockScreenNotificationUiSupport.kt` instead of duplicating in `RestTimerForegroundService` or `ActiveWorkoutWidgetProvider`. |

## 6. Critical Security, Sync & Runtime Rules

- **Keystore & Backups**: All sensitive prefs (`forge_auth_secure.xml` for sessions AND PKCE verifiers, `forge_ai_secure.xml` for BYOK Gemini keys) use `KeystoreAesGcmCipher` (12-byte IV, 128-bit GCM tag, Base64 `NO_WRAP`, aliases `forge_auth_session_aes` and `forge_ai_key_aes`) and MUST remain excluded in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`. Never change the cipher wire format or aliases without a migration.
- **Auth Headers**: In `OkHttpSupabaseAuthApi`, never send the Supabase publishable key in `Authorization` (only in `apikey`; `Authorization` is reserved for user JWT access tokens).
- **Secrets**: Never commit `local.properties`, `.keystore`/`.jks`, service account JSONs, or private API keys.
- **Wear Listener Lifecycle**: Play Services may tear down `WearableListenerService` right after `onMessageReceived` returns. Never execute Room writes or DataClient pushes on a service-local scope; always delegate to `AppContainer.wearWorkoutCommandProcessor` (`appScope`).
- **Sync Integrity**: `SyncTable` pull order must preserve FK dependencies (`exercises` → `routines` → `mesocycles` → `sessions` → `bodyweight` → `measurements` → `profiles` → `trainer_profiles`). Live Realtime events must NOT advance pull cursors (only ordered pulls advance cursors). Sign-out wipes must call `orchestrator.stopAndAwait()` before clearing Room.
- **Debug Package Name**: Debug builds install as `com.routinemanager.app.debug` (`"Routine Manager Dev"`), NOT `com.routinemanager.app`. Use `com.routinemanager.app.debug/com.forge.workout.MainActivity` for `adb` testing.
- **Play Publishing Safety**: Never run `scripts/play-publish.mjs` or `scripts/play-upload-graphics.mjs` without `--dry-run` unless explicitly asked to publish live. Phone and Wear AABs share `applicationId = "com.routinemanager.app"` and the same upload keystore; Wear uses `wearVersionCode = 100000 + versionCode` and track `wear:<track>`.
- **UI Conventions**: Warm Monolith design tokens, `fontFeatureSettings = "tnum"` on numeric counters/timers, edge-to-edge insets, accessibility semantics (`Role.Button`, descriptive `contentDescription`).

## 7. Verification Commands

In PowerShell (set `JAVA_HOME` / `ANDROID_HOME` once per session):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

# Default full gate (unit tests + Android Lint + debug APKs across :wear-protocol, :wear, :app)
.\gradlew.bat verifyAll --console=plain

# Unit tests only across all 3 modules (note: bare `testDebugUnitTest` skips :wear-protocol:test)
.\gradlew.bat testAll --console=plain

# Release / R8 / ProGuard + lintVital verification (required when touching ProGuard, serialization, build config, or :wear-protocol)
.\gradlew.bat :wear:assembleRelease :app:assembleRelease --console=plain
```

On macOS / Linux, replace `.\gradlew.bat` with `./gradlew`.

If touching Room schemas, migrations, or core UI flows, also run `connectedDebugAndroidTest` against a booted emulator/device.
