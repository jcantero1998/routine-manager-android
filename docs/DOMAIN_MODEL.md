> **Historical Note (v1 Schema Baseline):** This document covers the initial Room `version = 1` schema. The database has since migrated through `version = 5`:
> - `v1 -> v2`: `mesocycles`, `routines.automatic`, and mesocycle session columns.
> - `v2 -> v3`: `sync_outbox`, `sync_tombstones`, `sync_cursors`, and `user_profiles`.
> - `v3 -> v4`: `supersetGroup` on `routine_exercises` and `session_entries`.
> - `v4 -> v5`: `rightWeightKg` and `rightReps` on `logged_sets` (unilateral per-side tracking).
>
> See `ForgeDatabase.kt`, `Entities.kt`, `SyncEntities.kt`, and `app/schemas/` for the exact current schema.

# Forge — Domain Model, Database Schema & Backup Specification

## 1. Architecture & Persistence Strategy

Forge uses an **offline-first local persistence architecture** backed by:
1. **Room (SQLite)** (`ForgeDatabase`, `version = 1`, `exportSchema = true`): relational domain catalog, routines, routine prescriptions, workout sessions, entries, logged sets, bodyweight, and body measurements.
2. **Jetpack DataStore (Preferences)** (`SettingsDataStore`): user preferences (`AppSettings`) and active rest timer state (`ActiveRestTimerState`) so rest countdowns survive process death cleanly.
3. **Internal App Storage (`filesDir/exercise_images/`)**: compressed JPEG exercise photos referenced by relative filename/ID in `ExerciseEntity.imagePaths`, guaranteeing zero external URI permission expiry.

All weights are stored canonically in **kilograms (`Double`)** and body measurements in **centimeters (`Double`)**. Conversion to `lb` happens strictly at UI formatting/input boundaries (`UnitConverter`).

---

## 2. Core Domain Enumerations

### `ExerciseKind` (7 supported types)
| Value | Requires Weight | Requires Reps | Requires Time | Requires Distance | Uses Bodyweight | Natural PR Metric |
|---|---|---|---|---|---|---|
| `WEIGHT_REPS` | Yes | Yes | No | No | No | `E1RM` (dual-class with bodyweight `REPS`) |
| `WEIGHT_TIME` | Yes | No | Yes | No | No | `WEIGHT` |
| `WEIGHT_REPS_TIME_DISTANCE` | Yes | Yes | Yes | Yes | No | `TIME` |
| `TIME` | No | No | Yes | No | No | `TIME` |
| `DISTANCE` | No | No | No* | Yes | No | `DISTANCE` |
| `BODYWEIGHT_REPS` | No* | Yes | No | No | Yes | `REPS` (or `E1RM` when BW enabled) |
| `BODYWEIGHT_TIME` | No* | No | Yes | No | Yes | `TIME` |

*\*Note: `BODYWEIGHT_REPS` / `BODYWEIGHT_TIME` support optional added load / band assistance (`weightKg` positive/negative) when configured, while keeping UI focused by default.*

### Other Enums
- **`MuscleGroup`** (14): `CHEST`, `BACK`, `SHOULDERS`, `BICEPS`, `TRICEPS`, `FOREARMS`, `CORE`, `QUADS`, `HAMSTRINGS`, `GLUTES`, `CALVES`, `CARDIO`, `FULL_BODY`, `OTHER`.
- **`Equipment`** (9): `BARBELL`, `DUMBBELL`, `MACHINE`, `SMITH_MACHINE` (maps SetCounter `multipower`), `CABLE`, `BODYWEIGHT`, `KETTLEBELL`, `BAND`, `OTHER`.
- **`WeightCountMode`** (2): `TOTAL`, `PER_SIDE`.
- **`SetType`** (4): `WARMUP`, `WORKING`, `DROPSET`, `FAILURE`.
- **`Side`** (3): `BOTH`, `LEFT`, `RIGHT`.
- **`SessionStatus`** (3): `IN_PROGRESS`, `PAUSED`, `COMPLETED`.
- **`WeightUnit`** (2): `KG`, `LB`.
- **`ThemeMode`** (3): `SYSTEM`, `LIGHT`, `DARK`.
- **`BodyPart`** (10): `NECK`, `CHEST`, `WAIST`, `HIPS`, `LEFT_ARM`, `RIGHT_ARM`, `LEFT_THIGH`, `RIGHT_THIGH`, `LEFT_CALF`, `RIGHT_CALF`.

