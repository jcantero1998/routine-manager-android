# Forge Design System — Warm Monolith

## 1. Diagnosis of the Previous Design (Why It Resembled SetCounter)
Inspecting side-by-side screenshots of the original SetCounter Angular PWA (`dashboard`, `routines`, `exercises`, `history`) against the first version of Forge exposed five structural habits that made Forge feel like a skin of SetCounter rather than an original native mobile product:

1. **Ubiquitous 1dp Outlined Card Stacks**: Nearly every row, header summary, search input, and set item lived inside a bordered rectangle (`BorderStroke(1.dp, border)` on a `#13171D` / `#FFFFFF` card), directly mirroring SetCounter's dark slate bordered card list aesthetic.
2. **Cold Slate Palette & Competing Saturated Accents**: Using `#0B0D10`/`#13171D` dark-slate cards with simultaneous electric lime, teal, and amber badges repeated the high-density "dashboard" look of the PWA instead of creating calm focus.
3. **Dashboard-Heavy Home & Routine Detail Screens**: Displaying a `This Week` 7-circle streak tracker on Home and 3 side-by-side stat cards (`Workouts | Avg Time | Avg Volume`) on Routine Detail copied SetCounter's exact structural cadence.
4. **Permanent Filter & Chip Noise**: Routine lists, Exercise lists, and History all placed outlined chip rails permanently above item cards, shrinking the actual training content and creating visual clutter.
5. **Stacked Boxed Sets in Active Workout**: Putting every working set inside nested bordered boxes inside a bordered card crowded the active screen and diluted focus from the current set.

---

## 2. Design Philosophy: Warm Monolith (Editorial Minimalism)
Forge adopts a tactile, distraction-free, editorial native Android aesthetic built around calm typography, hairline rhythm, generous spacing (`20dp` horizontal margins), and a single purposeful accent color.

### Core Principles
- **Borderless Surface Hierarchy**: Content rests directly on the canvas divided by crisp `0.5dp` hairline rules (`ForgeHairline`). Filled tonal surfaces (`ForgeSurface`, `20dp`–`24dp` radius, zero border) are reserved strictly for the **one** primary spotlight (Home hero, Focused Active Set well, Body latest weigh-in, Exercise Personal Best).
- **One Clear Accent**: **Kinetic Cobalt** (`#2563EB` Light / `#60A5FA` Dark) signals action and live state exclusively — active workout completion CTA, active rest countdown, active navigation item, scheduled-today indicator, and progression chart series.
- **High-Contrast Monochrome CTAs**: Everyday confirmation buttons (`Start Workout`, `Save Routine`, `Save Workout`) use a solid Monochrome Ink pill (`#161615` / white text in Light; `#F5F4F0` / `#0E0E0E` text in Dark) so Cobalt retains visual punch for live workout actions.
- **No Unnecessary Chips or Outlines**: Exercise metadata (`Chest, Triceps · Barbell`), routine details (`5 exercises · Mon, Thu`), and history metrics sit as clean single-line typographic subtitles instead of pill boxes.

---

## 3. Color Tokens

### Light Theme — Warm Paper & Ink
| Token | Hex | Role |
|---|---|---|
| `canvas` / `background` | `#FAF9F7` | Warm stone paper canvas |
| `surfaceSubtle` | `#F1EFEA` | Borderless tonal wells, search bars, focused active set |
| `surfaceSheet` | `#FFFFFF` | Bottom sheets, dialogs, elevated overlays |
| `inkPrimary` | `#161615` | Primary ink & primary pill button fill |
| `inkSecondary` | `#6E6C66` | Supporting labels, metadata subtitles |
| `inkMuted` | `#9C9991` | Hints, inactive navigation, minor separators |
| `hairline` | `#E6E3DC` | `0.5dp` structural dividers |
| `accent` | `#2563EB` | Kinetic Cobalt: workout actions, timer, charts, Today |
| `accentTint` | `#EAF1FF` | Soft cobalt fill for selected filters & tags |
| `destructive` | `#DC2626` | Delete / Discard ink |
| `destructiveTint` | `#FEE2E2` | Soft destructive surface |

### Dark Theme — Matte Charcoal & Chalk
| Token | Hex | Role |
|---|---|---|
| `canvas` / `background` | `#0E0E0E` | Deep matte charcoal canvas |
| `surfaceSubtle` | `#1A1A1A` | Borderless tonal wells, search bars, focused active set |
| `surfaceSheet` | `#222222` | Bottom sheets, dialogs, elevated overlays |
| `inkPrimary` | `#F5F4F0` | Warm chalk ink & primary pill button fill |
| `inkSecondary` | `#93908A` | Supporting labels, metadata subtitles |
| `inkMuted` | `#63605B` | Hints, inactive navigation, minor separators |
| `hairline` | `#262626` | `0.5dp` structural dividers |
| `accent` | `#60A5FA` | Luminous Cobalt: workout actions, timer, charts, Today |
| `accentTint` | `#162338` | Deep midnight-cobalt fill for selected controls |
| `destructive` | `#F87171` | Delete / Discard ink |
| `destructiveTint` | `#3A1719` | Soft dark destructive surface |

---

## 4. Typography & Numeric Hierarchy
All copy uses clean geometric SansSerif typography (`ForgeTypography`) paired with tabular lining figures (`fontFeatureSettings = "tnum"` in `ForgeNumericStyles`):
- **Screen Titles**: `32sp`, Bold, `-0.8sp` letter spacing (`Home`, `Routines`, `Exercises`, `Progress`) — no crowded top app bars on root tabs.
- **Hero / Active Exercise Title**: `24sp`–`26sp`, Bold (`-0.4sp` letter spacing).
- **Editorial Section Eyebrows**: `11sp`, SemiBold uppercase tracked (`+0.8sp` letter spacing) in `inkMuted` or `accent`.
- **Countdown Hero**: `48sp`, Bold, tabular (`2:24`).
- **Focused Set Inputs**: `28sp`, Bold, tabular (`82.5` kg / `8` reps) directly inside clean borderless tonal wells.
- **Row Body & Meta**: `16sp` Medium titles (`inkPrimary`) with `14sp` single-line `inkSecondary` subtitles.

---

## 5. Motion, Spacing & Touch Ergonomics
- **Horizontal Page Gutter**: `20.dp` on all content and edge-aligned `0.5dp` hairlines.
- **Vertical Row Density**: `16.dp`–`18.dp` vertical padding on hairline rows (minimum `56.dp` row height) for effortless one-handed thumb tapping.
- **Primary Pill Buttons**: `54.dp` height, `RoundedCornerShape(percent = 50)`, single-line `labelLarge` text (`maxLines = 1`).
- **Active Set Stepper Targets**: `44.dp × 44.dp` circular/squircle tonal `-` and `+` buttons flanking centered numeric entry.
- **Rest Timer Dock**: Persistent borderless elevated dock directly above the workout CTA with a full-width `3dp` top Cobalt progress indicator and guaranteed single-line `-15s`, `Pause/Resume`, `+15s`, `Skip` buttons down to `360dp` narrow phones.
