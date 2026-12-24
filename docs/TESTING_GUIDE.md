# Routine Manager — Hands-On Testing Guide

Welcome! **Routine Manager** (`applicationId`: `com.routinemanager.app`, debug: `com.routinemanager.app.debug`, Kotlin `namespace`: `com.forge.workout`) is a native Android strength-training application (with Wear OS companion `:wear` and shared `:wear-protocol`) built with Kotlin and Jetpack Compose in this standalone repository, designed around the **Warm Monolith** editorial minimalism design system (Light: *Warm Paper & Ink*, Dark: *Matte Charcoal & Chalk*, Default Accent: *Vibrant Orange* / `ThemeColor.VIBRANT`).

This guide walks you through launching Routine Manager on the Android emulator, installing it on a physical Android phone, and testing every implemented feature yourself.

---

## 1. Launching Forge in the Android Emulator

### Option A — Quick Launch from PowerShell (Recommended)

1. Open PowerShell and start the configured Android Virtual Device (`Pixel_8_Pro_API_34`) if it is not already running:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd Pixel_8_Pro_API_34 -no-boot-anim
   ```

   Wait ~15–30 seconds until the emulator finishes booting.

2. In a second PowerShell window, build and install Forge onto the emulator and open it:

   > **Important:** Set `JAVA_HOME` to Android Studio's bundled JDK before running Gradle.

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
   $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

   Set-Location "C:\routine-manager-android"
   .\gradlew.bat :app:installDebug --console=plain
   & $adb shell am start -n com.routinemanager.app.debug/com.forge.workout.MainActivity
   ```

### Option B — Using Android Studio (GUI)

1. Open **Android Studio**.
2. Click **Open** and choose the repository root (`C:\routine-manager-android`).
3. Wait for Gradle Sync to finish.
4. Select `Pixel_8_Pro_API_34` in the top device dropdown and press **Run (`▶`)**.

---

## 2. Installing the Debug APK on Your Physical Android Phone

The ready-to-install debug APK is located at:

```text
app\build\outputs\apk\debug\app-debug.apk
```

*Requires Android 8.0 (API 26) or newer.*

### Method A — Transfer and Install Directly on the Phone

1. Copy `app-debug.apk` from `app\build\outputs\apk\debug\app-debug.apk` to your phone's `Downloads` folder (via USB File Transfer or cloud/drive).
2. Open **Files** on your phone, navigate to `Downloads`, and tap `app-debug.apk`.
3. If Android asks for permission to install apps from that source, enable **Allow from this source** and go back.
4. Tap **Install**, then **Open**.

*(Note: Google Play Protect may warn about an unsigned/debug build signed with the local debug keystore; choose **More details → Install anyway** if prompted.)*

### Method B — Install via USB Cable (`adb`)

