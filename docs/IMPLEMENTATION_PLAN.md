> **Historical Note (v1 Baseline):** This document records the initial Phase 0–5 implementation schedule (AGP 8.5, Room v1, Precision Atelier). The project now uses AGP 9.5.3 / Kotlin 2.2.10, Room v5 (adding mesocycles, sync outbox/tombstones/cursors/profiles, superset groups in v4, and unilateral `rightWeightKg`/`rightReps` in v5), Warm Monolith UI, and full feature parity documented in [ARCHITECTURE.md](./ARCHITECTURE.md), [FEATURE_PARITY_MATRIX.md](./FEATURE_PARITY_MATRIX.md), and [DESIGN_SYSTEM.md](./DESIGN_SYSTEM.md).

# Forge — Phased Implementation Plan

## 1. Environment & Project Structure

- **Project Root**: Standalone repository root (`.`)
- **Application ID / Namespace**: `com.forge.workout`
- **Target Platform**: Android (`minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`)
- **Initial v1 Toolchain Baseline**: Gradle 8.7, AGP 8.5.2, Kotlin 2.0.21, Compose BOM 2024.09.03, Room 2.6.1 (KSP), DataStore 1.1.1, Kotlinx Serialization 1.7.3, OpenJDK 17 (`Android Studio\jbr`). *(Current versions are managed in `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`.)*

```
native-app/
├── app/
│   ├── schemas/                         # Exported Room JSON schemas for migrations
│   └── src/
│       ├── main/
│       │   ├── java/com/forge/workout/
│       │   │   ├── ForgeApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── MainViewModel.kt
│       │   │   ├── di/AppContainer.kt
│       │   │   ├── domain/
│       │   │   │   ├── model/           # Exercise, Routine, Workout, Metrics, Settings
│       │   │   │   ├── stats/           # Pure StatsEngine (e1RM, PR classes, volume, streaks)
│       │   │   │   ├── util/            # UnitConverter, StarterCatalog, Formatters
│       │   │   │   └── workout/         # WorkoutEngine, RestTimerController
│       │   │   ├── data/
│       │   │   │   ├── local/           # ForgeDatabase, Entities, DAOs, Converters
│       │   │   │   ├── preferences/     # SettingsDataStore
│       │   │   │   ├── repository/      # Exercise, Routine, Workout, Metrics, ImageStorage
│       │   │   │   └── backup/          # ForgeBackupManager, SetCounterBackupImporter
│       │   │   ├── service/             # RestTimerForegroundService, AlarmReceiver, AlertPlayer
│       │   │   └── ui/
│       │   │       ├── theme/           # Color, Type, Theme (Precision Atelier Light/Dark)
│       │   │       ├── components/      # Shared buttons, cards, steppers, dialogs, mini-bar
│       │   │       ├── navigation/      # ForgeNavHost & bottom bar
│       │   │       ├── today/           # TodayScreen & ViewModel
│       │   │       ├── library/         # LibraryTabScreen (Routines | Exercises)
│       │   │       ├── exercises/       # Library, Detail, Edit, Photo picker
│       │   │       ├── routines/        # List, Detail, Builder, Prescription Sheet
│       │   │       ├── workout/         # ActiveWorkout, RestCard, SetSheet, Swap, Warmup, Summary
│       │   │       ├── history/         # HistoryList, SessionDetail, SetEditSheet, Compare
│       │   │       ├── progress/        # ProgressOverview, CanvasCharts, ExerciseProgress, Body
│       │   │       └── settings/        # SettingsScreen & Backup/SetCounter Importer dialogs
│       │   └── res/                     # Strings, adaptive launcher icons, themes
│       ├── test/                        # JVM Unit Tests (Domain, Stats, Engine, Importer)
│       └── androidTest/                 # Room + Compose Acceptance Scenarios A-E
├── PRODUCT_SPEC.md
├── DOMAIN_MODEL.md
├── USER_FLOWS.md
└── IMPLEMENTATION_PLAN.md
```

---

## 2. Phased Delivery Schedule & Quality Gates

### Phase 0 — Product Analysis & Planning (Complete)
- Deliverables: `PRODUCT_SPEC.md`, `DOMAIN_MODEL.md`, `USER_FLOWS.md`, `IMPLEMENTATION_PLAN.md`.

