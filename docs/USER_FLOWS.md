> **Historical Note (v1 Baseline):** This document describes the initial v1 navigation and screen flows (`Today | Library | History | Progress` and Precision Atelier styling). For current Warm Monolith flows, see [UX_REDESIGN.md](./UX_REDESIGN.md) and [TESTING_GUIDE.md](./TESTING_GUIDE.md).

# Forge — Information Architecture & User Flows

## 1. Navigation Architecture

Forge uses a **4-tab primary navigation bar** designed around training rhythm and zero navigation clutter:

1. **Today** (`today`) — Daily launchpad: active session banner (if minimized), today's scheduled routine with 1-tap start, quick start free workout, weekly consistency dots, and last session card.
2. **Library** (`library`) — Unified segmented view with two first-class workspaces: **Routines** | **Exercises**, keeping routine building and catalog curation immediately adjacent.
3. **History** (`history`) — Chronological training log, search (routine, exercise names, notes), routine & date filters, session comparison, and full post-workout editing.
4. **Progress** (`progress`) — Segmented analytics: **Overview** (streaks, calendar heatmap, PRs) | **Exercises** (interactive charts) | **Body** (bodyweight & 10-site body measurements, always accessible).

**Focused Modality**: Entering Active Workout (`workout_active`), Warmup (`workout_warmup`), Workout Summary (`workout_summary/{id}`), or Editors hides the bottom navigation bar to maximize vertical gym screen real estate and prevent accidental tab switches mid-set. If the user taps Minimize (`<`), a sleek `ActiveWorkoutMiniBar` sits above the bottom nav bar until resumed or finished.

---

## 2. Core User Flows (All 12 Required Surfaces)

### 2.1 Today (Home) Screen
- **Empty first-run state**: Friendly welcome card inviting the user to **Create First Routine**, **Browse Exercises**, or **Load Starter Pack** (20 core exercises + 2 sample routines) / **Import SetCounter Backup**.
- **Active Workout Present**: Top highlighted Obsidian/Volt card showing live timer, routine name, and **Resume Workout** button.
- **Populated state**:
  1. Greeting + current date + top-right Settings gear button.
  2. **Today's Training** hero card: matches routines scheduled for today's weekday (`DayOfWeek`), displaying exercise count and 1-tap **Start Workout** CTA. If none scheduled today, shows next/most recent routines + **Start Free Workout** button.
  3. **This Week** 7-day consistency pill strip (`M T W T F S S`) + completed sessions count.
  4. **Last Workout** compact summary card -> opens `SessionDetailScreen` or 1-tap **Repeat**.

### 2.2 Exercise Library (`Library` → `Exercises` segment)
- Instant search bar (accent-insensitive) + horizontal filter row (Muscle Group modal/chips, Equipment modal/chips, Show Archived toggle) + Sort pill (`A–Z`, `Recently Used`, `Most Used`).
- Each row shows exercise name, primary muscle & equipment tags, kind badge (if non-standard like `Time` or `Bodyweight`), and last best mark.
- Floating/Header `+ New Exercise` action.

### 2.3 Exercise Creation & Editing (`ExerciseEditScreen`)
- **Progressive Disclosure**:
  1. **Essential Block**: Name, Exercise Type (`ExerciseKind` picker adapting the rest of the form!), Muscle Groups (multi-select chips), Equipment (multi-select chips), **Default Targets** (ONLY shows fields relevant to the chosen `ExerciseKind`: Sets, Weight in kg/lb, Reps or `6-12` range, Time, Distance, Default Rest).
  2. **Collapsible Advanced Options**:
     - Weight Mode (`Total` vs `Per Side`).
     - Barbell Mode (`Includes bar` toggle + custom bar weight, shown ONLY when `Barbell` or `Smith Machine` is selected).
     - Unilateral movement toggle.
     - Target RIR / RIR range (`1-3`).
     - Per-set target overrides toggle (dynamic list matching target sets).
     - Alternative Exercises multi-picker.
     - Instructions / Coaching Notes.
     - Optional Exercise Photos (Android Photo Picker -> copied to internal storage).

