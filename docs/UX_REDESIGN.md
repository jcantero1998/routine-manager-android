# Routine Manager — Warm Monolith UX Blueprint

## 1. Streamlined 4-Destination Information Architecture
Routine Manager (`com.forge.workout`) uses a calm 4-destination bottom navigation bar without pill-capsule clutter behind icons:

1. **Home** — *"What should I do next?"*
   - Clean editorial header: date eyebrow + `Home` title (`32sp`) with monochrome top-right icons for **AI Assistant**, **Timers**, and **Settings**.
   - **7-Day Weekly Strip** (`L M X J V S D` / `M T W T F S S`) directly on the canvas showing trained days and today at a glance (replacing streak counters).
   - **Single Borderless Hero Spotlight** (`ForgeHeroCard` on `surfaceSubtle`):
     - If a session is active/paused → `Continue Workout` with live duration & set count.
     - Otherwise → Today's scheduled routine or smart split-rotation suggestion (`TODAY`, `UP NEXT`, or `DONE TODAY`), target muscles + exercises + total sets, when you last trained it, and a single monochrome **`Start Workout`** button.
     - If empty → Onboarding spotlight with **`Load Starter Pack`**, **`Create routine`**, **`Free workout`**, and the guided setup wizard link.
   - **Hairline Rows** (zero stat tile grids or bordered cards):
     - `Start free workout` hairline row.
     - **Last Workout** hairline row (relative day `Today` / `Yesterday` / `N days ago`, human duration `48 min`, sets, volume).
     - **Routines** (up to 4 hairline rows with muscles/volume summary, subtle `Today` label, circular Play trigger, and `All` link).

2. **Routines** — Fast-scanning hairline routine list & unified builder
   - Root header: `32sp` `"Routines"` + `⋮` overflow menu + monochrome `+` button.
   - Borderless search pill (`Search routines...`) + horizontal filter strip shown only when folders or archived routines exist.
   - Hairline list rows: Routine name, subtle Cobalt `Today` label when scheduled today, single-line `"N exercises · Mon, Thu"` subtitle, subtle circular `Play` button, and `⋮` contextual menu.
   - **Routine Detail**: Open header + numbered hairline exercises tapping directly into the **Routine Prescription Sheet** + sticky monochrome **`Start Workout`**.

3. **Exercises** — Editorial catalog with Filter Sheet & progressive disclosure
   - Root header: `32sp` `"Exercises"` + `⋮` menu + monochrome `+` button.
   - Borderless search pill + tonal filter trigger opening the **Sort & Filter** bottom sheet.
   - Hairline rows showing Exercise Name, `"Muscle · Equipment"` subtitle, and muted right-aligned best mark (no pill badges).

4. **Progress** — Calm `History | Trends | Body` workspace
   - **History**: Borderless search + Compare/Calendar controls and hairline session rows opening **Session Detail** with tap-to-edit historical sets and **`Repeat Workout`**.
   - **Trends**: 3-column hairline summary (`Workouts | Streak | Best Streak`), monthly Cobalt heatmap, 30-day Muscle Focus, Recent PRs, and clickable **Exercise Progress** charts.
   - **Body**: Latest weigh-in spotlight + chart + hairline weigh-in & 10-site body measurement logs.

---

## 2. The Active Workout Experience (Core Focus Mode)
Full-screen distraction-free execution mode (bottom nav hidden) built around **zero borders**, **zero duplicated actions**, and **clear typographic hierarchy**:

- **Minimal Top Chrome**:
  - `⌄` minimize · centered live net clock (`00:14`) · quiet `"Finalizar"` / `"Finish"` text action · single `⋮` unified menu combining exercise actions (`Exercises`, `Technique & info`, `Exercise notes`, `Swap exercise`, `Remove exercise`) and session actions (`Pause/Resume`, `Start rest`, `Add exercise`, `Session notes`, `Warmup timer`, `Hands-free mode`, `How it works`, `Discard workout`).
  - Slim `3.dp` Cobalt segmented progress bar (1 segment per exercise, tappable to open the exercise list/reorder sheet).
- **Clean 2-Line Exercise Header & Horizontal Swipe**:
  - Bold `26sp` Exercise Name and a single target line (`4 sets · 6–8 reps · 60 kg · RIR 2`) directly on `canvas`; swipe left/right between exercises or open `WorkoutExercisesSheet` via the progress strip / `⋮`.
- **Horizontal Set Selector Strip + Open-Canvas Active Work Zone (`FocusedSetZone`)**:
  - Single horizontal pill strip `(✓ 1)  (✓ 2)  [ 3 ]  ( 4 )  (+)` replaces stacked vertical set rows, keeping one station on screen at a time and letting you tap any set pill to view/edit or `(+)` to add a set.
  - Open-canvas `42sp` bold tabular editable inputs directly on `canvas` flanked by `48.dp` circular `−` / `+` steppers, followed by one quiet centered utility line (`Last time 60 kg × 6` · RPE/RIR · `Plates` · `RPE · Notes`).
  - No duplicate `···` menus or repeated checkmark buttons inside the active zone; completed sets show a quiet inline `Set completed · Undo` control when revisited.
- **First-Run Tip & Guide (`WorkoutGuide.kt`)**:
  - Compact non-blocking tip banner (`Adjust weight & reps, then tap Complete below · Full guide →`) shown on first use and auto-dismissed upon completing the first set; full 4-step `WorkoutGuideSheet` remains accessible from the `⋮` menu.
- **Minimal Expandable Rest Bar + Single Sticky Primary CTA + Auto-Advance**:
  - Always displays the single `56.dp` Cobalt pill CTA at the bottom (**`Complete Set N`**, morphing to **`Next: <Exercise>`** or **`Finish Workout`**).
  - When completing the last set of an exercise, the screen **automatically advances to the next uncompleted exercise** while the rest timer runs so you immediately see the next station's exercise, target weight/reps, and `Plates` calculator.
  - When resting, a clean collapsed-by-default borderless bar (`58.dp`) docks directly **above** the bottom CTA showing ONLY `Rest` label, `30sp` countdown, chevron, and an inset `3dp` rounded progress bar; tapping expands `−15`, `Pause/Resume`, `+15`, and `Skip`.

---

## 3. Preserved Domain & Reliability Guarantees
- Room v5 schema, DataStore persistence, background `RestTimerForegroundService` + `AlarmManager` alerts, pause-excluding elapsed time, crash/`force-stop` recovery, truthful exercise swaps, unilateral 2-tap & per-side sets, bilingual ES/EN localization, Supabase sync, coaching portal, and AI assistant remain 100% intact.