### Phase 1 — Foundation, Room Persistence, Design System & Navigation Shell
- Scaffold Gradle project + Manifest + adaptive launcher icon.
- Implement full `domain/model/*` & `UnitConverter` & `StarterCatalog`.
- Implement Room `ForgeDatabase` v1 (8 tables, FKs, indices, DAOs) + `SettingsDataStore` + Repositories + `AppContainer`.
- Implement Precision Atelier Light/Dark themes, tabular numeric typography, shared UI primitives, 4-tab `ForgeNavHost`, and cold-start unfinished session recovery dialog.
- **Gate**: `.\gradlew.bat assembleDebug testDebugUnitTest` passes cleanly.

### Phase 2 — Exercise Library & Routine Management
- Implement `ExerciseLibraryTab`, `ExerciseDetailScreen`, `ExerciseEditScreen` (dynamic `ExerciseKind` progressive disclosure, alternatives, internal photo picker/storage).
- Implement `RoutineLibraryTab` (folder filters, duplication, scheduling, archive/delete), `RoutineDetailScreen`, `RoutineBuilderScreen` (unified metadata + ordering + Exercise Picker Sheet + Routine Prescription Sheet).
- **Gate**: Unit tests proving Scenario A (same exercise with independent targets across 2 routines) + green debug APK build.

### Phase 3 — Active Workout Experience & Background Rest Timer
- Implement `WorkoutEngine` (routine/free/repeat session creation, routine-aware `lastSetForSlot` seeding, set CRUD/reorder, truthful exercise swap preserving completed work, workout pause net duration, crash recovery, finish + PR calculation).
- Implement `RestTimerForegroundService` + `RestTimerAlarmReceiver` + `AlertPlayer` + DataStore-persisted `ActiveRestTimerState` (chronometer countdown notification, high-priority end alert, screen-lock/Doze accuracy).
- Implement `ActiveWorkoutScreen`, `RestTimerCard`, `SetDetailsSheet`, `SwapExerciseSheet`, `ExerciseOrderSheet`, `WarmupScreen`, and `WorkoutSummaryScreen` (with PR highlights and optional cooldown).
- **Gate**: Unit tests (`WorkoutEngineTest`, `RestTimerTest`) verifying Scenarios B & C + green debug APK build.

### Phase 4 — History, Statistics, Body Metrics, Settings & Importer
- Implement `StatsEngine` (Epley e1RM, `per_side`/bar/bodyweight normalization, `WARMUP`-clean PR classes, streaks, heatmap buckets).
- Implement `HistoryScreen`, `SessionDetailScreen` (full set/note editing + Repeat workout), `HistoryCompareScreen`.
- Implement `ProgressScreen` (Overview + Interactive Canvas Line Chart `ExerciseProgressScreen` + Bodyweight & 10-site Measurements).
- Implement `TodayScreen`, `SettingsScreen`, `ForgeBackupManager`, and `SetCounterBackupImporter` (importing real SetCounter PWA `.json` backups cleanly).
- **Gate**: `StatsEngineTest`, `SetCounterImporterTest`, `ForgeBackupTest`, `UnitConverterTest` + green debug APK build.

### Phase 5 — Emulator End-to-End Acceptance & Visual Audit
- Run Android instrumented tests (`androidTest`) for Scenarios A–E (including Room persistence across simulated restarts).
- Boot `Pixel_8_Pro_API_34` emulator, install APK, test real `am force-stop` recovery and airplane-mode offline operation.
- Capture and visually inspect screenshots of all 12+ screens across:
  - Dark & Light themes
  - Standard Pixel 8 Pro (`1344x2992`) & Compact (`1080x2340`) phone sizes
- Iterate on any visual overflow, alignment, contrast, or touch-target ergonomics issues until every screen passes inspection.

---

## 3. Phase 5+ Extension Points (Future Roadmap Hooks)
The architecture intentionally keeps clean boundaries for adding secondary features later without refactoring core tables:
- **Standalone Timers**: Add `timer` package (`Stopwatch`, `Countdown`, `Tabata`) sharing `AlertPlayer` & `RestTimerForegroundService` channels.
- **Mesocycles**: Add `mesocycles` table linking `routineId` per week/day; `WorkoutEngine` already accepts optional progression weight adjustment.
- **Routine Templates / Generator**: `StarterCatalog` can load remote/local template packs through `RoutineRepository.importTemplate(...)`.
- **Cloud Sync**: Adding `updatedAt` + optional `deletedAt` sync metadata columns via Room `Migration(1, 2)` is clean because all IDs are client-generated UUIDs.
