# Forge — Feature Parity Matrix (vs. Original SetCounter Angular PWA)

**QA Validation Date:** 2026-11-26  
**Reference PWA:** `c:\SetCounter\src\app\` (Angular 22 + Material PWA)  
**Target Native App:** `c:\SetCounter\native-app\` (Kotlin + Jetpack Compose + Room v3 + DataStore)

## Status & Verification Definitions

**Parity Status:**
- **Implemented:** Complete user-facing flow with working UI, domain logic, and local persistence.
- **Partial:** Core models/persistence or some controls exist, but parts of the journey remain incomplete.
- **Missing:** Not implemented or not exposed in the native UI.
- **Deferred:** Server/multi-user capabilities intentionally deferred beyond this offline-first release; Forge's local Room + DataStore architecture does not preclude optional sync/cloud additions later.

**5 Verification Dimensions (for every Implemented feature):**
1. **Domain/Data (`D`):** Kotlin domain logic, Room/DataStore persistence implemented.
2. **Native UI (`UI`):** Exposed cleanly in the Warm Monolith UI without visual bloat.
3. **Live Interaction (`Live`):** Verified via real UI flows (Compose UI automation on emulator and/or direct ADB emulator interaction).
4. **Automated Tests (`Test`):** Covered by JVM unit tests (`101` tests / `27` suites) and/or Android instrumented tests (`26` tests / `9` classes).
5. **Restart Persistence (`Persist`):** Verified to survive leaving screens, app restarts, or process termination (`Room` / `DataStore` / `am force-stop`).

---

## Priority & Increment Overview

| Area | Scope Summary | Priority | Status |
|---|---|---|---|
| **A. Exercise Management** | Catalog, 7 kinds, weight/bar config, alternatives, images, duplicate, starter pack | P1 | Implemented |
| **B. Routines & Programming** | CRUD, reorder, groups/days, independent prescriptions, builder replace | P1 | Implemented |
| **C. Active Workout & Rest** | Set execution, swaps, steppers, live focus sync, plate calculator, rest service | P1 | Implemented |
| **D. Timers, Hands-Free & TTS** | Warmup/cooldown, persisted Stopwatch/Countdown/Tabata hub, Hands-Free TTS, Keep Screen On | P1 / P2 | Implemented |
| **E. Workout History** | Search/calendar, full session editing, manual past log, compare, repeat | P1 | Implemented |
| **F. Progress & Statistics** | PRs, Epley e1RM, snapshot normalization, charts, date filters, muscle focus, body metrics | P1 | Implemented |
| **G. Templates, Generator & Mesocycles** | 5 built-in programs, 6-step smart generator, multi-week mesocycles & Room v2 | P2 | Implemented |
| **H1. Local Data, Backups, Exports & Sharing** | Forge v2 backup/merge, SetCounter PWA `.json` import, CSV/TXT/ICS exports, `#share=` links | P3A | Implemented |
| **I. Localization & Bilingual i18n (`ES` / `EN`)** | Full Spanish/English UI, sheets/dialogs, dates, notifications, TTS cues, live language switch & PWA `lang` import | Phase 1 | Implemented |
| **J. Supabase Auth & Multi-Device Sync** | GoTrue auth (email, Google PKCE, reset), Keystore session, Room v3 outbox/tombstones/cursors, 8-table PWA JSONB sync & Phoenix Realtime | Phase 2 | Implemented |
| **K. Trainer / Client Coaching Portal** | Dual UI mode, ShareScope/allowEdit privacy controls, invitations & deep links, private notes, remote catalog CRUD | Phase 3 | Implemented |
| **L. Gemini AI Training Assistant** | Dual proxy/direct Gemini REST client, 55 local tools, Keystore config, chat persistence & Warm Monolith UI | Phase 4 | Implemented |
| **M. Release Hardening & Secondary Parity** | Auto Backup rules, R8 `assembleRelease`, `https://` App Links, `ThemeColor` palettes, OLED dim, Idle watcher, Coaching Realtime, Maintenance scheduler, Onboarding/Help, Settings search & Bulk/Undo | Final Polish | Implemented |

---