---

## 3. Room SQLite Schema (Version 1)

### 3.1 `exercises`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `name` | `TEXT` | NOT NULL | Display name |
| `kind` | `TEXT` | NOT NULL | `ExerciseKind` |
| `muscleGroupsJson` | `TEXT` | NOT NULL | JSON `List<MuscleGroup>` |
| `equipmentJson` | `TEXT` | NOT NULL | JSON `List<Equipment>` |
| `unilateral` | `INTEGER` | NOT NULL, 0 | Boolean |
| `alternativeIdsJson` | `TEXT` | NOT NULL | JSON `List<String>` |
| `notes` | `TEXT` | NOT NULL, `""` | Instructions & notes |
| `imagePathsJson` | `TEXT` | NOT NULL, `"[]"` | JSON `List<String>` relative filenames |
| `defaultSets` | `INTEGER` | NULL | Default target sets |
| `defaultWeightKg` | `REAL` | NULL | Default weight in exercise's count mode |
| `defaultReps` | `INTEGER` | NULL | Default reps / min reps |
| `defaultRepsMax` | `INTEGER` | NULL | Upper bound if range (`> defaultReps`) |
| `defaultTimeSeconds` | `INTEGER` | NULL | Default duration |
| `defaultDistanceMeters` | `REAL` | NULL | Default distance |
| `defaultRir` | `INTEGER` | NULL | Default RIR / min RIR |
| `defaultRirMax` | `INTEGER` | NULL | Upper bound if range (`> defaultRir`) |
| `defaultRestSeconds` | `INTEGER` | NULL | Exercise default rest (`null` → global) |
| `defaultSetTargetsJson` | `TEXT` | NOT NULL, `"[]"` | JSON `List<SetTarget>` |
| `weightCountMode` | `TEXT` | NOT NULL, `"TOTAL"` | `TOTAL` or `PER_SIDE` |
| `weightIncludesBar` | `INTEGER` | NOT NULL, 1 | Relevant for `BARBELL` / `SMITH_MACHINE` |
| `customBarWeightKg` | `REAL` | NULL | `null` → inherit `Settings.defaultBarbellKg` |
| `isArchived` | `INTEGER` | NOT NULL, 0 | Hidden from active catalog pickers |
| `createdAt` | `INTEGER` | NOT NULL | Epoch ms |
| `updatedAt` | `INTEGER` | NOT NULL | Epoch ms |

### 3.2 `routines`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `name` | `TEXT` | NOT NULL | Routine title |
| `description` | `TEXT` | NOT NULL, `""` | Optional routine notes/description |
| `folderGroup` | `TEXT` | NOT NULL, `""` | Normalized folder name (`""` = ungrouped) |
| `scheduledDaysJson` | `TEXT` | NOT NULL, `"[]"` | JSON `List<Int>` ISO weekdays (`1` Mon..`7` Sun) |
| `isArchived` | `INTEGER` | NOT NULL, 0 | Archived toggle |
| `sortOrder` | `INTEGER` | NOT NULL, 0 | Display ordering |
| `createdAt` | `INTEGER` | NOT NULL | Epoch ms |
| `updatedAt` | `INTEGER` | NOT NULL | Epoch ms |