1. Enable **Developer options → USB debugging** on your phone and connect via USB.
2. Run:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "app\build\outputs\apk\debug\app-debug.apk"
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell am start -n com.routinemanager.app.debug/com.forge.workout.MainActivity
   ```

---

## 3. Navigation Overview & First Launch

When you launch Forge with an empty database, the **Home** screen displays a single onboarding spotlight:
- **Load Starter Pack** — loads 18 foundational exercises and 2 ready-to-run routines (*Upper Body Strength* and *Lower Body & Core*).
- **Create routine** — build a routine from scratch.
- **Empty workout** — launch an unscripted session immediately.

Forge uses 4 primary bottom navigation tabs (hidden inside full-screen editors and during active workouts):
1. **Home** — answers *"What should I do next?"* with a 7-day weekly consistency strip (`M T W T F S S`), a single borderless focal hero (**Continue Workout** when active, or **Start Workout** for today's / next split-rotation routine with target muscles, total sets, and last-trained recency), active **Training Block** week spotlight when running, hairline **Start free workout**, human-time **Last Workout** row (`Today` / `Yesterday` / `N days ago`), hairline routine quick-starts, plus **AI Assistant**, **Timers**, and **Settings** icons in the top-right header.
2. **Routines** — hairline-separated routine list showing schedule days (`Mon, Thu`), `Today` indicator, subtle Play button, `⋮` actions (plus header `⋮` menu for **Browse Templates**, **Smart Generator**, **Training Blocks (Mesocycles)**, **Import Shared Routine**, and **Reorder Routines**), borderless search pill, and split group / archived chips.
3. **Exercises** — editorial exercise browser with **Search exercises...**, a **Sort & Filter** bottom sheet (type, muscle groups, equipment, archived toggle), `⋮` starter library picker, and muted inline best metrics.
4. **Progress** — top segmented switcher uniting:
   - **History** (completed workouts, `Search log...`, collapsible Cobalt calendar filter, routine chips, `+` **Log past workout** button, and 2-session **Compare** mode),
   - **Trends** (workouts/streak summary strip, monthly Cobalt consistency calendar with multi-session day picker, 30-day **Muscle Focus** bars, Recent Personal Records, and clickable **Trained Exercises**), and
   - **Body** (**Latest Weigh-in** hero + **Log Weight**, bodyweight curve, weigh-in history with session-to-session delta, and 10-site **Body Measurements**).

---

## 4. Feature-by-Feature Testing Checklist

### A. Exercise Management (**Exercises**)
1. Open **Exercises**.
2. Type in **Search exercises...**, or tap the filter icon (`Tune`) to open the **Sort & Filter** sheet and filter by exercise type, muscle group, equipment, archived status, and sort order.
3. Tap **`+`** to create a custom exercise:
   - Choose **Exercise Type** (14 `ExerciseKind` options including `Wt + Reps`, `Wt + Time`, `Hybrid`, `Time`, `Distance`, `BW + Reps`, `BW + Time`, `Assisted`, `Tabata`, `EMOM`, `AMRAP`, `Isometric Hold`, `Rest-Pause`, `Tempo`) and observe how only relevant target fields appear.
   - Expand **Advanced Options** (collapsed by default) to configure unilateral tracking, per-side vs total weight, barbell inclusion / custom bar weight, RIR, per-set targets, alternative exercises, notes, and photos.
   - Tap **Create Exercise** (or **Save Changes** when editing).
4. Tap any exercise to view **Exercise Detail**, use the pencil icon to edit, or `⋮` to archive/delete.
5. *Historical safety check:* Even if an exercise is archived or deleted after a session, completed workouts in **Progress → History** keep all snapshotted exercise names and sets intact.

### B. Routine Builder & Exercise Reuse (**Routines**)
1. Open **Routines** and tap **`+`** (or open a routine and tap the pencil icon).
2. Add `"Barbell Bench Press"` (or any exercise) to two separate routines.
3. Tap any exercise directly inside **Routine Detail** or **Edit Routine** to open its prescription sheet: customize sets, reps/range, weight, RIR, rest duration, or toggle **Customize Each Set** for pyramid/wave targets, then tap **Save Prescription**.
4. Pick single-letter **Scheduled Days** (`M T W T F S S`), assign a **Split Group**, reorder with ↑ / ↓ arrows, or **Duplicate** from Routine Detail `⋮`.
5. *Independence check:* Modifying prescription targets in Routine 1 never changes Routine 2 or the exercise's library defaults.

### C. Executing an Active Workout (Core Priority Flow)
1. Tap **Start Workout** from **Home**, **Routines**, or **Routine Detail**.
2. On the distraction-free **Active Workout** screen, verify:
   - The single-line top bar shows minimize (`⌄`), elapsed net clock, quiet **Finish**, a single unified `⋮` menu, and a segmented Cobalt exercise progress strip.
   - A horizontal set selector strip (`✓ 1`, `2`, `3`, `4`, `+`) switches between sets cleanly while keeping open-canvas `42sp` numeric inputs (`−` / `+` steppers) focused on one set at a time.
   - Tap the single bottom CTA **`Complete Set 1`** to log a set immediately (completing the final set of an exercise automatically advances to the next exercise so you can prepare while resting); tap any completed set pill to reopen and **Undo** if needed.
   - For unilateral exercises with **Two-Side Unilateral Logging** enabled in Settings, the CTA walks through **`Complete 1st Side · Set N`** → **`Complete 2nd Side · Set N`**.
   - On first run, a compact tip banner explains the flow and auto-dismisses on the first completed set; the 4-step **How it works** guide remains in `⋮`.
3. Tap **`RPE · Notes`** (`Set options`) under the numeric inputs to change **Set Type** (`Warm-up`, `Working`, `Dropset`, `Failure`), tap **RPE** / **RIR** pills, enter a **Rest Duration Override**, add **Set Notes**, move the set, or delete it.
4. Tap the top segmented progress strip (or **`⋮ → Exercises`**) or swipe horizontally to switch exercises; tap **Plates** under the inputs on barbell exercises to compute plate stacks per side; use the unified `⋮` menu for **Technique & info**, **Exercise notes**, **Swap exercise**, **Remove**, **Pause/Resume**, **Start rest**, **Add exercise**, edit **Session notes**, open **Warm-up timer**, start **Hands-free mode**, open **How it works**, or **Discard workout**.
5. When finished, tap **Finish** (top bar) or **`Finish Workout`** (primary pill CTA) → review **Workout Complete** (duration, sets, volume, PRs, optional cooldown & notes) → tap **Save Workout**.

### D. Automatic Rest Timer, Timers Hub & Background Alerts
1. Complete any set while **Auto-start Rest Timer** is enabled in **Settings**.
2. Observe rest duration resolution priority: **Set Rest Override** → **Exercise / Routine Rest** → **Global Default Rest**.
3. Verify the collapsed-by-default rest bar docked above the bottom CTA shows only the `3dp` progress line, `Rest`, `30sp` countdown, and chevron, and tapping it expands `−15`, **Pause** / **Resume**, `+15`, and **Skip** while keeping the next set editable above (or start a manual rest from `⋮`).
4. Lock the screen or background Forge while a short rest countdown runs (grant notification permission on Android 13+ when prompted) and verify the ongoing notification and finish chime/vibration work reliably off-screen.
5. Open the **Timers** clock icon (top right of **Home**) to test the standalone **Stopwatch** (laps with split + total time, optional prep countdown & interval cues), **Countdown** (customizable preset chips, `±15s`, ring progress), and **Tabata** (Work/Rest/Rounds + TTS voice cues), with Keep Screen On while active.

### E. Crash / Process Termination Recovery
1. Start a workout and log 1–2 sets.
2. Force-close Forge completely (`adb shell am force-stop com.routinemanager.app.debug` or swipe away from Android Recents).
3. Relaunch Forge and confirm **Unfinished Workout Found** appears with **Resume Workout** and **Discard**, restoring all logged weights, reps, and elapsed time cleanly.

### F. Templates, Smart Routine Generator, Mesocycles & `#share=` (**Routines**)
1. From **Routines → `⋮`**, test:
   - **Browse Templates** — preview any of the 5 curated splits (`Full Body 3-Day`, `Strength 5×5 Foundation`, `Upper / Lower 4-Day`, `Arnold Split 5-Day`, `Push / Pull / Legs 6-Day`), inspect reused vs new exercises, and tap **Add Program**.
   - **Smart Generator** — complete the 6-step wizard (environment/style, level/days, goal/duration, equipment, focus muscles & joint safety/age), preview the generated split, optionally toggle auto-creating a 4-week Training Block, and save.
   - **Training Blocks (Mesocycles)** — create a multi-week block (`None`, `Weekly %`, or `Weekly Weight`), configure deload weeks, edit week overrides, start today's workout with suggested weights without overwriting templates, and verify Home's **ACTIVE BLOCK** spotlight & Adherence tracking.
   - **Share / Import `#share=` links** — open **Routine Detail → `⋮` → Share Routine Link** to generate a SetCounter-compatible `https://setcounter.app/#share=...` URL, and test importing via **Routines → `⋮` → Import Shared Routine**.