## Area A — Exercise Management

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Create, edit, archive & delete exercises (with history protection) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioA`, `ForgeAcceptanceScenariosTest` |
| Duplicate exercise | **Implemented** | Yes | Yes | Yes | Yes | Yes | Clones specs & photo files; `ForgeRealWorldQaTest.scenarioA` |
| All 7 `ExerciseKind` types & kind-specific targets | **Implemented** | Yes | Yes | UI Sheet | Yes | Yes | Unit-verified in `SetCounterImporterTest`, `WorkoutEngineTest`, `StatsEngineTest` |
| Per-set default targets on exercise | **Implemented** | Yes | Yes | UI Form | Yes | Yes | `RoutinePrescriptionTest`, `SetCounterImporterTest` (PWA `setTargets`) |
| Weight counting (`total` / `per_side`), barbell inclusion & custom bar | **Implemented** | Yes | Yes | Live Calc | Yes | Yes | `StatsEngineTest` (`normForEntry`), `PlateCalculatorTest`, `WorkoutEngineTest` |
| Unilateral configuration | **Implemented** | Yes | Yes | Yes | Yes | Yes | Toggled via UI & verified in Room (`ForgeRealWorldQaTest.scenarioA`), `WorkoutEngineTest` |
| Alternative exercises | **Implemented** | Yes | Yes | UI Sheet | Yes | Yes | Pruned on delete/import; `SetCounterImporterTest`, `VisualAuditCaptureTest` |
| Exercise images (gallery + clean cancellation) | **Implemented** | Yes | Yes | Partial (picker) | Data | Yes | Orphan cleanup fixed in `SettingsViewModel` & `ExerciseEditViewModel`; Android system photo picker untested manually in QA pass |
| Search, filters & sorting (`A-Z`, Recent, Most Used) | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | Diacritic-normalized search (`UnitConverterTest`), `VisualAuditCaptureTest` |
| Starter exercise library picker & idempotent loader | **Implemented** | Yes | Yes | Yes | Yes | Yes | Tested live on emulator (`Load Starter Pack`) + `AppContainer` FK remap fix |

---

## Area B — Routines & Workout Programming

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Create, edit, duplicate, archive & delete routines | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioB`, `ForgeAcceptanceScenariosTest.scenarioA` |
| Reorder routines & persist order | **Implemented** | Yes | Yes | UI Walk | Data | Yes | `RoutineRepository.reorderRoutines` + Up/Down controls |
| Assign routines to days of week + split/folder groups | **Implemented** | Yes | Yes | Yes | Yes | Yes | Preserved on `.ics` export (`ForgeExportersTest`) & Today hero |
| Independent routine prescriptions & per-set targets (beyond PWA) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioB` confirms Routine 1 edit leaves Routine 2 untouched |
| Add, remove, reorder & replace exercises in routine | **Implemented** | Yes | Yes | Yes | Yes | Yes | `RoutineBuilderViewModel`, `RoutinePrescriptionSheet`, `ForgeRealWorldQaTest` |
| Routine-level hands-free flag (`automatic`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `BackupMergeAndV2Test`, `RoutineShareCodecTest`, `VisualAuditCaptureTest` |

---

## Area C — Active Workout Experience

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Start routine (incl. active mesocycle priority), start empty workout, repeat session | **Implemented** | Yes | Yes | Yes | Yes | Yes | `TodayViewModel` + `WorkoutEngineTest` + `ForgeRealWorldQaTest` + live emulator |
| Add, remove, reorder & truthful swap exercise mid-workout | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | Transactional swap preserves completed & half-completed sets (`WorkoutEngineTest`) |
| Add, remove & reorder sets + Set types (`W/D/F`) + RPE/RIR + notes | **Implemented** | Yes | Yes | Yes | Yes | Yes | `addSet` resets `WORKING`/RPE/RIR (`WorkoutEngineTest`); `SetDetailsSheet` |
| Focused numeric input & `-`/`+` steppers | **Implemented** | Yes | Yes | Yes | Yes | Yes | Verified typing weight/reps + immediate `Complete set` without blur loss (`ForgeRealWorldQaTest.scenarioC`) |
| Complete / undo sets & 2-step unilateral half-sets | **Implemented** | Yes | Yes | UI + Auto | Yes | Yes | `WorkoutEngineTest` (`forceCompleteOnly`, `clearSetCompletion`, half-rest) |
| Auto rest timer priority, Alarm/FGS background & screen-off alerts | **Implemented** | Yes | Yes | Yes | Yes | Yes | Verified `am force-stop`, 63s screen-off `Rest Complete` notification (`id=4002`), & clean `logcat` on API 34 |
| Pre-finish warning cue, Android 13+ notification permission & Wake Lock | **Implemented** | Yes | Yes | Yes | Data | Yes | Granted `POST_NOTIFICATIONS` on emulator; `RestTimerForegroundService` |
| Barbell Plate Calculator (`kg` & native `lb`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `PlateCalculator.solveForUnit` (`PlateCalculatorTest`, `VisualAuditCaptureTest`) |
| Pause / resume net duration, finish incomplete guard & crash recovery | **Implemented** | Yes | Yes | Yes | Yes | Yes | Verified live `am force-stop`, 2-step Discard dialog (`Keep` / `Discard Forever`), notes & set retention |

---

## Area D — Warm-up, Cooldown, Timers, Hands-Free & Voice (TTS)

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Warm-up screen & duration/notes logging (pause-delta safe) | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | Preserves `startedAt` & accumulates pause delta (`WorkoutEngineTest`) |
| Cooldown screen & workout completion summary | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioC`, `VisualAuditCaptureTest`; cooldown timer starts on toggle |
| Standalone Stopwatch, Countdown & Tabata Hub (persisted across restart) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `StandaloneTimersControllerTest` + live emulator verified Stopwatch (`02:11`) survived `am force-stop` |
| Hands-Free Auto-Run Workout & Android TTS cues | **Implemented** | Yes | Yes | Yes | Data | Partial | Verified `HandsFreeOverlay`, `BackHandler` exit; TTS utterance output is hardware-dependent on emulator vs phone |