### 2.4 Exercise Detail (`ExerciseDetailScreen`)
- Header with name, exercise type, unilateral badge, muscle/equipment tags, and top-bar Edit / Archive / Delete actions.
- Photo strip (if photos exist, tap to view full-screen).
- **Performance Snapshot** card: All-time Best PR + "View Progress Charts →" CTA.
- **Default Configuration** card: sets, targets, weight conventions (e.g., `Per side`, `Excludes 20 kg bar`), RIR, rest.
- **Alternative Exercises**: tappable list navigating to each alternative.
- **Used in Routines**: tappable list of routines referencing this exercise.
- **Delete Safety**: Deleting warns clearly; thanks to session snapshots, historical workouts remain 100% intact even after deletion.

### 2.5 Routine List (`Library` → `Routines` segment)
- Search bar + Group/Folder filter chips (`All`, `Ungrouped`, custom folders) + Show Archived toggle.
- Routine cards show: Name, description snippet, folder tag, weekday schedule pills (today highlighted), exercise count, and 1-tap **Start** CTA + overflow menu (`Edit`, `Duplicate`, `Archive`, `Delete`).
- Duplicating prompts or auto-names `<Name> (Copy)` and clones both the `Routine` and every `RoutineExercise` prescription independently!

### 2.6 Routine Builder (`RoutineBuilderScreen`)
- Single unified screen for creating and editing a routine:
  1. Routine Name, Description, Folder/Group (quick-select existing folders or type new), Scheduled Days (Mon–Sun pills).
  2. Ordered Exercises list: each card shows exercise name, **routine-specific prescription summary** (e.g. `4 sets · 8–10 reps · 60 kg · 90s rest`), Up/Down reorder buttons, **Configure** button, and Remove button.
  3. **+ Add Exercises Sheet**: multi-select from active Exercise Library with search + muscle/equipment filters + quick "Create New Exercise" shortcut.
  4. **Prescription Bottom Sheet** (edits ONLY this `RoutineExercise`):
     - Target Sets (`-` / `+`), `ExerciseKind`-aware target inputs (Weight in user unit, Reps / range, Time, Distance), RIR / range, Rest override, Routine Notes, and Per-Set Targets toggle.

### 2.7 Routine Detail (`RoutineDetailScreen`)
- At-a-glance layout: Routine name, description, folder, weekday chips, stats strip (workouts completed, avg duration, avg volume).
- Ordered exercise cards showing each exercise's exact target sets, rep/weight targets, RIR, and rest for THIS routine.
- Prominent sticky bottom **"Start Workout"** button (+ menu options: `Start with Warmup`, `Edit Routine`, `Duplicate`, `Archive`, `Delete`).

### 2.8 Active Workout (`ActiveWorkoutScreen`) — Core Gym Flow
1. **Launch**:
   - Creates `WorkoutSession` (`IN_PROGRESS`), loads routine exercises in order, generates planned `LoggedSet` rows.
   - Pre-populates values from previous completed working set for `(exerciseId, routineId, slotIndex)` -> fallback `(exerciseId, anySession, slotIndex)` -> fallback routine prescription targets.
   - Optional Warmup screen if `settings.warmupScreenEnabled` or triggered from menu; Warmup `startedAt` reset ensures warmup doesn't inflate lifting duration.
2. **Main View**:
   - **Compact Header**: Minimize (`<`), Title, live net duration timer (`24:15` + `PAUSED` tag when paused), Pause/Resume toggle, Overflow menu (`Add Exercise`, `Reorder Exercises`, `Swap Exercise`, `Exercise Notes`, `Session Notes`, `Discard`), `Finish` pill.
   - **Exercise Progress Strip**: `Exercise 2 / 5` + progress bar + Prev (`<`) / Next (`>`) + tappable list sheet.
   - **Exercise Hero**: Name, prescription target pill (`3 sets · 6–8 reps · RIR 1–2`), weight hint (`Per side`, `+20 kg bar`), Info & Notes buttons.
   - **Set Cards (Thumb-Friendly)**:
     - Dynamic inputs matching `ExerciseKind` in user's `kg`/`lb` unit.
     - Micro `Prev: 100 kg × 8` helper line.
     - Active next set has generous `-` / `+` stepper buttons for weight & reps so gloved/sweaty hands rarely need the soft keyboard!
     - Set status button: tap to complete (`completeSet` -> auto-starts Rest Timer if enabled!). Unilateral exercises support optional 2-tap half-set (`L` → `R`) when enabled. Tap completed set again to undo.
     - Tap `···` on any set to open **Set Details Sheet**: Set Type (`Warmup`, `Working`, `Dropset`, `Failure`), Side (`Both`, `Left`, `Right` when unilateral), RPE (1–10 chips), RIR (0–10 chips), Per-Set Rest Override (`s`), Set Note, Move Up/Down, Delete Set.
     - `+ Add Set` button directly below the set list.
   - **Bottom Action Deck**:
     - Giant primary CTA: `COMPLETE SET 2` (morphs automatically to `NEXT EXERCISE →` when all sets complete, or `FINISH WORKOUT` on the last exercise!).

