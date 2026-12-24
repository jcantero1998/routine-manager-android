# Routine Manager (Android) — Warm Monolith Design System

Canonical design system for the native Android app (`com.forge.workout`, user-facing name **Routine Manager**).

---

## 1. Design Philosophy: Warm Monolith (Editorial Minimalism)
Routine Manager is designed as a calm, distraction-free professional training tool rather than a cluttered dashboard. Content rests directly on a warm neutral canvas separated by crisp `0.5dp` hairline rules (`ForgeHairline`), with generous `20dp` horizontal gutters, clear typographic hierarchy, and **one clearly marked primary action per screen**.

### Core Principles
- **Borderless Surface Hierarchy**: Standard lists (`Home`, `Routines`, `Exercises`, `History`, passive workout sets) sit directly on `canvas` divided by `0.5dp` `ForgeHairline` rules. `ForgeSurface` and `ForgeHeroCard` are **borderless** (`borderColor = null`, `elevation = 0.dp`) and reserved strictly for focal zones (`Home` hero spotlight, `ActiveWorkoutMiniBar`, `Body` latest weigh-in, `Exercise` personal best, slim rest bar, and numeric input wells).
- **One Clear Default Accent**: **Vibrant Orange** (`#C2410C` Light / `#FB923C` Dark) is the default accent (`ThemeColor.VIBRANT`), signaling active workout execution, rest progress, active navigation, and today's scheduled indicator. Users can switch between 5 accent palettes (`Vibrant`, `Cobalt`, `Cyan`, `Violet`, `Rose`) in Settings or via SetCounter backup import.
- **High-Contrast Monochrome CTAs Outside Active Execution**: Everyday actions (`Start Workout`, `Save Routine`, `New Routine`, `New Exercise`) use solid Monochrome Ink (`#161615` / `#FAF9F7` in Light; `#F5F4F0` / `#0E0E0E` in Dark) so the theme accent stays reserved for live training actions (`Complete Set N`, active rest).
- **No Unnecessary Chips, Borders, or Duplicate Controls**: Metadata (`Chest, Triceps · Barbell`, `5 exercises · Mon, Thu`) sits as clean single-line typographic subtitles instead of pill boxes, and each action lives in a single predictable place.

---

## 2. Color Tokens (`Color.kt`)

### Light Theme — Warm Paper & Ink
| Token | Hex | Role |
|---|---|---|
| `canvas` / `background` | `#FAF9F7` | Warm stone paper canvas |
| `surfaceSubtle` | `#F1EFEA` | Borderless tonal wells, search pill, hero focal surface, rest bar |
| `surfaceSheet` | `#FFFFFF` | Bottom sheets, dialogs, elevated overlays |
| `inkPrimary` | `#161615` | Primary ink & monochrome CTA fill |
| `inkSecondary` | `#6E6C66` | Supporting labels, metadata subtitles |
| `inkMuted` | `#9C9991` | Hints, inactive navigation, quiet context |
| `hairline` | `#E6E3DC` | `0.5dp` structural dividers |
| `accent` | `#C2410C` | Vibrant Orange (default): active workout CTA, timer, charts, Today |
| `accentTint` | `#FFF1E6` | Soft orange fill for selected filters & active tags |
| `onAccentTint` | `#9A3412` | High-contrast orange text on `accentTint` |
| `destructive` | `#DC2626` | Delete / Discard ink |
| `destructiveTint` | `#FEE2E2` | Soft destructive surface |

### Dark Theme — Matte Charcoal & Chalk
| Token | Hex | Role |
|---|---|---|
| `canvas` / `background` | `#0E0E0E` | Deep matte charcoal canvas |
| `surfaceSubtle` | `#1A1A1A` | Borderless tonal wells, search pill, hero focal surface, rest bar |
| `surfaceSheet` | `#222222` | Bottom sheets, dialogs, elevated overlays |
| `inkPrimary` | `#F5F4F0` | Warm chalk ink & monochrome CTA fill |
| `inkSecondary` | `#93908A` | Supporting labels, metadata subtitles |
| `inkMuted` | `#63605B` | Hints, inactive navigation, quiet context |
| `hairline` | `#262626` | `0.5dp` structural dividers |
| `accent` | `#FB923C` | Vibrant Orange (default): active workout CTA, timer, charts, Today |
| `accentTint` | `#351D0E` | Deep burnt-orange fill for selected controls |
| `onAccentTint` | `#FDBA74` | High-contrast orange text on `accentTint` |
| `destructive` | `#F87171` | Delete / Discard ink |
| `destructiveTint` | `#3A1719` | Soft dark destructive surface |

> **Wear OS OLED Palette (`wear/.../ui/WearTheme.kt`)**: The companion watch app uses a pure `#000000` background with `#1A1A1A` surfaces, synchronized with all 5 `ThemeColor` accents (`VIBRANT` default) and a dedicated dark `onSuccess` (`#042419`) icon tint on `#34D399` success buttons for WCAG contrast.

---

## 3. Typography & Numeric Hierarchy (`Type.kt`)
All copy uses clean geometric SansSerif typography (`ForgeTypography`) paired with tabular lining figures (`fontFeatureSettings = "tnum"` in `ForgeNumericStyles`):
- **Screen Titles**: `32sp`, Bold, `-0.8sp` letter spacing (`Home`, `Routines`, `Exercises`, `Progress`).
- **Hero / Active Exercise Title**: `26sp`, Bold (`-0.5sp` letter spacing).
- **Editorial Eyebrows**: `11sp`, SemiBold uppercase tracked (`+0.8sp` letter spacing) in `inkMuted` or `accent`.
- **Focused Set Inputs**: `42sp`, Bold, tabular (`60` kg / `6` reps) rendered directly on `canvas` (adding a subtle `surfaceSubtle` + `1dp` `accent` focus outline only while editing).
- **Minimal Expandable Rest Timer**: `30sp` Bold tabular countdown (`2:29`) inside a collapsed-by-default `58dp` borderless `surfaceSubtle` bar; tapping expands `−15`, `Pause/Resume`, `+15`, and `Skip`.
- **Row Body & Meta**: `16sp` SemiBold titles (`inkPrimary`) with `12sp`–`14sp` single-line `inkSecondary` subtitles.

---

## 4. Spacing & Touch Ergonomics
- **Horizontal Page Gutter**: `20.dp` on root tabs and active workout content.
- **Vertical Row Density**: `14.dp`–`15.dp` vertical padding on hairline rows.
- **Primary Pill Buttons**: `54.dp`–`56.dp` height, `RoundedCornerShape(percent = 50)`, single-line `labelLarge` text.
- **Active Set Stepper Targets**: `48.dp × 48.dp` circular borderless `surfaceSubtle` `−` and `+` buttons flanking open-canvas `58.dp`-tall numeric entry.
- **Non-Blocking Expandable Rest Bar**: Collapsed by default (`58.dp` height) above the primary bottom CTA (`Complete Set N`) showing only `Rest`, `30sp` countdown, chevron, and an inset `3dp` rounded progress bar; tapping expands `−15`, `Pause/Resume`, `+15`, and `Skip` (and automatically adapts compactly while the soft keyboard is open).