---

## Area E — Workout History

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Browse, search across all history, routine filters & calendar heatmap | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioC`, `VisualAuditCaptureTest` |
| Edit historical set metrics, RPE/RIR & delete set | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeAcceptanceScenariosTest.scenarioD`, `SessionDetailScreen` |
| Full session editing (add set, add/remove exercise, UTC-safe date/duration/title) | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | UTC DatePicker fixed (`UnitConverterTest`), `HistoryViewModel` (`addExercises` batch) |
| Log past / manual workout from scratch | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | `ForgeAcceptanceScenariosTest.scenarioF`, `LogPastWorkoutViewModel` |
| Compare two workouts side-by-side (matched & BW metrics) | **Implemented** | Yes | Yes | UI Walk | Data | N/A | `HistoryCompareScreen` honors `bwActive` |

---

## Area F — Progress & Statistics

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| PRs, Epley e1RM (cap 20), volume & historical snapshot normalization | **Implemented** | Yes | Yes | UI Walk | Yes | Yes | `StatsEngineTest` (`normForEntry` + 60ex/120ses/2400-set benchmark), `ExerciseProgressScreen` |
| Consistency streaks, calendar heatmap & Muscle Focus (30d) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `StatsEngineTest`, `ForgeAcceptanceScenariosTest` |
| Bodyweight tracking & trend chart (UTC-safe DatePicker) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeRealWorldQaTest.scenarioEF`, `UnitConverterTest` |
| Body measurements (10 sites, `cm`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `DatabaseMigrationTest`, `VisualAuditCaptureTest` |

---

## Area G — Templates, Routine Generator & Mesocycles

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Built-in Routine Templates (5 splits) & normalized-name dry-run preview | **Implemented** | Yes | Yes | Yes | Yes | Yes | `ForgeAcceptanceScenariosTest.scenarioF`, `RoutineGeneratorEngineTest` (routine deduplication) |
| Smart Routine Generator (6-step deterministic wizard) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `RoutineGeneratorEngineTest` (focus priority, Kettlebells, knee-safe options, high-impact age cap, `Goblet Squat` `TOTAL`) |
| Multi-week Mesocycles & Periodization (`None / % / kg`, Deloads, Adherence) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `MesocycleEngineTest`, `DatabaseMigrationTest` (`v1 -> v2`), `TodayViewModel` active block launch |

---

## Area H1 — Local Data, Backups, Exports & Sharing

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Forge JSON backup v2 export & restore (`Replace` / `Merge Missing`) | **Implemented** | Yes | Yes | Data | Yes | Yes | `BackupMergeAndV2Test`, `DatabaseMigrationTest` (`RestoreResult` actual counts, timer stop on replace) |
| SetCounter PWA `.json` snapshot import | **Implemented** | Yes | Yes | Asset Round-Trip | Yes | Yes | `SetCounterImporterTest`, `DatabaseMigrationTest` (`setcounter_pwa_serializer_fixture.json`) |
| Sessions CSV, Routines TXT & Calendar `.ics` exports | **Implemented** | Yes | Yes | Yes (`.ics` guard) | Yes | N/A | `ForgeExportersTest` (`exerciseKindSnapshot`, local `DTSTART`, `\r` strip), `ForgeRealWorldQaTest` (0-routine `.ics` guard) |
| Storage maintenance (prune orphan photos + reset all data) | **Implemented** | Yes | Yes | UI Prefs | Yes | Yes | `DatabaseMigrationTest.reset`, `SettingsViewModel` |
| Routine URL `#share=` link sharing & import (incl. duplicate exercises) | **Implemented** | Yes | Yes | UI Import | Yes | Yes | `RoutineShareCodecTest` (position-indexed duplicate prescriptions, `ACTION_SEND` receiver) |