### G. History, Past Logs, Comparing, Progress & Body Metrics (**Progress**)
1. **History segment**: test **`Search log...`**, toggle the Cobalt calendar heatmap filter, tap **`+` (`Log past workout`)** (also accessible inside **Routine Detail**) to backfill a historical session with date/time/duration and exercises, filter by routine chips, toggle Compare mode (select 2 workouts → **Compare**), and open any workout into **Session Detail** to view Cobalt **PR** badges, warmup/cooldown notes, edit info/sets/entries, or tap **Repeat Workout** (with **Replace & Start** confirmation if an active workout is running).
2. **Trends segment**: verify total workouts, streaks, monthly heatmap navigation (multi-session day picker when >1 workout exists on one day), 30-day **Muscle Focus** bars, Recent Personal Records, and tap any exercise row (e.g., **Barbell Bench Press**) to view **Exercise Progress** (All-Time Best focal surface, metric chips, `1M/3M/6M/All` date filters, session-to-session delta, interactive scrubbable Cobalt curve with PR dots, and hairline session log).
3. **Body segment**: test **Log Weight** (with weigh-in delta) and **Body Measurements → Log** (`Neck`, `Chest`, `Waist`, `Hips`, arms, thighs, calves), including delete confirmation dialogs.

### H. Offline Operation, Backups, Exports & Maintenance
1. Enable **Airplane Mode** (`adb shell cmd connectivity airplane-mode enable` — remember to turn it back off afterward) and confirm exercise/routine CRUD, templates, generator, mesocycles, and full workout logging persist locally in Room (`version = 7`) + DataStore with zero network reliance.
2. In **Settings → Data & Backup**, test:
   - **Export Forge Backup**, **Restore Forge Backup** (`Merge Missing` vs `Replace All`), and **Import SetCounter Backup (.json)** (imports exercises, routines, mesocycles, completed history including tombstoned item snapshots, body metrics, and v2 settings; note that SetCounter `.json` files exclude IndexedDB exercise photos, and personal backup imports require your manual confirmation),
   - **Export Sessions CSV** (`.csv`), **Export Routines Report** (`.txt`), and **Export Schedule Calendar** (`.ics`, guarded cleanly when no active scheduled routines exist),
   - **Clean Up Unused Photos** and two-step **Reset All Local Data**.

