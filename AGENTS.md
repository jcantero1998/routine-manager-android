# AGENTS.md — Routine Manager (Android)

Guidelines for contributors and AI coding agents working in this standalone Android repository (`applicationId = "com.routinemanager.app"`, Kotlin `namespace = "com.forge.workout"`).

## Stack & Toolchain

- **Language / UI**: Kotlin `2.2.10`, Jetpack Compose (Material 3, Compose BOM `2024.09.03`), Navigation Compose `2.8.3`
- **Build System**: Gradle `9.9.2`, Android Gradle Plugin `9.5.3`, KSP `2.3.6` (`gradle/libs.versions.toml`)
- **SDK Targets**: `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`, Java/Kotlin bytecode target `17`
- **Persistence & Networking**: Room `2.8.5` (`exportSchema = true`), Jetpack DataStore `1.1.1`, Kotlinx Serialization `1.8.1`, OkHttp `4.12.0`, Coil `2.7.0`, AndroidX Browser `1.8.0`

## Architecture & Dependency Injection

- **Manual DI**: Everything is wired in `app/src/main/java/com/forge/workout/di/AppContainer.kt` and held by `ForgeApplication`. Do not introduce Hilt/Dagger unless explicitly requested.
- **Layer Boundaries**:
  - `domain/` contains pure Kotlin models, business engines (`WorkoutEngine`, `StatsEngine`, `MesocycleEngine`, `RoutineGeneratorEngine`, `StandaloneTimersController`, `PlateCalculator`), share/export codecs, and interfaces where appropriate. Keep `domain/` free of Android UI dependencies.
  - `data/` owns Room (`data/local/`), DataStore (`data/preferences/`), repositories (`data/repository/`), backups (`data/backup/`), Supabase Auth (`data/auth/`), bidirectional sync (`data/sync/`), coaching (`data/coaching/`), and Gemini AI (`data/ai/`).
  - `service/` owns `RestTimerForegroundService`, `RestTimerAlarmReceiver`, `AlertPlayer`, and `VoiceCuePlayer`.
  - `ui/` owns Compose screens, ViewModels, `ui/theme/` (Warm Monolith), `ui/components/`, `ui/navigation/`, and `ui/i18n/`.

## Persistence & Room Schema Rules

- `ForgeDatabase` (`data/local/ForgeDatabase.kt`) is currently at **`version = 5`** with `exportSchema = true`.
- **Never use `fallbackToDestructiveMigration()`**.
- Whenever you modify any `@Entity`, `@Database`, or column/index:
  1. Bump the database version in `ForgeDatabase.kt`.
  2. Add an explicit `Migration(old, new)` object and register it in `ForgeDatabase.create(...)`.
  3. Build/compile so KSP exports `app/schemas/com.forge.workout.data.local.ForgeDatabase/<new>.json` and **commit the exported schema JSON**.
  4. Add a migration verification test in `app/src/androidTest/java/com/forge/workout/DatabaseMigrationTest.kt`.
- Keep Room entities and domain models cleanly mapped (`Entities.kt` / `toDomain()` / `toEntity()`).

## Security & Sensitive Storage

- Auth sessions/PKCE verifiers (`EncryptedAuthTokenStorage` in `forge_auth_secure.xml`) and user-supplied Gemini API keys (`EncryptedAiConfigStorage` in `forge_ai_secure.xml`) use Android Keystore AES-GCM encryption.
- Both preference files MUST remain excluded in `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml`.
- Never commit `local.properties`, `.keystore`/`.jks` files, service account JSONs, or private API keys.
- In `OkHttpSupabaseAuthApi`, never send the Supabase publishable key in the `Authorization` header (only in the `apikey` header; `Authorization` is reserved for user JWT access tokens).

## Cloud Sync & Backend Wire Compatibility

- The app shares its Supabase schema and Netlify Gemini proxy with the companion SetCounter Angular PWA.
- **Keep wire compatibility intact**:
  - `SyncTable` pull order (`exercises` → `routines` → `mesocycles` → `sessions` → `bodyweight` → `measurements` → `profiles` → `trainer_profiles`) must respect foreign-key dependencies.
  - `PwaSyncCodec.kt` encodes/decodes the JSONB `data` envelopes expected by both clients (`updatedAt`, `deletedAt`, `createdAt`, `schemaVersion`, etc.).
  - Mutations must continue feeding the coalescing `SyncOutboxStore` / `SyncMutationHook` so offline-first LWW sync works cleanly.
- See `docs/BACKEND_INTEGRATION.md` before changing any Supabase or AI proxy payload.

## UI, Design System & Localization

- Follow the **Warm Monolith** design tokens and typography rules in `docs/DESIGN_SYSTEM.md` and `ui/theme/` (`ThemeColor` palettes with `COBALT` default).
- All user-visible strings must exist in **both** `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-es/strings.xml` (Spanish). Run `LocalizationTest` after string changes.
- Preserve accessibility semantics, tabular numerals (`fontFeatureSettings = "tnum"`) on numeric counters/timers, and edge-to-edge insets.

## Verification

Before concluding any non-trivial change, run in PowerShell (or `./gradlew` on Unix):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
```

If touching ProGuard/serialization/build config, also verify:

```powershell
.\gradlew.bat assembleRelease --console=plain
```

If touching Room schemas, migrations, or core UI flows, run `connectedDebugAndroidTest` against a booted emulator/device.