### 3.3 `routine_exercises` (Decoupled Routine Prescription!)
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `routineId` | `TEXT` | NOT NULL, FK → `routines(id)` `ON DELETE CASCADE`, INDEX | Parent routine |
| `exerciseId` | `TEXT` | NOT NULL, FK → `exercises(id)` `ON DELETE CASCADE`, INDEX | Catalog exercise (allows reuse across routines AND multiple occurrences if desired) |
| `position` | `INTEGER` | NOT NULL | 0-based order inside routine |
| `targetSets` | `INTEGER` | NOT NULL, 3 | Planned set count |
| `targetWeightKg` | `REAL` | NULL | Routine-specific weight target |
| `targetReps` | `INTEGER` | NULL | Routine-specific reps (or range min) |
| `targetRepsMax` | `INTEGER` | NULL | Range max (`> targetReps`) |
| `targetTimeSeconds` | `INTEGER` | NULL | Routine-specific time |
| `targetDistanceMeters` | `REAL` | NULL | Routine-specific distance |
| `targetRir` | `INTEGER` | NULL | Routine-specific RIR (or range min) |
| `targetRirMax` | `INTEGER` | NULL | Range max (`> targetRir`) |
| `restSeconds` | `INTEGER` | NULL | Routine-specific rest (`null` → exercise default → global default) |
| `setTargetsJson` | `TEXT` | NOT NULL, `"[]"` | Per-set override list `List<SetTarget>` |
| `notes` | `TEXT` | NOT NULL, `""` | Routine-specific coaching/execution cue |

### 3.4 `workout_sessions`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `routineId` | `TEXT` | NULL, INDEX | Nullable FK-less reference so routine deletion never breaks history |
| `routineNameSnapshot` | `TEXT` | NOT NULL, `""` | Preserved routine name (`""` = Free Workout) |
| `status` | `TEXT` | NOT NULL, INDEX | `IN_PROGRESS`, `PAUSED`, `COMPLETED` |
| `startedAt` | `INTEGER` | NOT NULL, INDEX | Epoch ms |
| `endedAt` | `INTEGER` | NULL | Epoch ms when completed |
| `pausedAt` | `INTEGER` | NULL | Persisted pause timestamp while `PAUSED` |
| `totalPausedMs` | `INTEGER` | NOT NULL, 0 | Accumulated pause duration excluded from net workout time |
| `warmupDurationMs` | `INTEGER` | NULL | `null` if skipped |
| `warmupNotes` | `TEXT` | NOT NULL, `""` | Optional warmup notes |
| `cooldownDurationMs` | `INTEGER` | NULL | `null` if skipped |
| `cooldownNotes` | `TEXT` | NOT NULL, `""` | Optional cooldown notes |
| `notes` | `TEXT` | NOT NULL, `""` | Session notes |
| `createdAt` | `INTEGER` | NOT NULL | Epoch ms |
| `updatedAt` | `INTEGER` | NOT NULL | Epoch ms |

### 3.5 `session_entries`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `sessionId` | `TEXT` | NOT NULL, FK → `workout_sessions(id)` `ON DELETE CASCADE`, INDEX | Parent session |
| `exerciseId` | `TEXT` | NOT NULL, INDEX | Source exercise ID (not FK-restricted so deleting an exercise preserves history!) |
| `position` | `INTEGER` | NOT NULL | 0-based order |
| `exerciseNameSnapshot` | `TEXT` | NOT NULL | Preserved name at workout time |
| `exerciseKindSnapshot` | `TEXT` | NOT NULL | Preserved `ExerciseKind` |
| `unilateralSnapshot` | `INTEGER` | NOT NULL, 0 | Preserved unilateral flag |
| `weightCountModeSnapshot` | `TEXT` | NOT NULL, `"TOTAL"` | Preserved weight mode |
| `weightIncludesBarSnapshot` | `INTEGER` | NOT NULL, 1 | Preserved bar flag |
| `barWeightKgSnapshot` | `REAL` | NULL | Preserved bar weight |
| `defaultRestSecondsSnapshot` | `INTEGER` | NULL | Routine prescription rest or exercise default rest |
| `targetSummarySnapshot` | `TEXT` | NOT NULL, `""` | Human-readable prescription summary |
| `notes` | `TEXT` | NOT NULL, `""` | Per-exercise session notes |