### I. Home-Screen Widget & Wear OS Companion
1. Add the **Routine Manager** home-screen widget and verify idle routine switching, **Start Workout**, **Free Workout**, live active workout chronometer, set completion, exercise switching, and manual rest (buttons dispatch via non-exported `ActiveWorkoutWidgetActionReceiver`).
2. Pair a Wear OS emulator/watch with `:wear` installed (`:wear:installDebug`), start an active workout on the phone, and test **Show on watch**, set completion (including unilateral 1st/2nd side), quick weight/rep adjust via rotary crown, outline navigation, rest overtime alerts (including watch in vibrate mode), and Ongoing Activity chip timer.

---

## 5. Automated Verification Scope & Commands

Run the complete local verification suite across all 3 modules:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
Set-Location "C:\routine-manager-android"
.\gradlew.bat verifyAll --console=plain
# With an emulator/device connected:
.\gradlew.bat connectedDebugAndroidTest --console=plain
```

- **JVM Unit Tests (`testAll` — 41 suites across `:app`, `:wear`, `:wear-protocol`)**:
  - `:app` (**37 suites**): domain engines, export/share/backup, `LocalizationTest` (EN/ES XML key parity across `:app` and `:wear`), `PolishParityTest`, sync/auth, coaching, AI assistant, `ActiveWorkoutActionControllerTest`, `WearWorkoutCommandProcessorTest`, `WearWorkoutSnapshotMapperTest`, `LockScreenWorkoutNotificationTest`, `ExerciseCatalogTest`, `ExerciseAiAutofillTest`, `LegacyMigrationTest`.
  - `:wear` (**3 suites**): `WearFormattersTest`, `WearClockAnchorTest`, `WearStringsTest`.
  - `:wear-protocol` (**1 suite**): `WearProtocolCodecTest`.
- **Android Instrumented Tests (`app/src/androidTest/`)**: 9 test suites (`DatabaseMigrationTest`, `ForgeAcceptanceScenariosTest`, `ForgeRealWorldQaTest`, `AccountSyncUiTest`, `AssistantUiTest`, `CoachingUiTest`, `LocalizationUiTest`, `PolishParityUiTest`, `VisualAuditCaptureTest`).
- **Cloud & AI Capabilities**: Multi-device Supabase sync (`8` PWA JSONB tables), Trainer/Client Coaching portal, and Gemini AI Assistant are implemented and documented in [BACKEND_INTEGRATION.md](./BACKEND_INTEGRATION.md).
- **Android 13+ Notifications**: Background rest alerts require granting `POST_NOTIFICATIONS` permission when requested by Android or under System App Info → Notifications.