---

## Area I — Localization & Internationalization (`i18n` ES / EN — Phase 1)

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Complete Spanish / English XML resource parity (`919` strings + `4` plurals) across all screens, sheets, dialogs & menus | **Implemented** | Yes | Yes | Yes | Yes | Yes | `values/strings.xml`, `values-es/strings.xml`, `MainActivity.getResources()` subcomposition propagation, `LocalizationUiTest` |
| Live in-app language selector (`Sistema` / `English` / `Español`) without app restart | **Implemented** | Yes | Yes | Yes | Yes | Yes | `SettingsScreen`, `SettingsDataStore`, `ForgeLocale`, `LocalizationUiTest.settingsLanguageSwitch_updatesUiLiveWithoutRestartAndPersists` |
| Locale-aware dates, weekdays, calendars & chart labels | **Implemented** | Yes | Yes | Yes | Yes | N/A | `LocalAppLocale` across `TodayScreen`, `HistoryScreen`, `ProgressScreen`, `Mesocycle*Screen`, `ForgeComponents` |
| Bilingual foreground rest timer notifications & notification channels | **Implemented** | Yes | Yes | Yes | Data | Yes | `RestTimerForegroundService`, `RestTimerAlarmReceiver`, `AppContainer.localizedContext` |
| Bilingual TTS voice cues & scripts (`AutoWorkoutRunner` & `Tabata`) | **Implemented** | Yes | Yes | Data | Yes | Yes | `SpeechScripts`, `VoiceCuePlayer` (`es` -> `en_US` fallback), `LocalizationTest` |
| Backup serialization & SetCounter PWA `.json` `"lang"` import (`"es"` / `"en"`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `SetCounterBackupImporter.parseSettings`, `ForgeBackupPayload`, `LocalizationTest` |

---

## Area J — Supabase Auth & Multi-Device Cloud Sync (Phase 2)

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Email/password sign-in, sign-up & confirmation-pending flows (`GoTrue /auth/v1`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `OkHttpSupabaseAuthApi`, `AuthManager`, `LoginScreen`, `SignUpScreen`, `AuthManagerTest`, `AccountSyncUiTest` |
| Google OAuth via Chrome Custom Tabs + PKCE (`com.forge.workout://auth/*`) | **Implemented** | Yes | Yes | UI | Yes | Yes | `PkceUtils`, `AuthManager.prepareGoogleSignInUrl` / `handleCallbackUri`, `AuthManagerTest` *(requires `com.forge.workout://auth/*` in Supabase Redirect URLs dashboard)* |
| Password reset request & deep-link recovery (`?code=` / `#access_token=`) + in-app password change | **Implemented** | Yes | Yes | UI | Yes | Yes | `ResetPasswordScreen`, `AccountScreen` Change Password dialog, `MainActivity` / `MainViewModel`, `AuthManagerTest` |
| Android Keystore AES-256-GCM encrypted session + `Mutex`-serialized token refresh | **Implemented** | Yes | N/A | Yes | Yes | Yes | `EncryptedAuthTokenStorage`, `AuthManager.refreshLocked`, `AuthManagerTest.concurrentTokenRefresh` |
| Room v3 sync schema & verified `MIGRATION_2_3` (`sync_outbox`, `sync_tombstones`, `sync_cursors`, `user_profiles`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `SyncEntities.kt`, `SyncDaos.kt`, `ForgeDatabase.MIGRATION_2_3`, `DatabaseMigrationTest.migrate2To3_preservesExistingDataAndCreatesSyncTables` |
| Bidirectional 8-table SetCounter PWA JSONB wire codec (`exercises`, `routines`, `sessions`, `mesocycles`, `bodyweight`, `measurements`, `profiles`, `trainer_profiles`) | **Implemented** | Yes | N/A | N/A | Yes | Yes | `PwaSyncCodec.kt`, `PwaSyncCodecTest` (`forgePrescriptions` preservation + PWA fallback + Sun/Mon mesocycle rotation) |
| Offline-first coalescing outbox, LWW + `conflict_remote_newer` handling, FK-safe pull & Phoenix V1 Realtime | **Implemented** | Yes | Yes | Yes | Yes | Yes | `SyncOutboxStore`, `SyncApplier`, `SyncOrchestrator`, `SupabaseSyncTransport`, `SupabaseRealtimeClient`, `InitialSyncSeeder`, `LocalSyncWiper`, `NetworkMonitor`, `SyncEngineTest`, `AccountSyncUiTest` |
| Account deletion (`delete-account` Edge Function) with 2-step confirmation & multi-account wipe | **Implemented** | Yes | Yes | UI | Yes | Yes | `AccountScreen` Danger Zone 2-step confirm, `LocalSyncWiper` on account switch |

---

## Area K — Trainer / Client Coaching Portal & Dual App Mode (Phase 3)

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Trainer Role Activation (`isTrainer`, `businessName`, `bio`, tombstone soft-delete) & `AppModeManager` Dual UI Surface | **Implemented** | Yes | Yes | Yes | Yes | Yes | `AccountScreen`, `AccountViewModel`, `AppModeManager`, `SyncMutationHook.onTrainerProfileDeleted`, `AppModeManagerTest`, `CoachingUiTest` |
| Client Privacy Controls ("My Trainers") with optimistic `ShareScope` & `allowEdit` toggles + rollback + End Relationship | **Implemented** | Yes | Yes | UI | Yes | Yes | `MyTrainersScreen`, `MyTrainersViewModel`, `SupabaseCoachingApi.updateShareScope`, `ShareScopeTest`, `CoachingUiTest` |
| Coaching Invitations CRUD (create expiry/maxUses, copy link, system share, revoke) & `accept-invitation` Edge Function + `com.forge.workout://invite` deep link | **Implemented** | Yes | Yes | Yes | Yes | Yes | `CoachInvitationsScreen`, `AcceptInvitationScreen`, `InviteTokenParser`, `AndroidManifest.xml`, `CoachingApiTest`, `InviteTokenParserTest`, `CoachingUiTest` |
| Trainer Client Portal ("Clients", KPI Summary, Pause/Resume/End, 6-table remote `shareScope`-gated inspection & Session Detail) | **Implemented** | Yes | Yes | UI | Yes | N/A | `CoachClientsScreen`, `CoachClientDetailScreen`, `CoachSessionDetailScreen`, `SupabaseCoachingApi.loadClientData`, `CoachingApiTest`, `CoachingUiTest` |
| Trainer-Private Notes (`coach_notes` general client & session-anchored add/soft-delete) | **Implemented** | Yes | Yes | UI | Yes | Yes | `CoachNotesPanel`, `SupabaseCoachingApi`, `CoachingApiTest`, `CoachingUiTest` |
| Trainer-Managed Client Catalog CRUD (`allowEdit`: Routines, Exercises, Mesocycles create/edit/archive/delete/reorder) | **Implemented** | Yes | Yes | UI | Yes | Yes | `CoachCatalogEditors`, `CoachClientDetailViewModel`, `SupabaseCoachingApi`, `CoachingApiTest`, `CoachingUiTest` |

---

## Area L — Gemini AI Training Assistant (55 Tools — Phase 4)

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Dual-mode Gemini REST client (`OkHttpGeminiClient`: hosted Netlify proxy `/.netlify/functions/chat` & direct Gemini API) with exponential backoff retry | **Implemented** | Yes | Yes | Yes | Yes | Yes | `GeminiClient.kt`, `BuildConfig.AI_CHAT_BASE_URL`, `GeminiClientTest` |
| Keystore-encrypted API key & model storage + multi-conversation persistence (`ai_conversations_v1.json`) & local snapshot store | **Implemented** | Yes | Yes | Yes | Yes | Yes | `AiStorage.kt` (`EncryptedAiConfigStorage`, `FileAiConversationStorage`, `FileLocalBackupSnapshotStore`), `AssistantUiTest` |
| Full 55-tool local registry (`13` read + `9` routine + `5` exercise + `11` workout + `17` app/timer/settings/bodyweight/templates/backup/navigate/clear) with `confirm: true` gates | **Implemented** | Yes | Yes | Yes | Yes | Yes | `AiToolsRegistry.kt`, `AiReadTools.kt`, `AiRoutineTools.kt`, `AiExerciseTools.kt`, `AiWorkoutTools.kt`, `AiAppTools.kt`, `AiToolsTest` |
| 8-iteration agent loop controller, bilingual dynamic system prompt & navigation event bus (`dashboard`/`routines`/`exercises`/`history`/`metrics`/`timer`/`settings`/`workout_active`) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `AiAssistantController.kt`, `ForgeNavHost.kt`, `AiAssistantControllerTest` |
| Warm Monolith Assistant UI (chat bubbles, lightweight Markdown renderer, suggestion pills, tool execution pills, Chat History screen, Home top-bar shortcut & Settings AI config/model selector) | **Implemented** | Yes | Yes | Yes | Yes | Yes | `AssistantScreen.kt`, `AssistantHistoryScreen.kt`, `MarkdownText.kt`, `TodayScreen.kt`, `SettingsScreen.kt`, `AssistantUiTest` |

---

## Area M — Release Hardening & Secondary Feature Parity

| Feature | Status | D | UI | Live | Test | Persist | Notes & Evidence |
|---|---|---|---|---|---|---|---|
| Android Auto Backup exclusions (`forge_auth_secure.xml`, `forge_ai_secure.xml`), full R8/ProGuard `assembleRelease` & `https://gym-setcounter.netlify.app` App Links | **Implemented** | Yes | N/A | Yes | Build | Yes | `backup_rules.xml`, `data_extraction_rules.xml`, `AndroidManifest.xml`, `MainActivity.kt`, `proguard-rules.pro`, `build.gradle.kts` (`isMinifyEnabled = true`, `isShrinkResources = true`) |
| 5 `ThemeColor` light/dark accent palettes (`Cobalt`, `Vibrant`, `Cyan`, `Violet`, `Rose`) + PWA `themeColor` import | **Implemented** | Yes | Yes | Yes | Yes | Yes | `Color.kt`, `Theme.kt`, `SettingsScreen.kt`, `SetCounterBackupImporter.kt`, `PolishParityTest`, `PolishParityUiTest` |
| OLED burn-in dim overlay (`OledDimHost`), 60m Idle Session Watcher (`IdleSessionPolicy`), `autoOpenSetDialog` & `timerPresetsSeconds` editor | **Implemented** | Yes | Yes | UI | Yes | Yes | `OledDimOverlay.kt`, `IdleSessionPolicy.kt`, `ActiveWorkoutViewModel.kt`, `SettingsScreen.kt`, `PolishParityTest` |
| Periodic Automatic Local Backups + Orphan Photo GC (`MaintenanceScheduler`) & Settings Search Filter | **Implemented** | Yes | Yes | Yes | Yes | Yes | `MaintenanceScheduler.kt`, `ForgeApplication.kt`, `SettingsScreen.kt`, `MaintenanceSchedulerTest`, `PolishParityUiTest` |
| Coaching Realtime WebSocket Subscriptions (`CoachingRealtimeClient`) for relationships, invitations, notes & watched client tables | **Implemented** | Yes | Yes | Data | Yes | N/A | `CoachingRealtimeClient.kt`, `SyncBootstrap.kt`, Coaching ViewModels, `CoachingRealtimeClientTest` |
| Guided Setup Wizard (`OnboardingScreen`), User Guide (`HelpScreen`), Multi-Select Bulk Actions & 7s Undo Snackbar | **Implemented** | Yes | Yes | Yes | Yes | Yes | `OnboardingScreen.kt`, `HelpScreen.kt`, `ExerciseLibraryTab.kt`, `RoutineLibraryTab.kt`, `PolishParityUiTest` |

---

## Honest Limitations & Verification Notes

1. **SetCounter PWA `.json` Photo & Active-Session Limitation:** SetCounter's own `.json` export excludes IndexedDB image blobs (`imageIds` cannot be materialized offline from `.json`), and omits `setCounter:activeSession`. After importing a SetCounter backup into Forge, all exercises, routines, prescriptions, mesocycles, completed workout history (including sessions referencing tombstoned items), body metrics, and settings restore cleanly, while exercise photos must be re-attached manually.
2. **Supabase Dashboard Redirect URL & Asset Links Note:** Google OAuth via Chrome Custom Tabs and recovery email deep links use `com.forge.workout://auth/callback` and `com.forge.workout://auth/reset` (`com.forge.workout://auth/*` in Supabase Dashboard). Verified `https://gym-setcounter.netlify.app` Android App Links additionally require serving `/.well-known/assetlinks.json` from the web host with the release signing certificate SHA-256 fingerprint.
3. **Personal Backup Import & Live Cloud Sign-In Confirmation:** Automated migration, sync, coaching, maintenance, and AI client checks run deterministically offline (`MockWebServer` + in-memory/Room fakes) without touching user production cloud data. Live device visual walkthrough verified Warm Monolith EN/ES screens, Settings search + accent palettes, User Guide, Setup Wizard, Assistant empty state/suggestions, and Settings AI configuration cleanly (`0` crashes).
4. **Final Verification Counts (`2026-11-26`):**
   - **Rebrand, Brand Icons & Kinetic Athletic UI Redesign:** User-facing branding updated from **Forge** to **Routine Manager** across EN/ES resources (preserving internal package `com.forge.workout`, backup `FORMAT_ID`, and deep-link schemes), launcher/monochrome/notification/brand icons generated from `C:\SetCounter\public\icons\` (`icon-512.png`, `icon-512-maskable.png`, `icon-notification-512.png`), default palette switched to `ThemeColor.VIBRANT` (`#F97316`), and Home/Library/Assistant/Onboarding/BottomBar elevated with `ForgeHeroCard`, pill active tab capsules, Weekly Momentum tiles, and crisp elevated `ForgeSurface` cards.
   - **Static Localization Audit:** `1,344` EN/ES string keys + `6` plurals synced cleanly (`0` missing, `0` extra, `0` missing resource references, `0` leftover `"Forge"` strings in EN/ES strings).
   - **Release Minified Build (`R8` + `shrinkResources`):** `.\gradlew.bat assembleRelease` (`lintVitalRelease`, `minifyReleaseWithR8`, `packageRelease`) passed with `0` errors (`app-release-unsigned.apk`).
   - **JVM Unit Tests:** `101` tests across `27` suites (`0` failures, `0` errors, `0` skipped) via `.\gradlew.bat testDebugUnitTest`.
   - **Android Instrumented Tests (`Pixel_8_Pro_API_34`, API 34):** `26` tests across `9` classes (`DatabaseMigrationTest`, `ForgeAcceptanceScenariosTest`, `ForgeRealWorldQaTest`, `LocalizationUiTest`, `AccountSyncUiTest`, `CoachingUiTest`, `AssistantUiTest`, `PolishParityUiTest`, `VisualAuditCaptureTest`) (`0` failures, `0` errors, `0` skipped) via `.\gradlew.bat connectedDebugAndroidTest`.