### 3.6 `logged_sets`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `TEXT` | PK | UUID |
| `sessionEntryId` | `TEXT` | NOT NULL, FK → `session_entries(id)` `ON DELETE CASCADE`, INDEX | Parent entry |
| `position` | `INTEGER` | NOT NULL | 0-based set index |
| `setType` | `TEXT` | NOT NULL, `"WORKING"` | `WARMUP`, `WORKING`, `DROPSET`, `FAILURE` |
| `side` | `TEXT` | NOT NULL, `"BOTH"` | `BOTH`, `LEFT`, `RIGHT` |
| `weightKg` | `REAL` | NULL | Logged weight (or added/assisted kg) |
| `reps` | `INTEGER` | NULL | Logged reps |
| `timeSeconds` | `INTEGER` | NULL | Logged time |
| `distanceMeters` | `REAL` | NULL | Logged distance |
| `rpe` | `REAL` | NULL | 1.0–10.0 |
| `rir` | `INTEGER` | NULL | 0–10 |
| `targetWeightKg` | `REAL` | NULL | Planned target weight for reference |
| `targetReps` | `INTEGER` | NULL | Planned target reps / min |
| `targetRepsMax` | `INTEGER` | NULL | Planned target reps max |
| `targetTimeSeconds` | `INTEGER` | NULL | Planned target time |
| `targetDistanceMeters` | `REAL` | NULL | Planned target distance |
| `targetRir` | `INTEGER` | NULL | Planned RIR / min |
| `targetRirMax` | `INTEGER` | NULL | Planned RIR max |
| `restOverrideSeconds` | `INTEGER` | NULL | Per-set rest override |
| `firstHalfCompletedAt` | `INTEGER` | NULL | Unilateral 1st-half timestamp |
| `completedAt` | `INTEGER` | NULL | Completion timestamp (`null` = pending) |
| `notes` | `TEXT` | NOT NULL, `""` | Per-set notes |

### 3.7 `bodyweight_entries` & `body_measurement_entries`
- **`bodyweight_entries`**: `id (PK)`, `takenAt (INDEX)`, `weightKg`, `notes`, `createdAt`, `updatedAt`.
- **`body_measurement_entries`**: `id (PK)`, `takenAt (INDEX)`, `neckCm`, `chestCm`, `waistCm`, `hipsCm`, `leftArmCm`, `rightArmCm`, `leftThighCm`, `rightThighCm`, `leftCalfCm`, `rightCalfCm` (all `REAL NULL`), `notes`, `createdAt`, `updatedAt`.

---

## 4. DataStore Preferences (`AppSettings` & `ActiveRestTimerState`)

### `AppSettings` Defaults
- `themeMode = SYSTEM`
- `weightUnit = KG`
- `defaultBarbellKg = 20.0`
- `defaultRestSeconds = 90`
- `preWarningSeconds = 10`
- `autoRestTimer = true`
- `autoCloseRest = false` (counts overtime in negative red until dismissed)
- `soundEnabled = true`
- `vibrationEnabled = true`
- `notificationsEnabled = true`
- `warmupScreenEnabled = false` (optional via menu or toggle; fast start by default!)
- `cooldownScreenEnabled = true` (integrated inside Workout Summary screen)
- `unilateralHalfSets = true`
- `unilateralHalfRestSeconds = 0`
- `showEffectiveWeight = true`
- `includeBodyweightInE1rm = false`
- `firstDayOfWeek = 1` (Monday)

### `ActiveRestTimerState` (Persisted in DataStore)
- `isActive: Boolean`
- `startedAtEpochMs: Long`
- `targetEndsAtEpochMs: Long`
- `pausedAtEpochMs: Long?`
- `totalDurationSeconds: Int`
- `exerciseName: String`
- `setLabel: String`

---

## 5. Business Rules, Math & Invariants

1. **Rest Duration Resolution**:
   `set.restOverrideSeconds ?: entry.defaultRestSecondsSnapshot ?: settings.defaultRestSeconds`
   - For unilateral first-half tap: `settings.unilateralHalfRestSeconds` (if `> 0`).
2. **Weight Normalization** (`StatsEngine.effectiveWeightKg`):
   - If `!settings.showEffectiveWeight` → raw `weightKg`.
   - If `weightKg <= 0` → raw `weightKg` (do NOT add bar weight to 0/negative sets).
   - Step 1: if `weightCountMode == PER_SIDE && !unilateral` → `weightKg * 2.0`.
   - Step 2: if `!weightIncludesBar && (BARBELL in equipment || SMITH_MACHINE in equipment)` → `+ (customBarWeightKg ?: settings.defaultBarbellKg)`.