### 2.9 Rest Timer (Docked Card + Background Service)
- Automatically triggered on set completion using cascade: `set.restOverrideSeconds -> routine/exercise defaultRestSeconds -> settings.defaultRestSeconds`.
- **Docked Rest Panel** (collapsible to slim floating pill so user can edit upcoming sets freely):
  - Large tabular countdown (`1:28`, switches to negative coral `-0:12` overtime when expired unless `autoCloseRest = true`).
  - Linear/arc progress bar.
  - One-tap controls: `-15s`, `Pause / Resume`, `+15s`, `Skip`.
- **Background & Lock-Screen Reliability**:
  - Backed by `RestTimerForegroundService` + DataStore timestamp (`targetEndsAtEpochMs`) + `AlarmManager` fallback.
  - Ongoing lock-screen notification uses native Android chronometer countdown + Pause/Skip actions; completion triggers high-priority alert notification + `ToneGenerator` chime + `VibrationEffect`.

### 2.10 Workout Completion & Summary (`WorkoutSummaryScreen`)
- Reached on Finish (warns cleanly only if 0 sets were completed, still allowing Finish or Discard).
- Displays Net Duration, Completed Exercises & Sets, Total Normalized Volume (omitted cleanly if purely time/distance), and **New Personal Records** achieved in this session!
- Includes an expandable **Optional Cooldown** recorder (built-in live timer + notes) and editable **Session Notes** right before saving/exiting via `"Done"`.

### 2.11 History & Historical Editing (`HistoryScreen`, `SessionDetailScreen`, `HistoryCompareScreen`)
- Browse, search (routine, exercise names, notes), filter by routine or calendar month/day.
- Session Detail displays complete breakdown, editable session/entry notes, and tap-to-edit historical sets (values, type, side, RPE, RIR, notes, delete set).
- **Repeat Workout**: clones structure and edited values into a fresh `IN_PROGRESS` session with all completion timestamps cleared.
- **Compare Two Sessions**: pick any two sessions to compare duration, volume, PRs, and exercise-by-exercise set counts side by side.

### 2.12 Progress, Statistics & Settings (`ProgressScreen`, `ExerciseProgressScreen`, `SettingsScreen`)
- **Progress**: Overview (workouts, streaks, monthly heatmap, recent PRs) | Exercises (searchable metric switcher + interactive Compose Canvas line chart with touch scrubbing) | Body (Bodyweight trend + 10-site Body Measurements with add/edit/delete & date picker).
- **Settings**: Theme (`System`/`Light`/`Dark`), Units (`kg`/`lb`), Default Barbell Weight, Rest Timer defaults & behavior, Sound / Vibration / Notification permissions, Stats normalization toggles, and Backup/Restore + **Import SetCounter PWA Backup (.json)**.

---

## 3. Critical Edge Cases & Safeguards
- **Crash / Force-Kill Recovery**: On cold start, `MainViewModel` checks for any `IN_PROGRESS` or `PAUSED` session in Room and presents a non-dismissible **Resume / Discard** dialog. Never discards automatically.
- **Deleting Referenced Exercises/Routines**: `SessionEntry` and `WorkoutSession` preserve full name/kind/normalization snapshots, so deleting an exercise or routine never corrupts or orphans historical workouts.
- **Mid-Workout Swap with Completed Sets**: Keeps completed sets under the original exercise entry and inserts the replacement exercise immediately after for the remaining work.
- **Offline Guarantee**: Zero network permissions required (`INTERNET` isn't even needed for core operation!). Every CRUD, workout, chart, and backup feature executes 100% locally.
