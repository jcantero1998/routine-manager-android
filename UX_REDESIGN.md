# Forge UX Redesign Blueprint

## 1. Redesigned Information Architecture
Replaced the old `Today | Library (Routines / Exercises) | History | Progress` split (which hid Routines and Exercises behind a nested segmented tab bar just like SetCounter's old hierarchy) with a direct 4-destination architecture aligned with how lifters think:

1. **Home** — *"What should I do next?"*
   - Top-right subtle **Settings** icon (keeps configuration accessible without cluttering bottom tabs).
   - **Single Hero Spotlight**:
     - If a session is active/paused → `Continue Workout` with live clock & set count.
     - Otherwise → Today's scheduled routine (marked `"TODAY"`) or next available routine (`"UP NEXT"`) with direct **`Start Workout`**.
     - If empty → Onboarding prompt with **`Load Starter Pack`**, **`Create routine`**, or **`Empty workout`**.
   - **Quick Actions & Compact Lists** (all borderless hairline rows — zero weekly grids or stat dashboards):
     - `Start empty workout` quick row.
     - **Routines** (up to 4 active routines with 1-tap play trigger + `"All"` link to Routines tab).
     - **Recent** (1 concise hairline row for the latest completed workout opening Session Detail).

2. **Routines** — Fast-scanning routine list & friction-free builder
   - Root header: `32sp` `"Routines"` + clean `+` icon button top-right (no floating overlay FAB covering list items).
   - Borderless search pill (`Search routines...`), plus a quiet horizontal folder/archived strip displayed **only when folders or archived routines exist**.
   - Hairline list rows: Routine name + subtle Cobalt `"Today"` badge when scheduled today + single-line `"N exercises · Mon, Thu"` subtitle + circular `Start` icon button + `⋮` contextual menu (Duplicate, Edit, Archive, Delete).
   - **Routine Detail**: Clean open header (`title`, optional description, quiet 1-line `"N exercises · last volume"` summary — no stat cards!), numbered hairline exercises (`01`, `02`, ...) that open the **Routine Prescription Sheet directly on tap** (eliminating an extra screen hop!) with a link inside to view full Exercise Details, and a sticky full-pill **`Start Workout`**.
   - **Routine Editor**: Clean borderless form sections with hairline dividers, single-row 7-circle `M T W T F S S` day picker (fits cleanly on 360dp widths without horizontal scrolling/clipping), reorderable hairline exercise rows, and sticky **`Save Routine`**.

3. **Exercises** — Editorial catalog with Filter Sheet & progressive disclosure
   - Root header: `32sp` `"Exercises"` + `+` icon button top-right.
   - Borderless search pill + compact tonal **`Filter`** pill opening a unified **Filter & Sort Bottom Sheet** (Sort Order, Exercise Type, Muscle Group, Equipment, Show Archived) — freeing vertical screen space from permanent chip bars.
   - Hairline rows showing Exercise Name, quiet `"Chest, Triceps · Barbell"` subtitle, and muted personal best (`"104.5 kg"`) — zero colored category pills.
   - **Exercise Detail**: Open typographic header + optional photos + single subtle Personal Best block linking to progression charts + hairline configuration & usage rows.
   - **Exercise Editor**: Borderless form adapting strictly to selected `ExerciseKind`, collapsing optional bar/per-side/unilateral/alternatives/photos under **`Advanced options`** (`progressive disclosure`).

4. **Progress** — Calm `History | Trends | Body` workspace
   - **History**: Search pill + subtle `Compare` & `Calendar` icons, optional routine filter strip, hairline session rows showing routine name, concise date/duration/sets/volume metadata, and quiet Cobalt `PR` indicator. Opens borderless **Session Detail** with tap-to-edit historical sets and **`Repeat Workout`**.
   - **Trends**: Minimalist 3-number hairline summary (`Workouts | Streak | Best Streak`), compact monthly calendar using restrained Cobalt tonal heat cells, and clean hairline trained-exercise rows linking to single-series Cobalt **Exercise Progress Charts**.
   - **Body**: Hero latest weigh-in readout + delta + minimalist weight chart + hairline weigh-in logs and 10-site body measurement logs.

---

## 2. The Active Workout Experience (Core Focus Mode)
Full-screen distraction-free workout mode (bottom nav completely hidden):
- **Calm Chrome**: Minimize chevron (`v`), tappable live net timer (`00:00`, tap pauses/resumes workout), overflow menu (`Add Exercise`, `Exercises & Reorder`, `Swap Current Exercise`, `Session Notes`, `Warm-up Timer`, `Discard Workout`), and crisp **`Finish`** button. Subtle `2dp` Cobalt progress hairline across the top stage.
- **Exercise Navigation Stage**: `<` previous · tappable `EXERCISE 1 OF 5` (opens quick exercise switcher/reorder sheet) · `>` next; bold `26sp` Exercise Name with inline `Info`, `Notes`, and `Swap` icon buttons; single quiet target line (`4 sets · 6–8 reps · 60 kg · RIR 2`).
- **Streamlined Set List + Single Focused Well**:
  - **Passive sets** (already completed or upcoming) render as compact, unmistakable hairline rows (`1  82.5 kg × 8  ✓`), freeing screen height and reducing cognitive load. Tapping a row expands it for editing; tapping its trailing check circle toggles completion immediately.
  - **Active/Focused set** sits inside a clean borderless tonal well (`ForgeSurface`) displaying `Set N`, `Prev ...`, `...` (`Set Options` sheet for Warm-up/Dropset/Failure, RPE, RIR, Rest Override, Notes, Reorder/Delete), and oversized `28sp` bold tabular editable values (`KG` / `REPS` or `TIME` / `DIST` by type) flanked by `44dp` `-` / `+` steppers.
  - Only **completed** sets that beat historical bests display a subtle Cobalt `PR` mark.
- **Docked Cobalt Rest Bar + Sticky Primary Action**:
  - Completing a set starts the timestamp-accurate rest timer automatically (3-tier resolution: set override → exercise/routine default → global default), sliding up a calm Cobalt-accented countdown dock (`2:30` in `48sp` tabular type, `-15s`, `Pause/Resume`, `+15s`, `Skip`, or `v` collapse pill).
  - Below it sits one unmistakable `54dp` full-pill **`Complete Set N`** CTA (or `Complete Left`/`Right` for two-tap unilateral, `Next Exercise`, or `Finish Workout`).

---

## 3. Preserved Domain & Reliability Guarantees
- Zero database schema changes (`ForgeDatabase` v1 untouched).
- Zero removals of existing functional capabilities (including unilateral 2-tap sets, bar/per-side/bodyweight normalization, mid-workout truthful exercise swap, pause-excluding elapsed timing, crash/`force-stop` recovery dialog, Warm-up/Cooldown tracking, history comparison, SetCounter PWA `.json` import, and 100% offline Room + DataStore persistence).