3. **Bodyweight Exercise Contribution**:
   - Only when `kind == BODYWEIGHT_REPS && settings.showEffectiveWeight && settings.includeBodyweightInE1rm && latestBodyweightKg != null`:
     `systemWeight = latestBodyweightKg + (set.weightKg ?: 0.0)`.
4. **Epley 1RM**:
   - `weight * (1.0 + reps / 30.0)` for `weight > 0` and `1 <= reps <= 20` (`weight` when `reps == 1`; `null` when `reps > 20`).
5. **PR Class Separation & Warmup Exclusion**:
   - ALL PR, best record, volume, and `lastSetForSlot` functions require `set.completedAt != null && set.setType != SetType.WARMUP`.
   - Within `WEIGHT_REPS`, unweighted sets (`weightKg == null || weightKg <= 0.0`) compete solely in the `REPS` PR class, never against weighted sets (`E1RM` class).
6. **Net Workout Duration**:
   - When `status == PAUSED` at instant `t`: `max(0L, t - startedAt - totalPausedMs - (t - pausedAt))`.
   - Otherwise at `t` (or `endedAt`): `max(0L, end - startedAt - totalPausedMs)`.

---

## 6. Backup & SetCounter PWA Importer Specification

### 6.1 Native Forge Backup (`forge-backup-YYYY-MM-DD.json`)
```json
{
  "format": "forge_backup",
  "schemaVersion": 1,
  "exportedAt": 1763540000000,
  "settings": { ... },
  "exercises": [ ... ],
  "routines": [ ... ],
  "routineExercises": [ ... ],
  "sessions": [ ... ],
  "bodyweight": [ ... ],
  "measurements": [ ... ]
}
```
Imported inside a single `ForgeDatabase.withTransaction` block.

### 6.2 SetCounter PWA Backup Importer (`routine-manager-YYYY-MM-DD.json`)
SetCounter exports a flat JSON object `Map<String, String>` where each `setCounter:*` value is a **JSON-encoded string** containing `{ "schemaVersion": N, "data": ... }`:
- `setCounter:exercises` (v1–v10): Maps `ExerciseKind` 1:1; maps `Equipment` (`multipower` -> `SMITH_MACHINE`); maps `MuscleGroup` (`fullbody` -> `FULL_BODY`); maps `target*` -> `default*`; skips rows with `deletedAt != null`; clears `imageIds` (not included in PWA `.json` files).
- `setCounter:routines` (v1–v4): Skips `deletedAt != null`; converts `WeekDay` (`0 = Sunday` -> ISO `7 = Sunday`, `1..6` preserved); expands `exerciseIds` into `RoutineExerciseEntity` rows seeded from the referenced SetCounter exercise's scalar/per-set targets so all existing prescriptions immediately transfer cleanly into Forge's decoupled model!
- `setCounter:sessions` (v1–v8): Skips `deletedAt != null`; converts finalized sessions (`endedAt != null`) as `COMPLETED` and active (`endedAt == null`) cleanly; backfills `routineNameSnapshot` from imported routines map and `exerciseNameSnapshot`/`exerciseKindSnapshot`/normalization snapshots from imported exercises map (with safe fallback `"Deleted Exercise"` / `WEIGHT_REPS` if catalog entry was previously deleted).
- `setCounter:bodyweight` (v1–v2) & `setCounter:measurements` (v1–v2): Skips `deletedAt != null`.
- `setCounter:settings` (v1–v21): Imports compatible preferences (`weightUnit`, `defaultBarbellKg`, `defaultRestSeconds`, `preWarningSeconds`, `autoRestTimer`, `autoCloseRest`, `soundEnabled`, `hapticsEnabled`, `notificationsEnabled`, `showEffectiveWeight`, `includeBodyweightInE1rm`, `unilateralHalfSets`, `unilateralHalfRestSeconds`, `theme`).
