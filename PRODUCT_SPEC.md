> **Historical Note (v1 Baseline):** This document captures the initial v1 product audit and "Precision Atelier" visual exploration. For the current UI design system, UX flows, and implemented feature/schema status, see [DESIGN_SYSTEM.md](./DESIGN_SYSTEM.md), [UX_REDESIGN.md](./UX_REDESIGN.md), and [FEATURE_PARITY_MATRIX.md](./FEATURE_PARITY_MATRIX.md).

# Forge — Product Specification & Functional Analysis of SetCounter

## 1. Executive Summary

**Forge** is a completely new, offline-first native Android strength training application (`com.forge.workout`, built with Kotlin + Jetpack Compose + Material 3 + Room SQLite).

The existing SetCounter / Routine Manager Angular PWA (`c:\SetCounter\`) served strictly as a **functional reference**. Forge introduces a new visual identity, a streamlined 4-tab mobile-first information architecture, a clean relational domain model that decouples reusable exercises from routine-specific prescriptions, and an active-workout experience engineered for one-handed gym use.

---

## 2. Functional Audit of the Existing SetCounter PWA

We inspected the complete SetCounter repository (`README.md`, `STATS.md`, `STORAGE.md`, `src/app/core/models/*`, `src/app/core/data/*`, `src/app/core/workout/*`, `src/app/core/stats/*`, `src/app/core/backup/*`, `src/app/features/*`, `src/app/layout/*`).

### 2.1 Existing Domain Entities & Relationships
- **Exercise** (`src/app/core/models/exercise.ts`):
  - Reusable catalog entry with `id`, `name`, `kind` (`weight_reps`, `weight_time`, `weight_reps_time_distance`, `time`, `distance`, `bodyweight_reps`, `bodyweight_time`), `muscleGroups` (14 options), `equipment` (9 options), `unilateral`, `alternativeIds`, `notes`, `imageIds` (stored as binary blobs in IndexedDB), `archived`, soft-delete `deletedAt`.
  - **Architectural flaw**: Training targets (`targetSets`, `targetWeightKg`, `targetReps`, `targetRepsMax`, `targetTimeSeconds`, `targetDistanceMeters`, `restSeconds`, `targetRir`, `targetRirMax`, `setTargets[]`) are stored directly on the `Exercise` entity instead of a routine-exercise join record.
  - Weight normalization flags: `weightCountMode` (`total` vs `per_side`), `weightIncludesBar` (only relevant for `barbell`/`multipower`), `barWeightKg` (`null` = inherit global `defaultBarbellKg`).
- **Routine** (`src/app/core/models/routine.ts`):
  - Holds `id`, `name`, `exerciseIds: Id[]`, `scheduledDays: WeekDay[]` (0 = Sunday..6 = Saturday), `automatic?: boolean`, `group?: string` (free-text folder name, max 40 chars), `archived`, `order`, `deletedAt`.
  - **Architectural flaws**: No description field, no per-routine exercise targets, strict deduplication prevents the same exercise appearing twice, no routine name snapshot on completed sessions.
- **WorkoutSession / SessionEntry / LoggedSet** (`src/app/core/models/session.ts`):
  - `WorkoutSession`: `id`, `routineId`, `startedAt`, `endedAt`, `entries`, `notes`, `warmup?` (`WarmupLog`), `cooldown?` (`CooldownLog`), optional `mesocycleId`/`mesoWeekIndex`/`mesoDay`.
  - `SessionEntry`: `exerciseId`, `sets`, `notes`. **No exercise snapshot** — relies on `ExerciseStore` still containing the exercise name/kind, which forces `ExerciseStore.remove()` to block deletion if referenced by any session.
  - `LoggedSet`: `id`, `kind` (`warmup`, `working`, `dropset`, `failure`), `side` (`both`, `left`, `right`), `weightKg`, `reps`, `timeSeconds`, `distanceMeters`, `rpe`, `rir`, `restOverrideSeconds`, `completedAt`, `firstHalfCompletedAt`, `notes`.
- **Body Metrics** (`src/app/core/models/body-metrics.ts`):
  - `BodyweightEntry` (`takenAt`, `weightKg`, `notes`) and `BodyMeasurementEntry` (`takenAt`, 10 cm sites: `neck`, `chest`, `waist`, `hips`, `leftArm`, `rightArm`, `leftThigh`, `rightThigh`, `leftCalf`, `rightCalf`, `notes`).
- **Mesocycle, Profile, TrainerProfile, Coaching** (`mesocycle.ts`, `profile.ts`, `coaching.ts`):
  - Multi-week blocks with progression and optional Supabase trainer/client sync.

### 2.2 Exercise Management (`src/app/features/exercises/`)
- Search (accent-insensitive), sorting (`alphabetical`, `last_used`, `most_used`), muscle group & equipment multi-select filters, archive toggle, bulk multi-select actions with 7s Undo.
- Detail screen displays metadata, gallery images, best PR & sparkline, scalar targets, notes, and containing routines — **but omits per-set targets and alternative exercises**.
- Form uses `ExerciseKind` type guards to hide irrelevant fields, supports `min-max` rep/RIR ranges, per-set target rows (`setTargets[]`), camera/gallery photos, and alternative pickers.

### 2.3 Routine Management (`src/app/features/routines/`)
- List grouped by free-text folder string with cross-group drag-and-drop, scheduled weekday chips, bulk selection, duplication, archive/delete, templates (5 presets), and a 6-step generator wizard.
- **UX Split**: Routine create/edit form (`RoutineFormComponent`) edits ONLY metadata (`name`, `scheduledDays`, `automatic`, `group`); adding/reordering exercises happens on `RoutineDetailComponent` via a separate modal.

### 2.4 Workout Execution Lifecycle (`src/app/core/workout/`, `src/app/features/workout/`)
- 4 entry flows: from routine (optional `/workout/warmup`), from mesocycle (with weight adjuster), free workout (skips warmup), repeat historical session (clones sets with `completedAt = null`, skips warmup).
- Warmup screen resets `startedAt = Date.now()` on Continue or Skip so warmup duration is excluded from workout net duration.
- **Hidden side effects found**:
  - `WorkoutSessionService.syncRoutineExerciseOrder()` mutates `Routine.exerciseIds` immediately whenever exercises are added/removed/swapped/reordered mid-workout, even if the user later discards the session.
  - `WorkoutSessionService.raiseTargetWeightIfExceeded()` immediately bumps global `Exercise.targetWeightKg` whenever a completed work set exceeds it.
  - `CooldownComponent` runs after clicking Finish, and `finish()` stamps `endedAt = Date.now()` *after* cooldown, while `HistoryDetailComponent` adds `workoutMs + warmupMs + cooldownMs` — double-counting cooldown duration.
- Mid-workout exercise swap (`replaceEntryExercise`): keeps completed sets on the entry and swaps `exerciseId` to the replacement exercise, **re-attributing completed sets of Exercise A to Exercise B**.

### 2.5 Set Logging System
- One-exercise-at-a-time focused view with swipe navigation and inline numeric inputs tailored to `ExerciseKind`.
- Optional unilateral half-set mode (`unilateralHalfSets`: empty → first half → full → empty).
- Qualitative attributes (`SetType`, `Side`, `RPE`, `RIR`, per-set `notes`) live in `SetLogDialogComponent` (optional auto-open on set completion).
- `WorkoutSessionService.reorderSets()` exists in code but has no UI trigger; `restOverrideSeconds` has no UI editor.

### 2.6 Rest Timer Behavior (`WorkoutRestTimerComponent`, `BeepService`, `HapticsService`, `NotificationService`)
- Cascade: `set.restOverrideSeconds ?? exercise.restSeconds ?? settings.defaultRestSeconds` (or `unilateralHalfRestSeconds` on first half).
- Timestamp math (`startedAt`, `targetEndsAt`, `pausedAt`) with overtime counting (`-0:15` in red) when `autoCloseRest === false`.
- Controls: Pause, Resume, `-15s`, `+15s`, Skip, Reset when expired.
- **PWA limitation**: Rest state is in-memory only (lost on reload/process death) and relies on foreground `setTimeout` + Service Worker notification when hidden, which Android OEM background restrictions can throttle.

### 2.7 Active Workout Persistence & Recovery
- `setCounter:activeSession` persisted synchronously to `localStorage` on every mutation (`schemaVersion: 7`).
- On cold boot, `BootstrapService` exposes `pendingRestore`; `ShellComponent` shows a non-dismissible dialog to Continue or Discard.
- `sessionPausedAt` is in-memory only, so closing the app while paused loses pause time.

### 2.8 Workout History & Editing (`src/app/features/history/`)
- Monthly heatmap calendar, monthly summary, current/longest streak (with 1-day grace), search by routine name/session notes (does NOT search exercise names), routine filter.
- Session detail allows editing numeric set values + RPE/RIR and deleting sets, **but omits editing session notes, entry notes, set notes, set type, or side, and hides RPE/RIR/type/notes in the detail view**.
- Repeating a session clones structure with completion cleared.
- `HistoryCompareComponent` exists at `/history/compare` but has **zero UI links** navigating to it.

### 2.9 Statistics & Progress (`src/app/core/stats/`)
- Epley e1RM (`weight * (1 + reps/30)` for `1..20` reps), volume (`effectiveWeight * reps` excluding warmups), dual PR classes for `weight_reps` (bodyweight `reps` vs weighted `e1rm`), weight normalization (`per_side ×2` on bilateral before `+bar`, optional bodyweight contribution).
- **Bugs found**:
  - `Settings.weightUnit` (`'kg' | 'lb'`) is a dead setting in UI/stats — everything hardcodes `kg`.
  - `prCountForSessions`, `wasPrAt`, `isPotentialPR`, and `lastSetForSlot` do not exclude `warmup` sets (unlike `bestRecord` and `bestPerSessionSeries`).
  - `/metrics` (Bodyweight & Body Measurements) is only linked from a Dashboard card that is hidden when no weigh-ins exist — unreachable when empty on mobile!

### 2.10 Settings & Storage (`STORAGE.md`)
- `localStorage` for small/sync blobs (`setCounter:*`) + IndexedDB (`setCounter` DB v3: `exerciseImages`, `backups`, `domainData` for sessions).
- JSON export (`routine-manager-YYYY-MM-DD.json`) produces a flat `Record<string, string>` where each value is itself a JSON-stringified `{ schemaVersion, data }` envelope (double-encoded JSON).

---

## 3. Feature Triage: Core vs. Secondary vs. Future Roadmap

| Category | Features | Target Phase in Forge |
|---|---|---|
| **Essential Core** | Exercise library CRUD (7 kinds, normalization, alternatives, notes, photos, archive/delete), Routine CRUD + per-routine exercise prescriptions + scheduling + duplication + folders, Active workout (focused single-exercise flow, previous performance seeding, fast set logging, dynamic add/remove/reorder/swap preserving history, pause/resume excluding pauses, crash recovery, summary + PRs + optional warmup/cooldown), Background-reliable Rest Timer (Foreground Service + Alarm fallback + audio/vibration + overtime), History (browse, search, filter, detail, full historical edit, repeat, delete), Core Progress (e1RM, weight/rep/time/distance/volume PRs, interactive charts, activity calendar, bodyweight & measurements), Offline SQLite persistence, Native JSON Backup + SetCounter PWA Importer, Settings (`kg`/`lb`, rest defaults, alerts, theme) | **Phases 1–4 (MVP)** |
| **Useful Secondary** | Session Comparison UI, Manual backdated workout logging, CSV export, Curated starter library & sample routines | **Phase 4 / Polish** |
| **Future Roadmap** | Standalone Stopwatch / Countdown / Tabata timers, Hands-free automatic workout runner + TTS voice cues, Routine generator questionnaire wizard, Mesocycle periodization blocks, Shareable routine deep links, Optional cloud sync / user accounts / Trainer-Client portal, AI training assistant | **Phase 5+ (Architecture-ready)** |

---

## 4. Key Domain & UX Improvements in Forge

1. **Routine-Specific Prescriptions (`RoutineExercise`)**: Decouples catalog `Exercise` defaults from each routine's `RoutineExercise` prescription (sets, weight, reps/range, time, distance, RIR/range, rest, per-set targets, notes). Bench Press can be `3 × 6–8 @ 100 kg (180s rest)` in Strength Upper and `4 × 10–12 @ 75 kg (90s rest)` in Hypertrophy Push without duplicating the exercise or splitting PR history.
2. **Immutable Historical Snapshots**: `WorkoutSession` stores `routineNameSnapshot` and `SessionEntry` stores `exerciseNameSnapshot`, `exerciseKindSnapshot`, and weight normalization snapshots (`weightCountModeSnapshot`, `weightIncludesBarSnapshot`, `barWeightKgSnapshot`, `unilateralSnapshot`). Exercises and routines can be freely edited, archived, or deleted without breaking or altering historical sessions.
3. **Truthful Exercise Swap**: If an exercise has completed sets when swapped mid-workout, completed sets remain attributed to the original exercise and the replacement exercise is inserted immediately after (`position + 1`) for the remaining work. Only unstarted exercises swap in-place.
4. **No Silent Catalog Mutations**: Editing/reordering during a workout affects ONLY the active session unless explicitly saved back, preventing discarded workouts from corrupting routines or global weights.
5. **Working `kg` ↔ `lb` Unit System**: Canonical metric storage (`kg`, `cm`) with full bidirectional conversion across every form, active workout stepper, rest hint, chart, summary, and stat display.
6. **Clean PR & Previous-Set Filtering**: `SetType.WARMUP` is strictly excluded from ALL PR checks (`isPotentialPR`, `wasPrAt`, `prCountForSession`, `recentPrs`), volume calculations, and `lastSetForSlot` pre-population.
7. **Routine-Context Pre-Population**: `lastSetForSlot` checks `(exerciseId, routineId, slotIndex)` first before falling back to `(exerciseId, anySession, slotIndex)` and finally routine prescription targets.
8. **True Background Rest Timer & Persisted Workout Pause**: Active rest timer persists to DataStore and runs via an Android `RestTimerForegroundService` (`specialUse` + `AlarmManager` fallback) with lock-screen chronometer & completion alert; workout pause timestamps (`pausedAt`, `totalPausedMs`) persist in SQLite across process kills.
9. **Unified Routine Builder & Full Historical Editing**: Single cohesive builder manages routine metadata, exercise list, ordering, and per-routine prescriptions; session detail allows editing set values, set type, side, RPE, RIR, set notes, entry notes, and session notes.
10. **Always-Reachable Progress & Body Metrics**: Progress tab organizes Overview, Exercise Charts, and Body Metrics (Bodyweight + 10-site Measurements) cleanly with zero orphaned routes.

---

## 5. Visual Identity: "Precision Atelier"

- **Dark Theme (Primary Gym Environment)**:
  - Background: `#0B0D10` (Obsidian)
  - Surface: `#13171D` / Elevated: `#1C222B` / Border: `#2A323E`
  - Primary Action: `#C8F542` (Electric Volt) with `#0B0D10` ink — maximum readability under gym lighting
  - Secondary Accent: `#4FD1C5` (Cool Teal) for rest timer & secondary highlights
  - PR / Achievement: `#F6AD55` (Amber Gold)
  - Destructive / Overtime: `#FF5C6C` (Signal Coral)
- **Light Theme (High-Contrast Daylight)**:
  - Background: `#F6F7F9` (Alabaster)
  - Surface: `#FFFFFF` / Elevated: `#ECEFF4` / Border: `#D8DFE8`
  - Primary Action: `#166534` (Deep Forest) with `#FFFFFF` ink / Container `#DEF7A5`
  - Secondary Accent: `#0F766E` / PR Amber: `#B45309` / Destructive: `#C81E1E`
- **Typography & Ergonomics**:
  - Tabular numerals (`fontFeatureSettings = "tnum"`) on every weight, rep, duration, and countdown readout so numbers never jitter.
  - Minimum `48dp` touch targets (`56dp`–`64dp` on primary workout completion and rest controls).
  - 4-tab bottom navigation (`Today`, `Library`, `History`, `Progress`) hidden during active workout to eliminate accidental taps and maximize focus.
