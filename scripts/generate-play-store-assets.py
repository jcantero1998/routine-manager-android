#!/usr/bin/env python3
"""Generate Play Store & Web Desktop visual assets (phone, tablet, desktop, wear, feature graphic) for Routine Manager.

Uses Warm Monolith Dark Mode + Vibrant Orange tokens aligned with:
  - Android: app/src/main/java/com/forge/workout/ui/theme/Color.kt
  - Wear OS: wear/src/main/java/com/forge/workout/wear/ui/WearTheme.kt
  - Web PWA: https://gym-setcounter.netlify.app/ (Routine Manager / SetCounter)

Outputs strict 24-bit RGB PNGs (no alpha channel):
  store-assets/play-store/{es,en}/01_active_workout.png .. 08_themes_offline.png, feature_graphic.png
  store-assets/play-store/{es,en}/tablet/01_active_workout.png .. 08_themes_offline.png
  store-assets/play-store/{es,en}/desktop/01_dashboard_web.png .. 08_themes_pwa.png
  store-assets/play-store/{es,en}/wear/01_active_set.png .. 07_workout_complete.png (1080x1080, policy-compliant raw UI)
"""

from __future__ import annotations

import argparse
import base64
import html
import io
import os
import shutil
from pathlib import Path
from typing import Callable

from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
ICON_PATH = ROOT / "app/src/main/res/drawable-nodpi/ic_launcher_foreground_rm.png"
OUT_ROOT = ROOT / "store-assets/play-store"


def resolve_chrome_path() -> str | None:
    """Resolve Chrome/Chromium binary if available on runner, or None for Playwright bundled Chromium."""
    env_path = os.environ.get("CHROME_PATH", "").strip()
    if env_path and Path(env_path).exists():
        return env_path
    for candidate in ("google-chrome", "google-chrome-stable", "chromium-browser", "chromium"):
        found = shutil.which(candidate)
        if found:
            return found
    return None


def build_icon_data_uri(color_rgb: tuple[int, int, int]) -> str:
    """Extract only the dark dumbbell silhouette from ic_launcher_foreground_rm.png on transparent RGBA."""
    src_rgba = Image.open(ICON_PATH).convert("RGBA")
    w, h = src_rgba.size
    # Composite onto opaque white so transparent outer corners stay white (and are NOT treated as dark ink!)
    white_bg = Image.new("RGBA", (w, h), (255, 255, 255, 255))
    composited = Image.alpha_composite(white_bg, src_rgba)
    gray = composited.convert("L")

    out = Image.new("RGBA", (w, h))
    src_px = src_rgba.load()
    gray_px = gray.load()
    dst_px = out.load()
    r, g, b = color_rgb

    for y in range(h):
        for x in range(w):
            orig_a = src_px[x, y][3]
            lum = gray_px[x, y]
            if orig_a < 16 or lum > 220:
                alpha = 0
            else:
                alpha = int(max(0, min(255, (220 - lum) * 1.6)) * (orig_a / 255.0))
            dst_px[x, y] = (r, g, b, alpha)

    bbox = out.getbbox()
    if bbox:
        out = out.crop(bbox)
    side = max(out.size)
    square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    square.paste(out, ((side - out.width) // 2, (side - out.height) // 2))
    buf = io.BytesIO()
    square.save(buf, format="PNG", optimize=True)
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


def svg_icon(name: str, size: int = 24, color: str = "currentColor", stroke: float = 2.1) -> str:
    icons = {
        "trophy": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9H4.5a2.5 2.5 0 0 1 0-5H6"/><path d="M18 9h1.5a2.5 2.5 0 0 0 0-5H18"/><path d="M4 22h16"/><path d="M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22"/><path d="M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22"/><path d="M18 2H6v7a6 6 0 0 0 12 0V2Z"/></svg>',
        "bell": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>',
        "check": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke + 0.5}" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>',
        "play": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}"><polygon points="6 4 20 12 6 20 6 4"/></svg>',
        "chevron_down": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>',
        "chevron_right": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"/></svg>',
        "more_vert": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}"><circle cx="12" cy="5" r="1.8"/><circle cx="12" cy="12" r="1.8"/><circle cx="12" cy="19" r="1.8"/></svg>',
        "info": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg>',
        "timer": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><line x1="10" x2="14" y1="2" y2="2"/><line x1="12" x2="15" y1="14" y2="11"/><circle cx="12" cy="14" r="8"/></svg>',
        "spark": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m12 3-1.912 5.813a2 2 0 0 1-1.275 1.275L3 12l5.813 1.912a2 2 0 0 1 1.275 1.275L12 21l1.912-5.813a2 2 0 0 1 1.275-1.275L21 12l-5.813-1.912a2 2 0 0 1-1.275-1.275L12 3Z"/><path d="M5 3v4"/><path d="M19 17v4"/><path d="M3 5h4"/><path d="M17 19h4"/></svg>',
        "groups": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
        "settings": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1Z"/></svg>',
        "cloud_sync": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242"/><path d="M12 12v9"/><path d="m8 17 4 4 4-4"/></svg>',
        "cloud_ok": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z"/><polyline points="9 14 11.5 16.5 16 12"/></svg>',
        "home": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/></svg>',
        "layers": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><polygon points="12 2 2 7 12 12 22 7 12 2"/><polyline points="2 17 12 22 22 17"/><polyline points="2 12 12 17 22 12"/></svg>',
        "dumbbell": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m6.5 6.5 11 11"/><path d="m21 21-1-1"/><path d="m3 3 1 1"/><path d="m18 22 4-4"/><path d="m2 6 4-4"/><path d="m3 10 7-7"/><path d="m14 21 7-7"/></svg>',
        "chart": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M3 3v18h18"/><path d="m19 9-5 5-4-4-3 3"/></svg>',
        "share": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><line x1="8.59" x2="15.42" y1="13.51" y2="17.49"/><line x1="15.41" x2="8.59" y1="6.51" y2="10.49"/></svg>',
        "bolt": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>',
        "mic": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" x2="12" y1="19" y2="22"/></svg>',
        "send": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/></svg>',
        "arrow_left": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m12 19-7-7 7-7"/><path d="M19 12H5"/></svg>',
        "plus": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12h14"/><path d="M12 5v14"/></svg>',
        "history": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l4 2"/></svg>',
        "close": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M18 6 6 18"/><path d="m6 6 12 12"/></svg>',
        "lock": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>',
        "pdf": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z"/><polyline points="14 2 14 8 20 8"/><line x1="16" x2="8" y1="13" y2="13"/><line x1="16" x2="8" y1="17" y2="17"/></svg>',
        "ruler": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M21.3 15.3a2.4 2.4 0 0 1 0 3.4l-2.6 2.6a2.4 2.4 0 0 1-3.4 0L2.7 8.7a2.41 2.41 0 0 1 0-3.4l2.6-2.6a2.41 2.41 0 0 1 3.4 0Z"/><path d="m14.5 12.5 2-2"/><path d="m11.5 9.5 2-2"/><path d="m8.5 6.5 2-2"/><path d="m17.5 15.5 2-2"/></svg>',
        "shield_off": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10"/><path d="m9 12 2 2 4-4"/></svg>',
        "package": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="m7.5 4.27 9 5.15"/><path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z"/><path d="m3.3 7 8.7 5 8.7-5"/><path d="M12 22V12"/></svg>',
        "link": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>',
        "mail": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><rect width="20" height="16" x="2" y="4" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/></svg>',
        "refresh": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/></svg>',
        "list": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><line x1="8" x2="21" y1="6" y2="6"/><line x1="8" x2="21" y1="12" y2="12"/><line x1="8" x2="21" y1="18" y2="18"/><line x1="3" x2="3.01" y1="6" y2="6"/><line x1="3" x2="3.01" y1="12" y2="12"/><line x1="3" x2="3.01" y1="18" y2="18"/></svg>',
        "monitor": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><rect width="20" height="14" x="2" y="3" rx="2"/><line x1="8" x2="16" y1="21" y2="21"/><line x1="12" x2="12" y1="17" y2="21"/></svg>',
        "download": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" x2="12" y1="15" y2="3"/></svg>',
    }
    return icons[name]


BASE_CSS = """
* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}
html, body {
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #070606;
  font-family: 'Inter Variable', 'Inter', sans-serif;
  -webkit-font-smoothing: antialiased;
  color: #F5F4F0;
}
.tnum {
  font-variant-numeric: tabular-nums;
  font-feature-settings: "tnum" 1;
}
.display {
  font-family: 'Space Grotesk', 'Inter Variable', sans-serif;
}
.hl {
  background: linear-gradient(102deg, #FB923C 0%, #FDBA74 58%, #FDA4AF 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}

/* Studio Canvas (1080x1920) */
.canvas {
  position: relative;
  width: 1080px;
  height: 1920px;
  overflow: hidden;
  background: radial-gradient(120% 80% at 50% 0%, #17110D 0%, #0D0A09 48%, #070606 100%);
}
.bg-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(to right, rgba(245, 244, 240, 0.032) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(245, 244, 240, 0.032) 1px, transparent 1px);
  background-size: 72px 72px;
  mask-image: radial-gradient(ellipse 88% 82% at 50% 52%, rgba(0,0,0,0.95) 0%, transparent 100%);
  pointer-events: none;
}
.bg-glow-1 {
  position: absolute;
  width: 980px;
  height: 980px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(251, 146, 60, 0.25) 0%, rgba(194, 65, 12, 0.14) 38%, transparent 72%);
  filter: blur(28px);
  pointer-events: none;
}
.bg-glow-2 {
  position: absolute;
  width: 760px;
  height: 760px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(253, 164, 175, 0.10) 0%, rgba(154, 52, 18, 0.16) 44%, transparent 74%);
  filter: blur(36px);
  pointer-events: none;
}
.bg-ribbon {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.noise-overlay {
  position: absolute;
  inset: 0;
  opacity: 0.03;
  pointer-events: none;
}

/* Marketing Header */
.header {
  position: relative;
  z-index: 30;
  padding: 72px 60px 0 60px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}
.eyebrow-pill {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  padding: 10px 24px;
  border-radius: 999px;
  background: rgba(251, 146, 60, 0.12);
  border: 1.5px solid rgba(251, 146, 60, 0.36);
  box-shadow: 0 0 28px rgba(251, 146, 60, 0.14);
  font-size: 21px;
  font-weight: 700;
  letter-spacing: 0.13em;
  text-transform: uppercase;
  color: #FDBA74;
}
.eyebrow-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #FB923C;
  box-shadow: 0 0 12px #FB923C;
}
.headline {
  margin-top: 24px;
  font-family: 'Space Grotesk', sans-serif;
  font-size: 74px;
  font-weight: 700;
  line-height: 1.05;
  letter-spacing: -0.038em;
  color: #F5F4F0;
  max-width: 960px;
}
.subtitle {
  margin-top: 20px;
  font-size: 28px;
  font-weight: 450;
  line-height: 1.36;
  color: #A8A59E;
  max-width: 880px;
}

/* Stage */
.stage {
  position: relative;
  z-index: 20;
  width: 100%;
  height: 1470px;
  margin-top: 26px;
}
.floor-glow {
  position: absolute;
  left: 50%;
  bottom: 42px;
  transform: translateX(-50%);
  width: 680px;
  height: 110px;
  border-radius: 50%;
  background: radial-gradient(ellipse at center, rgba(251, 146, 60, 0.28) 0%, rgba(194, 65, 12, 0.12) 45%, transparent 74%);
  filter: blur(22px);
  pointer-events: none;
}

/* Flagship Android Phone Frame */
.phone-wrap {
  position: absolute;
}
.phone-chassis {
  position: relative;
  width: 636px;
  height: 1336px;
  padding: 13px;
  border-radius: 62px;
  background: linear-gradient(148deg, #4B443E 0%, #24211F 26%, #141312 68%, #342B24 100%);
  box-shadow:
    0 52px 115px rgba(0, 0, 0, 0.88),
    0 18px 44px rgba(0, 0, 0, 0.65),
    0 0 88px rgba(251, 146, 60, 0.15),
    inset 0 1.5px 1.5px rgba(255, 224, 198, 0.26),
    inset 0 -1.5px 2px rgba(251, 146, 60, 0.14);
}
.phone-chassis.light-frame {
  background: linear-gradient(148deg, #E2DED6 0%, #B8B2A8 35%, #9B958C 72%, #D4CFC6 100%);
  box-shadow:
    0 46px 96px rgba(0, 0, 0, 0.78),
    inset 0 1.5px 1.5px rgba(255, 255, 255, 0.7);
}
.phone-btn-power {
  position: absolute;
  right: -4px;
  top: 295px;
  width: 4px;
  height: 82px;
  border-radius: 0 3px 3px 0;
  background: linear-gradient(180deg, #524A43, #2A2522);
}
.phone-btn-vol {
  position: absolute;
  right: -4px;
  top: 410px;
  width: 4px;
  height: 138px;
  border-radius: 0 3px 3px 0;
  background: linear-gradient(180deg, #4B433D, #25211E);
}
.phone-bezel {
  position: relative;
  width: 100%;
  height: 100%;
  padding: 5px;
  border-radius: 50px;
  background: #070707;
}
.phone-screen {
  position: relative;
  width: 100%;
  height: 100%;
  border-radius: 45px;
  overflow: hidden;
  background: #0E0E0E;
  display: flex;
  flex-direction: column;
}
.phone-screen.light {
  background: #FAF9F7;
  color: #161615;
}
.camera-hole {
  position: absolute;
  top: 15px;
  left: 50%;
  transform: translateX(-50%);
  width: 17px;
  height: 17px;
  border-radius: 50%;
  background: #040404;
  box-shadow: inset 0 0 0 2px #161618, 0 0 0 1px rgba(255,255,255,0.05);
  z-index: 40;
}
.status-bar {
  height: 50px;
  padding: 14px 32px 0 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 19px;
  font-weight: 600;
  color: #F5F4F0;
  flex-shrink: 0;
  z-index: 30;
}
.phone-screen.light .status-bar {
  color: #161615;
}
.status-icons {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
}
.gesture-bar {
  position: absolute;
  bottom: 11px;
  left: 50%;
  transform: translateX(-50%);
  width: 156px;
  height: 5.5px;
  border-radius: 99px;
  background: rgba(245, 244, 240, 0.34);
  z-index: 40;
}
.phone-screen.light .gesture-bar {
  background: rgba(22, 22, 21, 0.25);
}

/* App Bottom Nav (4 tabs) */
.app-bottom-nav {
  margin-top: auto;
  border-top: 1px solid #262626;
  background: #0E0E0E;
  padding: 12px 16px 26px 16px;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
  flex-shrink: 0;
}
.phone-screen.light .app-bottom-nav {
  border-top-color: #E6E3DC;
  background: #FAF9F7;
}
.nav-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  font-size: 15px;
  font-weight: 500;
  color: #63605B;
}
.nav-item.active {
  color: #FB923C;
  font-weight: 650;
}
.nav-item.active-cobalt {
  color: #60A5FA;
  font-weight: 650;
}
.phone-screen.light .nav-item.active {
  color: #C2410C;
}

/* Floating Pop-Out Glass Cards */
.float-card {
  position: absolute;
  z-index: 35;
  border-radius: 26px;
  background: rgba(22, 18, 16, 0.92);
  backdrop-filter: blur(22px);
  border: 1.5px solid rgba(251, 146, 60, 0.38);
  box-shadow:
    0 28px 62px rgba(0, 0, 0, 0.80),
    0 0 38px rgba(251, 146, 60, 0.18),
    inset 0 1px 0 rgba(255, 244, 232, 0.10);
}
.float-card-subtle {
  position: absolute;
  z-index: 35;
  border-radius: 22px;
  background: rgba(22, 19, 17, 0.94);
  backdrop-filter: blur(20px);
  border: 1.5px solid rgba(245, 244, 240, 0.16);
  box-shadow:
    0 24px 52px rgba(0, 0, 0, 0.78),
    inset 0 1px 0 rgba(255, 255, 255, 0.08);
}

/* Warm Monolith in-app primitives */
.wm-surface {
  background: #1A1A1A;
  border-radius: 28px;
}
.wm-surface-sm {
  background: #1A1A1A;
  border-radius: 22px;
}
.wm-hairline {
  height: 1px;
  background: #262626;
  width: 100%;
}
.wm-pill-cta-orange {
  height: 82px;
  border-radius: 999px;
  background: #FB923C;
  color: #231002;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  font-size: 23px;
  font-weight: 700;
  letter-spacing: -0.01em;
}
.wm-pill-cta-mono {
  height: 78px;
  border-radius: 999px;
  background: #F5F4F0;
  color: #0E0E0E;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  font-size: 22px;
  font-weight: 700;
}
"""


def status_bar_html(light: bool = False) -> str:
    ink = "#161615" if light else "#F5F4F0"
    return f"""
    <div class="status-bar">
      <span class="tnum">9:41</span>
      <div class="status-icons">
        <span style="font-size:15px;font-weight:700;letter-spacing:0.02em;">5G</span>
        <svg width="20" height="15" viewBox="0 0 20 15" fill="{ink}">
          <rect x="0" y="10" width="3" height="5" rx="1"/>
          <rect x="5" y="7" width="3" height="8" rx="1"/>
          <rect x="10" y="4" width="3" height="11" rx="1"/>
          <rect x="15" y="1" width="3" height="14" rx="1"/>
        </svg>
        <svg width="28" height="15" viewBox="0 0 28 15" fill="none">
          <rect x="1" y="1.5" width="22" height="12" rx="3.5" stroke="{ink}" stroke-width="1.6"/>
          <rect x="3.5" y="4" width="17" height="7" rx="1.8" fill="#FB923C"/>
          <rect x="24.5" y="5" width="2.5" height="5" rx="1" fill="{ink}" opacity="0.7"/>
        </svg>
      </div>
    </div>
    """


def phone_frame(inner_html: str, style: str = "", light: bool = False, show_buttons: bool = True) -> str:
    frame_cls = "phone-chassis light-frame" if light else "phone-chassis"
    screen_cls = "phone-screen light" if light else "phone-screen"
    btns = '<div class="phone-btn-power"></div><div class="phone-btn-vol"></div>' if show_buttons else ""
    return f"""
    <div class="phone-wrap" style="{style}">
      <div class="{frame_cls}">
        {btns}
        <div class="phone-bezel">
          <div class="{screen_cls}">
            <div class="camera-hole"></div>
            {status_bar_html(light=light)}
            {inner_html}
            <div class="gesture-bar"></div>
          </div>
        </div>
      </div>
    </div>
    """


def app_bottom_nav(active_idx: int, labels: list[str], cobalt: bool = False) -> str:
    icons = ["home", "layers", "dumbbell", "chart"]
    items = []
    for i, (ic, lbl) in enumerate(zip(icons, labels)):
        cls = "nav-item"
        color = "#63605B"
        if i == active_idx:
            cls = "nav-item active-cobalt" if cobalt else "nav-item active"
            color = "#60A5FA" if cobalt else "#FB923C"
        items.append(f'<div class="{cls}">{svg_icon(ic, 28, color, 2.0)}<span>{lbl}</span></div>')
    return f'<div class="app-bottom-nav">{"".join(items)}</div>'


def bg_ribbon_svg(variant: int) -> str:
    """Panoramic luminous ember ribbon sweeping gently across slides 1..8."""
    y_shift = (variant - 1) * 32
    y1 = 820 + y_shift
    y2 = 620 - (variant % 3) * 70
    y3 = 960 + ((variant + 2) % 4) * 55
    return f"""
    <svg class="bg-ribbon" viewBox="0 0 1080 1920" fill="none" preserveAspectRatio="none">
      <defs>
        <linearGradient id="emberLine" x1="0" y1="0" x2="1080" y2="300" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#9A3412" stop-opacity="0"/>
          <stop offset="35%" stop-color="#FB923C" stop-opacity="0.48"/>
          <stop offset="70%" stop-color="#FDBA74" stop-opacity="0.62"/>
          <stop offset="100%" stop-color="#C2410C" stop-opacity="0"/>
        </linearGradient>
        <linearGradient id="emberSoft" x1="0" y1="0" x2="1080" y2="0" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#FB923C" stop-opacity="0"/>
          <stop offset="50%" stop-color="#FB923C" stop-opacity="0.16"/>
          <stop offset="100%" stop-color="#FB923C" stop-opacity="0"/>
        </linearGradient>
      </defs>
      <path d="M -80 {y1} C 260 {y2}, 780 {y3}, 1160 {y1 - 140}" stroke="url(#emberSoft)" stroke-width="56" stroke-linecap="round"/>
      <path d="M -80 {y1} C 260 {y2}, 780 {y3}, 1160 {y1 - 140}" stroke="url(#emberLine)" stroke-width="2.5" stroke-linecap="round"/>
      <path d="M -60 {y1 + 190} C 320 {y2 + 210}, 720 {y3 + 110}, 1140 {y1 + 80}" stroke="url(#emberLine)" stroke-width="1.2" stroke-opacity="0.45"/>
    </svg>
    """


def wrap_slide_html(
    eyebrow: str,
    headline_html: str,
    subtitle: str,
    stage_html: str,
    variant: int = 1,
    glow1_style: str = "top: 260px; left: 50%; transform: translateX(-50%);",
    glow2_style: str = "bottom: 120px; right: -140px;",
) -> str:
    return f"""<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<style>{BASE_CSS}</style>
</head>
<body>
  <div class="canvas">
    <div class="bg-grid"></div>
    <div class="bg-glow-1" style="{glow1_style}"></div>
    <div class="bg-glow-2" style="{glow2_style}"></div>
    {bg_ribbon_svg(variant)}
    <svg class="noise-overlay" viewBox="0 0 1080 1920">
      <filter id="n"><feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="3" stitchTiles="stitch"/></filter>
      <rect width="1080" height="1920" filter="url(#n)"/>
    </svg>

    <header class="header">
      <div class="eyebrow-pill"><span class="eyebrow-dot"></span>{html.escape(eyebrow)}</div>
      <h1 class="headline">{headline_html}</h1>
      <p class="subtitle">{html.escape(subtitle)}</p>
    </header>

    <main class="stage">
      {stage_html}
    </main>
  </div>
</body>
</html>"""


# ==============================================================================
# Localized Content Dictionaries (ES & EN)
# ==============================================================================

COPY = {
    "es": {
        "nav": ["Inicio", "Rutinas", "Ejercicios", "Progreso"],
        "s1": {
            "eyebrow": "MODO ENFOQUE",
            "headline": 'Entrena sin<br><span class="hl">distracciones</span>',
            "sub": "Series rápidas, reloj Wear OS en directo y récords al instante.",
            "finish": "Finalizar",
            "ex_name": "Press de banca",
            "target": "4 series · 6–8 reps · 82,5 kg · RIR 2",
            "set_active": "Serie 3",
            "last_time": "Última vez 80 kg × 6",
            "plates": "Discos",
            "rpe_notes": "RPE · Notas",
            "rest": "Descanso",
            "cta": "Completar serie 3",
            "pr_kicker": "NUEVO RÉCORD PERSONAL",
            "pr_val": "101 kg e1RM",
            "pr_delta": "+2,5 kg vs anterior",
            "notif_title": "Descanso · Press de banca",
            "notif_sub": "Siguiente serie a continuación",
            "notif_skip": "Saltar",
        },
        "s2": {
            "eyebrow": "TU DÍA CLARO",
            "headline": 'Tu próxima sesión,<br><span class="hl">siempre lista</span>',
            "sub": "Racha semanal, rutina del día y acceso directo a IA y temporizadores.",
            "date": "JUEVES, 4 DIC",
            "chip_ai": "Asistente IA",
            "chip_timers": "Temporizadores",
            "chip_coach": "Entrenador",
            "days": ["L", "M", "X", "J", "V", "S", "D"],
            "hero_badge": "BLOQUE HIPERTROFIA · SEM 4",
            "hero_title": "Torso A · Empuje",
            "hero_meta": "Pecho, Hombros, Tríceps · 6 ejercicios · 22 series",
            "hero_recency": "Última vez hace 3 días",
            "hero_cta": "Iniciar entreno",
            "last_label": "Último entreno",
            "last_val": "Pierna A · 52 min · 14.280 kg",
            "routines_hdr": "RUTINAS",
            "all": "Ver todas",
            "r1": "Torso B · Tracción",
            "r1_meta": "6 ejercicios · Mar, Vie",
            "r2": "Pierna B · Posterior",
            "r2_meta": "5 ejercicios · Sáb",
            "float_block_kicker": "MESOCICLO ACTIVO",
            "float_block_title": "Semana 4 de 6",
            "float_block_sub": "+2,5 kg progresión aplicada hoy",
            "float_offline": "Inicio en 1 toque · Sin conexión",
        },
        "s3": {
            "eyebrow": "MESOCICLOS Y SUPERSERIES",
            "headline": 'Progresión real<br><span class="hl">semana a semana</span>',
            "sub": "Bloques con sobrecarga automática, descargas, superseries y control L/R.",
            "title": "Fuerza e Hipertrofia",
            "meta": "6 semanas · Semana 4 actual",
            "cta": "Empezar hoy: Torso A",
            "adh_label": "Adherencia del bloque",
            "adh_val": "18/20 días (90%)",
            "sched_hdr": "PROGRAMACIÓN SEMANAL",
            "wk4": "Semana 4 · Sobrecarga",
            "wk4_tag": "+2,5 kg",
            "wk5": "Semana 5 · Pico",
            "wk5_tag": "+5 kg",
            "wk6": "Semana 6 · Descarga",
            "wk6_tag": "−15% carga",
            "d_days": ["Lun · Torso A", "Mar · Pierna A", "Mié · Descanso", "Jue · Torso B", "Vie · Pierna B"],
            "ramp_title": "PROGRESIÓN AUTOMÁTICA",
            "ramp_weeks": ["S1", "S2", "S3", "S4", "S5", "S6"],
            "ss_badge": "SUPERSERIE A1 ↔ A2",
            "ss_title": "Press inclinado ↔ Remo polea",
            "uni_badge": "UNILATERAL IZQ. / DER.",
            "uni_val": "Izq. 24 kg × 10  |  Der. 24 kg × 10",
        },
        "s4": {
            "eyebrow": "PROGRESO Y RÉCORDS",
            "headline": 'Mide cada gramo<br><span class="hl">de tu evolución</span>',
            "sub": "Mapa de constancia, volumen por sub-músculo, 1RM estimado y medidas.",
            "title": "Progreso",
            "segs": ["Historial", "Tendencias", "Cuerpo"],
            "st_workouts": "ENTRENOS",
            "st_streak": "RACHA",
            "st_best": "MEJOR RACHA",
            "month": "Diciembre 2026",
            "month_sum": "18 sesiones · 18 días activos · 194,6 t",
            "muscle_hdr": "FOCO MUSCULAR · 30D",
            "det": "Detallado",
            "grp": "Agrupado",
            "muscles": [
                ("Pecho superior", "16 series", 100),
                ("Dorsal", "15 series", 94),
                ("Deltoide lateral", "14 series", 88),
                ("Cuádriceps", "13,5 series", 84),
            ],
            "chart_kicker": "PRESS DE BANCA · 1RM EST.",
            "chart_val": "108,5 kg",
            "chart_badge": "+14% · PR",
            "chart_months": ["Sep", "Oct", "Nov", "Dic"],
            "bw_kicker": "CUERPO Y MEDIDAS",
            "bw_val": "78,4 kg · 10 zonas",
        },
        "s5": {
            "eyebrow": "HERRAMIENTAS PRO",
            "headline": 'Precisión total<br><span class="hl">a pie de barra</span>',
            "sub": "Calculadora visual de discos, Tabata, cronómetro y modo manos libres por voz.",
            "bg_ex": "Sentadilla trasera",
            "bg_target": "4 series · 5 reps · 125 kg",
            "sheet_title": "Calculadora de discos",
            "sheet_sub": "Carga por lado · Desglose olímpico",
            "target_lbl": "Peso total objetivo (kg)",
            "bar_lbl": "Peso de barra",
            "none": "Ninguno",
            "achieved_hdr": "TOTAL LOGRADO",
            "per_side_hdr": "POR LADO",
            "each_side": "cada lado",
            "use_cta": "Usar 125 kg",
            "tabata_badge": "TABATA · RONDA 6/8",
            "tabata_phase": "TRABAJO · 20s / 10s",
            "hf_badge": "MANOS LIBRES · VOZ TTS",
            "hf_line": "“Siguiente: Sentadilla · 125 kg × 5”",
        },
        "s6": {
            "eyebrow": "ASISTENTE CON IA",
            "headline": 'Tu copiloto de<br><span class="hl">entrenamiento</span>',
            "sub": "55 herramientas locales con Gemini: analiza récords, crea rutinas y ajusta bloques.",
            "title": "Asistente de entrenamiento",
            "user_msg": "Analiza mi press banca este mes y créame una rutina de empuje para superar los 110 kg.",
            "tool_1": "Ejecutado: historial_ejercicio (Press banca)",
            "tool_2": "Ejecutado: crear_rutina (Empuje Fuerza 110+)",
            "coach_role": "Entrenador Routine Manager",
            "ai_p1": "Tu 1RM estimado subió a <strong>108,5 kg (+4,2 kg en 4 semanas)</strong>. He creado la rutina <strong>Empuje 110+</strong> lista en tu biblioteca:",
            "ai_rows": [
                ("Press banca con pausa", "4×5 · 90 kg · RIR 2"),
                ("Press inclinado mancuernas", "3×8 · 34 kg · RIR 1"),
                ("Fondos lastrados", "3×8 · +20 kg"),
            ],
            "input_ph": "Pregunta sobre rutinas, ejercicios, progreso…",
            "f_tools": "55 herramientas locales",
            "f_byok": "Proxy incluido o clave propia (BYOK)",
            "f_act": "Actúa directo en tus rutinas",
        },
        "s7": {
            "eyebrow": "COACHING Y NUBE",
            "headline": 'Entrena solo o<br><span class="hl">con tu entrenador</span>',
            "sub": "Portal entrenador-atleta con privacidad granular, informes PDF/PNG y sync real.",
            "kicker": "PORTAL DE ENTRENADOR",
            "title": "Clientes",
            "athlete_chip": "Atleta",
            "clients": [
                ("E", "Elena Morales", "6 categorías compartidas · Activa hoy", True),
                ("C", "Carlos Ruiz", "5 categorías compartidas · Nuevo PR ayer", False),
                ("S", "Sofía Vega", "4 categorías compartidas · Semana 3/6", False),
            ],
            "note_hdr": "NOTAS PRIVADAS DEL ENTRENADOR",
            "note_sub": "Solo tú las ves",
            "note_body": "Subir +2,5 kg en sentadilla la semana 5. Mantener RIR 2 en press inclinado.",
            "c_nav": ["Clientes", "Invitaciones"],
            "sync_badge": "SYNC EN TIEMPO REAL",
            "sync_sub": "Android ↔ Web PWA · Cifrado",
            "report_tag": "INFORME PDF / PNG",
            "report_title": "Torso A · Completado",
            "report_stats": [("54 min", "DURACIÓN"), ("13.840 kg", "VOLUMEN"), ("2 PRs", "RÉCORDS")],
        },
        "s8": {
            "eyebrow": "WARM MONOLITH",
            "headline": '100% tuya.<br><span class="hl">Offline y sin anuncios.</span>',
            "sub": "Modo oscuro y claro, 5 paletas de acento y exportación total JSON, CSV e ICS.",
            "light_badge": "HOY · TORSO A",
            "light_cta": "Iniciar entreno",
            "light_r1": "Torso B · Tracción",
            "light_r2": "Pierna B · Posterior",
            "center_badge": "ENTRENO COMPLETADO",
            "center_title": "Torso A · Empuje",
            "center_vol": "14.280 kg",
            "center_vol_lbl": "VOLUMEN TOTAL",
            "center_sets": "22 series",
            "center_prs": "2 Nuevos Récords Personales",
            "center_muscles_hdr": "MÚSCULOS TRABAJADOS",
            "center_muscles": [("Pecho", "10 series", 100), ("Hombros", "6 series", 60), ("Tríceps", "6 series", 60)],
            "right_title": "Progreso",
            "right_metric": "108,5 kg",
            "right_sub": "1RM Press banca",
            "palettes": [
                ("Vibrante", "#FB923C", True),
                ("Cobalto", "#60A5FA", False),
                ("Cian", "#22D3EE", False),
                ("Violeta", "#C084FC", False),
                ("Rosa", "#FB7185", False),
            ],
            "trust": ["100% Offline-First", "Cero anuncios", "Backup JSON · CSV · ICS"],
        },
        "fg": {
            "headline": 'Tu entrenamiento de fuerza,<br><span class="hl">a otro nivel.</span>',
            "chips": ["Modo Enfoque", "Wear OS", "IA + Coaching"],
            "ex": "Press de banca",
            "target": "82,5 kg × 6 · RIR 2",
            "set_active": "Serie 3",
            "rest": "Descanso",
            "cta": "Completar serie 3",
            "pr": "+14% e1RM",
        },
    },
    "en": {
        "nav": ["Home", "Routines", "Exercises", "Progress"],
        "s1": {
            "eyebrow": "FOCUS MODE",
            "headline": 'Train without<br><span class="hl">distractions</span>',
            "sub": "Fast set logging, live Wear OS companion, and instant PR tracking.",
            "finish": "Finish",
            "ex_name": "Bench Press",
            "target": "4 sets · 6–8 reps · 82.5 kg · RIR 2",
            "set_active": "Set 3",
            "last_time": "Last time 80 kg × 6",
            "plates": "Plates",
            "rpe_notes": "RPE · Notes",
            "rest": "Rest",
            "cta": "Complete Set 3",
            "pr_kicker": "NEW PERSONAL RECORD",
            "pr_val": "101 kg e1RM",
            "pr_delta": "+2.5 kg vs previous",
            "notif_title": "Rest · Bench Press",
            "notif_sub": "Next set coming up",
            "notif_skip": "Skip",
        },
        "s2": {
            "eyebrow": "DAILY CLARITY",
            "headline": 'Your next session,<br><span class="hl">always ready</span>',
            "sub": "Weekly strip, today's split, and instant AI & timer shortcuts.",
            "date": "THURSDAY, DEC 4",
            "chip_ai": "AI Assistant",
            "chip_timers": "Timers",
            "chip_coach": "Coach",
            "days": ["M", "T", "W", "T", "F", "S", "S"],
            "hero_badge": "HYPERTROPHY BLOCK · WK 4",
            "hero_title": "Upper A · Push",
            "hero_meta": "Chest, Shoulders, Triceps · 6 exercises · 22 sets",
            "hero_recency": "Last done 3 days ago",
            "hero_cta": "Start Workout",
            "last_label": "Last Workout",
            "last_val": "Lower A · 52 min · 14,280 kg",
            "routines_hdr": "ROUTINES",
            "all": "All",
            "r1": "Upper B · Pull",
            "r1_meta": "6 exercises · Tue, Fri",
            "r2": "Lower B · Posterior",
            "r2_meta": "5 exercises · Sat",
            "float_block_kicker": "ACTIVE MESOCYCLE",
            "float_block_title": "Week 4 of 6",
            "float_block_sub": "+2.5 kg overload applied today",
            "float_offline": "1-tap launch · Works offline",
        },
        "s3": {
            "eyebrow": "MESOCYCLES & SUPERSETS",
            "headline": 'Real progression<br><span class="hl">week by week</span>',
            "sub": "Structured blocks with auto-overload, deloads, supersets, and L/R splits.",
            "title": "Strength & Hypertrophy",
            "meta": "6 weeks · Current week 4",
            "cta": "Start today: Upper A",
            "adh_label": "Block adherence",
            "adh_val": "18/20 days (90%)",
            "sched_hdr": "WEEKLY SCHEDULE",
            "wk4": "Week 4 · Overload",
            "wk4_tag": "+2.5 kg",
            "wk5": "Week 5 · Peak",
            "wk5_tag": "+5 kg",
            "wk6": "Week 6 · Deload",
            "wk6_tag": "−15% load",
            "d_days": ["Mon · Upper A", "Tue · Lower A", "Wed · Rest", "Thu · Upper B", "Fri · Lower B"],
            "ramp_title": "AUTO PROGRESSION",
            "ramp_weeks": ["W1", "W2", "W3", "W4", "W5", "W6"],
            "ss_badge": "SUPERSET A1 ↔ A2",
            "ss_title": "Incline Press ↔ Cable Row",
            "uni_badge": "UNILATERAL L / R",
            "uni_val": "Left 24 kg × 10  |  Right 24 kg × 10",
        },
        "s4": {
            "eyebrow": "PROGRESS & PRs",
            "headline": 'Track every ounce<br><span class="hl">of progress</span>',
            "sub": "Consistency heatmaps, sub-muscle volume, e1RM curves, and body metrics.",
            "title": "Progress",
            "segs": ["History", "Trends", "Body"],
            "st_workouts": "WORKOUTS",
            "st_streak": "STREAK",
            "st_best": "BEST STREAK",
            "month": "December 2026",
            "month_sum": "18 sessions · 18 active days · 194.6 t",
            "muscle_hdr": "MUSCLE FOCUS · 30D",
            "det": "Detailed",
            "grp": "Grouped",
            "muscles": [
                ("Upper Chest", "16 sets", 100),
                ("Lats", "15 sets", 94),
                ("Side Delts", "14 sets", 88),
                ("Quads", "13.5 sets", 84),
            ],
            "chart_kicker": "BENCH PRESS · EST. 1RM",
            "chart_val": "108.5 kg",
            "chart_badge": "+14% · PR",
            "chart_months": ["Sep", "Oct", "Nov", "Dec"],
            "bw_kicker": "BODY & MEASUREMENTS",
            "bw_val": "78.4 kg · 10 sites",
        },
        "s5": {
            "eyebrow": "PRO GYM TOOLS",
            "headline": 'Total precision<br><span class="hl">at the barbell</span>',
            "sub": "Visual plate calculator, Tabata, stopwatch, and voice hands-free mode.",
            "bg_ex": "Back Squat",
            "bg_target": "4 sets · 5 reps · 125 kg",
            "sheet_title": "Plate Calculator",
            "sheet_sub": "Load per side · Olympic breakdown",
            "target_lbl": "Target total weight (kg)",
            "bar_lbl": "Barbell weight",
            "none": "None",
            "achieved_hdr": "ACHIEVED TOTAL",
            "per_side_hdr": "PER SIDE",
            "each_side": "each side",
            "use_cta": "Use 125 kg",
            "tabata_badge": "TABATA · ROUND 6/8",
            "tabata_phase": "WORK · 20s / 10s",
            "hf_badge": "HANDS-FREE · VOICE TTS",
            "hf_line": "“Up next: Back Squat · 125 kg × 5”",
        },
        "s6": {
            "eyebrow": "AI COACH",
            "headline": 'Your intelligent<br><span class="hl">training copilot</span>',
            "sub": "55 local tools powered by Gemini: analyze PRs, build routines, and tune blocks.",
            "title": "Training Assistant",
            "user_msg": "Analyze my bench press this month and build a push routine to break 110 kg.",
            "tool_1": "Executed: exercise_history (Bench Press)",
            "tool_2": "Executed: create_routine (Push Strength 110+)",
            "coach_role": "Routine Manager Coach",
            "ai_p1": "Your est. 1RM climbed to <strong>108.5 kg (+4.2 kg in 4 weeks)</strong>. I created <strong>Push 110+</strong> ready in your library:",
            "ai_rows": [
                ("Paused Bench Press", "4×5 · 90 kg · RIR 2"),
                ("Incline Dumbbell Press", "3×8 · 34 kg · RIR 1"),
                ("Weighted Dips", "3×8 · +20 kg"),
            ],
            "input_ph": "Ask about routines, exercises, progress…",
            "f_tools": "55 built-in local tools",
            "f_byok": "Hosted proxy or own key (BYOK)",
            "f_act": "Acts directly on your data",
        },
        "s7": {
            "eyebrow": "COACHING & SYNC",
            "headline": 'Train solo or<br><span class="hl">with your coach</span>',
            "sub": "Coach-athlete portal with granular privacy, PDF/PNG reports, and live sync.",
            "kicker": "COACH PORTAL",
            "title": "Clients",
            "athlete_chip": "Athlete",
            "clients": [
                ("E", "Elena Morales", "6 shared categories · Active today", True),
                ("C", "Carlos Ruiz", "5 shared categories · New PR yesterday", False),
                ("S", "Sofia Vega", "4 shared categories · Week 3/6", False),
            ],
            "note_hdr": "PRIVATE COACH NOTES",
            "note_sub": "Visible only to you",
            "note_body": "Add +2.5 kg on squat in week 5. Keep RIR 2 on incline dumbbell press.",
            "c_nav": ["Clients", "Invitations"],
            "sync_badge": "REAL-TIME SYNC",
            "sync_sub": "Android ↔ Web PWA · Encrypted",
            "report_tag": "PDF / PNG REPORT",
            "report_title": "Upper A · Completed",
            "report_stats": [("54 min", "DURATION"), ("13,840 kg", "VOLUME"), ("2 PRs", "RECORDS")],
        },
        "s8": {
            "eyebrow": "WARM MONOLITH",
            "headline": '100% yours.<br><span class="hl">Offline &amp; ad-free.</span>',
            "sub": "Dark & light modes, 5 accent palettes, and full JSON, CSV & ICS exports.",
            "light_badge": "TODAY · UPPER A",
            "light_cta": "Start Workout",
            "light_r1": "Upper B · Pull",
            "light_r2": "Lower B · Posterior",
            "center_badge": "WORKOUT COMPLETE",
            "center_title": "Upper A · Push",
            "center_vol": "14,280 kg",
            "center_vol_lbl": "TOTAL VOLUME",
            "center_sets": "22 sets",
            "center_prs": "2 New Personal Records",
            "center_muscles_hdr": "MUSCLES WORKED",
            "center_muscles": [("Chest", "10 sets", 100), ("Shoulders", "6 sets", 60), ("Triceps", "6 sets", 60)],
            "right_title": "Progress",
            "right_metric": "108.5 kg",
            "right_sub": "Bench Press 1RM",
            "palettes": [
                ("Vibrant", "#FB923C", True),
                ("Cobalt", "#60A5FA", False),
                ("Cyan", "#22D3EE", False),
                ("Violet", "#C084FC", False),
                ("Rose", "#FB7185", False),
            ],
            "trust": ["100% Offline-First", "Zero Ads", "JSON · CSV · ICS Export"],
        },
        "fg": {
            "headline": 'Strength training,<br><span class="hl">elevated.</span>',
            "chips": ["Focus Mode", "Wear OS", "AI + Coaching"],
            "ex": "Bench Press",
            "target": "82.5 kg × 6 · RIR 2",
            "set_active": "Set 3",
            "rest": "Rest",
            "cta": "Complete Set 3",
            "pr": "+14% e1RM",
        },
    },
}


# ==============================================================================
# Slide Builders (1 .. 8) + Feature Graphic
# ==============================================================================

def wear_watch_3d_mockup(lang: str, size: int = 296, style: str = "", show_badge: bool = True) -> str:
    """Photorealistic 3D Wear OS smartwatch mockup (titanium chassis, crown, sport strap, live synced rest UI)."""
    import math

    is_es = lang == "es"
    rest_lbl = "DESCANSO" if is_es else "REST"
    sync_lbl = "WEAR OS"
    scale = size / 296.0
    strap_w = round(122 * scale)
    strap_h = round(54 * scale)
    bezel_pad = max(8, round(13 * scale))
    inner = size - bezel_pad * 2
    r = inner * 0.452
    cx = inner / 2.0
    cy = inner / 2.0
    circ = 2.0 * math.pi * r
    arc_len = circ * (290.0 / 360.0)
    fill_len = arc_len * 0.68
    sw = max(3.0, round(5.2 * scale, 1))
    crown_w = max(8, round(13 * scale))
    crown_h = max(24, round(42 * scale))
    btn_w = max(5, round(8 * scale))
    btn_h = max(16, round(28 * scale))
    clock_px = round(42 * scale)
    lbl_px = round(12 * scale)
    time_px = round(14 * scale)
    step_w = round(44 * scale)
    step_h = round(34 * scale)
    step_px = round(12.5 * scale)
    btn_d = round(44 * scale)
    badge_html = (
        f'<div style="position:absolute; left:50%; bottom:{round(-16 * scale)}px; transform:translateX(-50%); '
        f'padding:{round(6 * scale)}px {round(14 * scale)}px; border-radius:999px; '
        f'background:rgba(18,16,15,0.94); border:1.5px solid rgba(251,146,60,0.52); '
        f'box-shadow:0 10px 26px rgba(0,0,0,0.75); display:flex; align-items:center; gap:{round(7 * scale)}px; '
        f'white-space:nowrap; z-index:40;">'
        f'<span style="width:{round(8 * scale)}px; height:{round(8 * scale)}px; border-radius:50%; background:#34D399; box-shadow:0 0 10px #34D399;"></span>'
        f'<span style="font-size:{round(13.5 * scale)}px; font-weight:750; letter-spacing:0.10em; color:#F5F4F0;">{sync_lbl}</span>'
        f'</div>'
    ) if show_badge else ""

    return f"""
    <div style="position:absolute; width:{size}px; height:{size + strap_h * 2 - round(24 * scale)}px; display:flex; align-items:center; justify-content:center; {style}">
      <!-- Top & Bottom Sculpted Fluoroelastomer Sport Straps -->
      <div style="position:absolute; top:0; left:50%; transform:translateX(-50%); width:{strap_w}px; height:{strap_h + round(24 * scale)}px; border-radius:{round(20 * scale)}px {round(20 * scale)}px 0 0; background:linear-gradient(90deg, #0C0B0B 0%, #262321 26%, #1D1B19 72%, #0A0909 100%); border:1px solid rgba(255,255,255,0.06); box-shadow:inset 0 8px 18px rgba(0,0,0,0.65), 0 16px 36px rgba(0,0,0,0.65);">
        <div style="position:absolute; left:18%; right:18%; top:{round(14 * scale)}px; height:2px; background:rgba(255,255,255,0.06); border-radius:99px;"></div>
        <div style="position:absolute; left:18%; right:18%; top:{round(26 * scale)}px; height:2px; background:rgba(255,255,255,0.05); border-radius:99px;"></div>
      </div>
      <div style="position:absolute; bottom:0; left:50%; transform:translateX(-50%); width:{strap_w}px; height:{strap_h + round(24 * scale)}px; border-radius:0 0 {round(20 * scale)}px {round(20 * scale)}px; background:linear-gradient(90deg, #0C0B0B 0%, #262321 26%, #1D1B19 72%, #0A0909 100%); border:1px solid rgba(255,255,255,0.06); box-shadow:inset 0 -8px 18px rgba(0,0,0,0.7), 0 22px 42px rgba(0,0,0,0.8);">
        <div style="position:absolute; left:18%; right:18%; bottom:{round(14 * scale)}px; height:2px; background:rgba(255,255,255,0.06); border-radius:99px;"></div>
        <div style="position:absolute; left:18%; right:18%; bottom:{round(26 * scale)}px; height:2px; background:rgba(255,255,255,0.05); border-radius:99px;"></div>
      </div>

      <!-- Circular Warm-Titanium Watch Chassis -->
      <div style="position:relative; width:{size}px; height:{size}px; border-radius:50%; padding:{bezel_pad}px; background:linear-gradient(142deg, #625850 0%, #2B2724 28%, #131211 66%, #45382F 100%); box-shadow:0 36px 76px rgba(0,0,0,0.92), 0 0 54px rgba(251,146,60,0.22), inset 0 2px 2px rgba(255,230,208,0.34), inset 0 -2px 3px rgba(251,146,60,0.18); z-index:10;">
        <!-- Knurled Rotary Crown (3 o'clock) -->
        <div style="position:absolute; right:{-crown_w + 3}px; top:50%; transform:translateY(-50%); width:{crown_w}px; height:{crown_h}px; border-radius:0 {round(6 * scale)}px {round(6 * scale)}px 0; background:repeating-linear-gradient(180deg, #5A5149 0px, #5A5149 2px, #211E1C 2px, #211E1C 4px); box-shadow:2px 4px 10px rgba(0,0,0,0.75); border:1px solid rgba(255,255,255,0.12); border-left:none;"></div>
        <!-- Accent Side Button (2 o'clock) -->
        <div style="position:absolute; right:{round(11 * scale)}px; top:{round(58 * scale)}px; transform:rotate(-32deg); width:{btn_w}px; height:{btn_h}px; border-radius:0 {round(4 * scale)}px {round(4 * scale)}px 0; background:linear-gradient(180deg, #524942, #23201E); box-shadow:1px 2px 6px rgba(0,0,0,0.7);"></div>

        <!-- OLED Round Screen -->
        <div style="position:relative; width:100%; height:100%; border-radius:50%; overflow:hidden; background:radial-gradient(circle at 50% 48%, rgba(251,146,60,0.18) 0%, rgba(0,0,0,0) 68%), #000000; box-shadow:inset 0 0 0 2px #090909;">
          <!-- Live Horseshoe Progress Arc -->
          <svg viewBox="0 0 {inner} {inner}" width="{inner}" height="{inner}" style="position:absolute; inset:0; pointer-events:none;">
            <defs>
              <filter id="w3dGlow{size}" x="-15%" y="-15%" width="130%" height="130%">
                <feGaussianBlur stdDeviation="2.8" result="blur"/>
                <feMerge><feMergeNode in="blur"/><feMergeNode in="SourceGraphic"/></feMerge>
              </filter>
            </defs>
            <circle cx="{cx:.1f}" cy="{cy:.1f}" r="{r:.1f}" fill="none" stroke="rgba(251,146,60,0.22)" stroke-width="{sw}" stroke-linecap="round" stroke-dasharray="{arc_len:.2f} {circ:.2f}" transform="rotate(-55 {cx:.1f} {cy:.1f})" />
            <circle cx="{cx:.1f}" cy="{cy:.1f}" r="{r:.1f}" fill="none" stroke="#FB923C" stroke-width="{sw}" stroke-linecap="round" stroke-dasharray="{fill_len:.2f} {circ:.2f}" transform="rotate(-55 {cx:.1f} {cy:.1f})" filter="url(#w3dGlow{size})" />
          </svg>

          <!-- Top Time & Status -->
          <div class="tnum" style="position:absolute; top:{round(10 * scale)}px; left:0; right:0; text-align:center; font-size:{time_px}px; font-weight:700; color:#DCDAD4;">17:41</div>
          <div style="position:absolute; top:{round(32 * scale)}px; left:0; right:0; text-align:center; font-size:{lbl_px}px; font-weight:800; letter-spacing:0.13em; color:#FDBA74;">{rest_lbl}</div>

          <!-- Center Countdown + -15s/+15s -->
          <div style="position:absolute; top:48%; left:{round(16 * scale)}px; right:{round(16 * scale)}px; transform:translateY(-50%); display:flex; align-items:center; justify-content:space-between;">
            <div class="tnum" style="width:{step_w}px; height:{step_h}px; border-radius:999px; background:#252525; border:1px solid #3A3936; color:#F5F4F0; font-size:{step_px}px; font-weight:700; display:flex; align-items:center; justify-content:center;">-15s</div>
            <div class="display tnum" style="font-size:{clock_px}px; font-weight:800; letter-spacing:-0.03em; color:#F5F4F0; line-height:1;">01:45</div>
            <div class="tnum" style="width:{step_w}px; height:{step_h}px; border-radius:999px; background:#252525; border:1px solid #3A3936; color:#F5F4F0; font-size:{step_px}px; font-weight:700; display:flex; align-items:center; justify-content:center;">+15s</div>
          </div>

          <!-- Bottom Pause / Stop Controls -->
          <div style="position:absolute; bottom:{round(26 * scale)}px; left:0; right:0; display:flex; align-items:center; justify-content:center; gap:{round(16 * scale)}px;">
            <div style="width:{btn_d}px; height:{btn_d}px; border-radius:50%; background:#FB923C; display:flex; align-items:center; justify-content:center; box-shadow:0 4px 14px rgba(251,146,60,0.35);">
              <svg width="{round(20 * scale)}" height="{round(20 * scale)}" viewBox="0 0 24 24" fill="#1C0C02"><rect x="6" y="4.5" width="4.4" height="15" rx="2"/><rect x="13.6" y="4.5" width="4.4" height="15" rx="2"/></svg>
            </div>
            <div style="width:{btn_d}px; height:{btn_d}px; border-radius:50%; background:#252525; border:1px solid #3A3936; display:flex; align-items:center; justify-content:center;">
              <svg width="{round(17 * scale)}" height="{round(17 * scale)}" viewBox="0 0 24 24" fill="#F5F4F0"><rect x="5.5" y="5.5" width="13" height="13" rx="3"/></svg>
            </div>
          </div>

          <!-- Curved Glass Specular Highlight -->
          <div style="position:absolute; inset:0; border-radius:50%; background:linear-gradient(132deg, rgba(255,255,255,0.14) 0%, rgba(255,255,255,0.03) 34%, transparent 54%); pointer-events:none;"></div>
        </div>
        {badge_html}
      </div>
    </div>
    """


def slide_01_active_workout(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s1"]
    wt = "82,5" if lang == "es" else "82.5"
    phone_inner = f"""
    <div style="padding:18px 28px 28px 28px; display:flex; flex-direction:column; flex:1; justify-content:space-between;">
      <!-- Top Bar -->
      <div>
        <div style="display:flex; align-items:center; justify-content:space-between; height:52px;">
          {svg_icon("chevron_down", 28, "#F5F4F0", 2.2)}
          <span class="tnum" style="font-size:24px; font-weight:700; color:#93908A;">28:14</span>
          <div style="display:flex; align-items:center; gap:14px;">
            <span style="font-size:21px; font-weight:600; color:#F5F4F0;">{t['finish']}</span>
            {svg_icon("more_vert", 24, "#F5F4F0")}
          </div>
        </div>

        <!-- 5-segment progress strip -->
        <div style="display:grid; grid-template-columns:repeat(5, 1fr); gap:7px; margin-top:10px;">
          <div style="height:5.5px; border-radius:99px; background:#FB923C;"></div>
          <div style="height:5.5px; border-radius:99px; background:#FB923C;"></div>
          <div style="height:5.5px; border-radius:99px; background:#262626; overflow:hidden;">
            <div style="width:55%; height:100%; background:#FB923C; border-radius:99px;"></div>
          </div>
          <div style="height:5.5px; border-radius:99px; background:#262626;"></div>
          <div style="height:5.5px; border-radius:99px; background:#262626;"></div>
        </div>

        <!-- Exercise Header -->
        <div style="margin-top:34px;">
          <div style="display:flex; align-items:center; gap:10px;">
            <span class="display" style="font-size:40px; font-weight:700; letter-spacing:-0.025em; color:#F5F4F0;">{t['ex_name']}</span>
            {svg_icon("info", 24, "#63605B", 2.0)}
          </div>
          <div class="tnum" style="margin-top:8px; font-size:20px; font-weight:500; color:#93908A;">{t['target']}</div>
        </div>

        <!-- Authentic SetSelectorStrip (matches ActiveWorkoutScreen.kt) -->
        <div style="display:flex; align-items:center; gap:12px; margin-top:28px;">
          <div class="tnum" style="height:54px; padding:0 18px; border-radius:999px; background:#351D0E; color:#FDBA74; font-size:20px; font-weight:700; display:flex; align-items:center; gap:7px;">
            {svg_icon("check", 18, "#FDBA74", 2.8)}1
          </div>
          <div class="tnum" style="height:54px; padding:0 18px; border-radius:999px; background:#351D0E; color:#FDBA74; font-size:20px; font-weight:700; display:flex; align-items:center; gap:7px;">
            {svg_icon("check", 18, "#FDBA74", 2.8)}2
          </div>
          <div class="tnum" style="height:54px; padding:0 24px; border-radius:999px; background:#FB923C; color:#231002; font-size:21px; font-weight:800; display:flex; align-items:center; justify-content:center; box-shadow:0 4px 18px rgba(251,146,60,0.38);">
            {t['set_active']}
          </div>
          <div class="tnum" style="height:54px; width:54px; border-radius:999px; background:#1A1A1A; color:#93908A; font-size:20px; font-weight:600; display:flex; align-items:center; justify-content:center;">
            4
          </div>
          <div style="height:54px; width:54px; border-radius:999px; background:#1A1A1A; color:#93908A; font-size:24px; font-weight:500; display:flex; align-items:center; justify-content:center;">
            +
          </div>
        </div>
      </div>

      <!-- Center Open-Canvas FocusedSetZone -->
      <div style="display:flex; flex-direction:column; gap:32px; margin:16px 0;">
        <!-- Weight Row -->
        <div style="display:flex; flex-direction:column; align-items:center;">
          <div style="font-size:15px; font-weight:700; letter-spacing:0.12em; text-transform:uppercase; color:#63605B; margin-bottom:10px;">KG</div>
          <div style="width:100%; display:flex; align-items:center; justify-content:space-between; padding:0 18px;">
            <div style="width:74px; height:74px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:34px; font-weight:500; color:#F5F4F0;">−</div>
            <div class="display tnum" style="font-size:76px; font-weight:700; letter-spacing:-0.03em; color:#F5F4F0; line-height:1;">{wt}</div>
            <div style="width:74px; height:74px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:34px; font-weight:500; color:#F5F4F0;">+</div>
          </div>
        </div>

        <!-- Reps Row -->
        <div style="display:flex; flex-direction:column; align-items:center;">
          <div style="font-size:15px; font-weight:700; letter-spacing:0.12em; text-transform:uppercase; color:#63605B; margin-bottom:10px;">REPS</div>
          <div style="width:100%; display:flex; align-items:center; justify-content:space-between; padding:0 18px;">
            <div style="width:74px; height:74px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:34px; font-weight:500; color:#F5F4F0;">−</div>
            <div class="display tnum" style="font-size:76px; font-weight:700; letter-spacing:-0.03em; color:#F5F4F0; line-height:1;">6</div>
            <div style="width:74px; height:74px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:34px; font-weight:500; color:#F5F4F0;">+</div>
          </div>
        </div>

        <!-- Utility Links -->
        <div class="tnum" style="text-align:center; font-size:19px; color:#93908A; font-weight:500;">
          {t['last_time']} <span style="color:#63605B;">·</span> <span style="color:#FDBA74; font-weight:600;">{t['plates']}</span> <span style="color:#63605B;">·</span> {t['rpe_notes']}
        </div>
      </div>

      <!-- Bottom Dock: Rest Timer Panel + Orange Pill CTA -->
      <div style="display:flex; flex-direction:column; gap:18px; padding-bottom:14px;">
        <div class="wm-surface-sm" style="padding:18px 24px;">
          <div style="display:flex; align-items:center; justify-content:space-between;">
            <div style="display:flex; align-items:center; gap:10px;">
              {svg_icon("timer", 24, "#FB923C", 2.2)}
              <span style="font-size:21px; font-weight:650; color:#FB923C;">{t['rest']}</span>
            </div>
            <div style="display:flex; align-items:center; gap:10px;">
              <span class="display tnum" style="font-size:44px; font-weight:700; letter-spacing:-0.02em; color:#F5F4F0; line-height:1;">01:45</span>
              {svg_icon("chevron_down", 24, "#63605B", 2.2)}
            </div>
          </div>
          <div style="margin-top:14px; height:5px; border-radius:99px; background:#262626; overflow:hidden;">
            <div style="width:66%; height:100%; border-radius:99px; background:linear-gradient(90deg, #C2410C, #FB923C);"></div>
          </div>
        </div>

        <div class="wm-pill-cta-orange">
          {svg_icon("check", 26, "#231002", 3.0)}
          <span>{t['cta']}</span>
        </div>
      </div>
    </div>
    """
    stage = f"""
    <div class="floor-glow"></div>
    {phone_frame(phone_inner, style="left:162px; top:38px;")}

    <!-- Pop-out PR Card (top-right, clear of center numbers) -->
    <div class="float-card" style="right:34px; top:168px; padding:18px 24px; display:flex; align-items:center; gap:16px; transform:rotate(2deg);">
      <div style="width:52px; height:52px; border-radius:16px; background:linear-gradient(135deg, #FB923C, #C2410C); display:flex; align-items:center; justify-content:center; box-shadow:0 8px 20px rgba(251,146,60,0.35);">
        {svg_icon("trophy", 28, "#231002", 2.2)}
      </div>
      <div>
        <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['pr_kicker']}</div>
        <div class="display tnum" style="font-size:28px; font-weight:700; color:#F5F4F0; margin-top:2px;">{t['pr_val']}</div>
        <div class="tnum" style="font-size:16px; font-weight:600; color:#34D399;">{t['pr_delta']}</div>
      </div>
    </div>

    <!-- Pop-out Background Rest Notification Card (positioned cleanly in open left gap above RestTimerPanel) -->
    <div class="float-card" style="left:28px; bottom:372px; padding:18px 22px; width:392px; transform:rotate(-2deg);">
      <div style="display:flex; align-items:center; justify-content:space-between; gap:16px;">
        <div style="display:flex; align-items:center; gap:10px;">
          <div style="width:32px; height:32px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
            {svg_icon("bell", 18, "#FB923C", 2.2)}
          </div>
          <span style="font-size:16px; font-weight:650; color:#F5F4F0; white-space:nowrap;">{t['notif_title']}</span>
        </div>
        <span class="tnum" style="font-size:22px; font-weight:700; color:#FB923C; flex-shrink:0;">01:45</span>
      </div>
      <div style="display:flex; align-items:center; justify-content:space-between; margin-top:12px; gap:12px;">
        <span style="font-size:15px; color:#93908A;">{t['notif_sub']}</span>
        <div style="display:flex; gap:8px; flex-shrink:0;">
          <span class="tnum" style="padding:5px 11px; border-radius:99px; background:#262626; font-size:14px; font-weight:650; color:#F5F4F0;">+15s</span>
          <span style="padding:5px 11px; border-radius:99px; background:#351D0E; font-size:14px; font-weight:650; color:#FDBA74;">{t['notif_skip']}</span>
        </div>
      </div>
    </div>

    <!-- 3D Wear OS Smartwatch Companion (bottom-right foreground, synced to 01:45) -->
    {wear_watch_3d_mockup(lang, size=292, style="right:28px; bottom:108px; transform:rotate(6deg); z-index:28;", show_badge=True)}
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=1)


def slide_02_smart_home(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s2"]
    nav = COPY[lang]["nav"]
    day_pills = []
    trained = {0, 1, 3}
    for i, d in enumerate(t["days"]):
        if i == 3:
            style = "background:#FB923C; color:#231002; font-weight:800; box-shadow:0 0 18px rgba(251,146,60,0.45);"
        elif i in trained:
            style = "background:#351D0E; color:#FDBA74; border:1.5px solid #FB923C; font-weight:700;"
        else:
            style = "background:#1A1A1A; color:#63605B; font-weight:600;"
        day_pills.append(f'<div style="width:58px; height:58px; border-radius:50%; display:flex; align-items:center; justify-content:center; font-size:20px; {style}">{d}</div>')

    phone_inner = f"""
    <div style="padding:18px 28px 0 28px; display:flex; flex-direction:column; flex:1;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div>
          <div style="font-size:15px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['date']}</div>
          <div class="display" style="font-size:38px; font-weight:700; letter-spacing:-0.025em; color:#F5F4F0; margin-top:2px;">Routine Manager</div>
        </div>
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("cloud_ok", 26, "#FB923C", 2.0)}
          {svg_icon("settings", 26, "#93908A", 2.0)}
        </div>
      </div>

      <div style="display:flex; gap:10px; margin-top:18px;">
        <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:17px; font-weight:600; color:#F5F4F0;">
          {svg_icon("spark", 19, "#FB923C", 2.1)}<span>{t['chip_ai']}</span>
        </div>
        <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:17px; font-weight:600; color:#F5F4F0;">
          {svg_icon("timer", 19, "#93908A", 2.1)}<span>{t['chip_timers']}</span>
        </div>
        <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:17px; font-weight:600; color:#F5F4F0;">
          {svg_icon("groups", 19, "#FB923C", 2.1)}<span>{t['chip_coach']}</span>
        </div>
      </div>

      <div style="display:flex; justify-content:space-between; margin-top:24px;">
        {"".join(day_pills)}
      </div>

      <div class="wm-surface" style="margin-top:24px; padding:28px;">
        <div style="font-size:16px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['hero_badge']}</div>
        <div class="display" style="font-size:38px; font-weight:700; letter-spacing:-0.025em; color:#F5F4F0; margin-top:10px;">{t['hero_title']}</div>
        <div class="tnum" style="font-size:20px; color:#93908A; margin-top:8px; line-height:1.35;">{t['hero_meta']}</div>
        <div style="font-size:18px; color:#63605B; margin-top:8px;">{t['hero_recency']}</div>
        <div class="wm-pill-cta-mono" style="margin-top:24px;">
          {svg_icon("play", 20, "#0E0E0E")}
          <span>{t['hero_cta']}</span>
        </div>
      </div>

      <div style="margin-top:22px;">
        <div style="padding:18px 0; display:flex; align-items:center; justify-content:space-between;">
          <div>
            <div style="font-size:15px; font-weight:650; color:#63605B; text-transform:uppercase; letter-spacing:0.08em;">{t['last_label']}</div>
            <div class="tnum" style="font-size:20px; font-weight:600; color:#F5F4F0; margin-top:4px;">{t['last_val']}</div>
          </div>
          {svg_icon("chevron_right", 22, "#63605B")}
        </div>
        <div class="wm-hairline"></div>
      </div>

      <div style="margin-top:20px;">
        <div style="display:flex; align-items:center; justify-content:space-between; margin-bottom:8px;">
          <span style="font-size:15px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['routines_hdr']}</span>
          <span style="font-size:17px; font-weight:600; color:#FB923C;">{t['all']}</span>
        </div>
        <div style="padding:16px 0; display:flex; align-items:center; justify-content:space-between;">
          <div>
            <div style="font-size:22px; font-weight:650; color:#F5F4F0;">{t['r1']}</div>
            <div class="tnum" style="font-size:17px; color:#93908A; margin-top:3px;">{t['r1_meta']}</div>
          </div>
          <div style="width:48px; height:48px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center;">
            {svg_icon("play", 18, "#F5F4F0")}
          </div>
        </div>
        <div class="wm-hairline"></div>
        <div style="padding:16px 0; display:flex; align-items:center; justify-content:space-between;">
          <div>
            <div style="font-size:22px; font-weight:650; color:#F5F4F0;">{t['r2']}</div>
            <div class="tnum" style="font-size:17px; color:#93908A; margin-top:3px;">{t['r2_meta']}</div>
          </div>
          <div style="width:48px; height:48px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center;">
            {svg_icon("play", 18, "#F5F4F0")}
          </div>
        </div>
      </div>
    </div>
    {app_bottom_nav(0, nav)}
    """
    stage = f"""
    <div class="floor-glow" style="left:41%;"></div>
    {phone_frame(phone_inner, style="left:110px; top:38px; transform:rotate(-1.8deg);")}

    <div class="float-card" style="right:42px; top:335px; width:355px; padding:22px 24px; transform:rotate(1.8deg);">
      <div style="font-size:14px; font-weight:700; letter-spacing:0.12em; color:#FB923C;">{t['float_block_kicker']}</div>
      <div class="display tnum" style="font-size:30px; font-weight:700; color:#F5F4F0; margin-top:6px;">{t['float_block_title']}</div>
      <div class="tnum" style="font-size:17px; color:#93908A; margin-top:6px;">{t['float_block_sub']}</div>
      <div style="margin-top:14px; display:flex; gap:6px;">
        <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
        <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
        <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
        <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
        <div style="flex:1; height:6px; border-radius:99px; background:#262626;"></div>
        <div style="flex:1; height:6px; border-radius:99px; background:#262626;"></div>
      </div>
    </div>

    <div class="float-card" style="right:56px; bottom:240px; padding:16px 22px; display:flex; align-items:center; gap:12px; transform:rotate(-1.2deg);">
      <div style="width:40px; height:40px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("bolt", 22, "#FB923C", 2.3)}
      </div>
      <span style="font-size:19px; font-weight:650; color:#F5F4F0;">{t['float_offline']}</span>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=2, glow1_style="top: 320px; left: 32%;")


def slide_03_mesocycles(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s3"]
    day_chips = []
    for idx, dl in enumerate(t["d_days"]):
        is_rest = idx == 2
        bg = "#1A1A1A" if is_rest else "#0E0E0E"
        col = "#63605B" if is_rest else "#F5F4F0"
        border = "1px solid #262626" if not is_rest else "none"
        day_chips.append(f'<div style="padding:9px 14px; border-radius:12px; background:{bg}; border:{border}; font-size:16px; font-weight:600; color:{col};">{dl}</div>')

    phone_inner = f"""
    <div style="padding:18px 28px 28px 28px; display:flex; flex-direction:column; flex:1;">
      <div style="display:flex; align-items:center; justify-content:space-between; height:48px;">
        {svg_icon("arrow_left", 26, "#F5F4F0")}
        {svg_icon("more_vert", 24, "#F5F4F0")}
      </div>

      <div style="margin-top:16px;">
        <div class="display" style="font-size:38px; font-weight:700; letter-spacing:-0.025em; color:#F5F4F0;">{t['title']}</div>
        <div class="tnum" style="font-size:19px; color:#93908A; margin-top:6px;">{t['meta']}</div>
      </div>

      <div class="wm-pill-cta-mono" style="margin-top:22px;">
        {svg_icon("play", 19, "#0E0E0E")}
        <span>{t['cta']}</span>
      </div>

      <div class="wm-surface-sm" style="margin-top:22px; padding:20px 22px;">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span style="font-size:18px; color:#93908A; font-weight:500;">{t['adh_label']}</span>
          <span class="tnum" style="font-size:21px; font-weight:700; color:#FB923C;">{t['adh_val']}</span>
        </div>
        <div style="margin-top:12px; height:8px; border-radius:99px; background:#262626; overflow:hidden;">
          <div style="width:90%; height:100%; border-radius:99px; background:linear-gradient(90deg, #C2410C, #FB923C);"></div>
        </div>
      </div>

      <div style="margin-top:26px; font-size:15px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['sched_hdr']}</div>

      <div class="wm-surface-sm" style="margin-top:14px; padding:20px 22px; border:1px solid rgba(251,146,60,0.38);">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span class="display" style="font-size:23px; font-weight:700; color:#FB923C;">{t['wk4']}</span>
          <span class="tnum" style="padding:5px 12px; border-radius:10px; background:#351D0E; color:#FDBA74; font-size:16px; font-weight:700;">{t['wk4_tag']}</span>
        </div>
        <div style="display:flex; flex-wrap:wrap; gap:8px; margin-top:14px;">
          {"".join(day_chips)}
        </div>
      </div>

      <div class="wm-surface-sm" style="margin-top:14px; padding:20px 22px;">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span class="display" style="font-size:22px; font-weight:700; color:#F5F4F0;">{t['wk5']}</span>
          <span class="tnum" style="padding:5px 12px; border-radius:10px; background:#351D0E; color:#FDBA74; font-size:16px; font-weight:700;">{t['wk5_tag']}</span>
        </div>
        <div style="display:flex; flex-wrap:wrap; gap:8px; margin-top:14px;">
          {"".join(day_chips[:3])}
        </div>
      </div>

      <div class="wm-surface-sm" style="margin-top:14px; padding:20px 22px;">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span class="display" style="font-size:22px; font-weight:700; color:#F5F4F0;">{t['wk6']}</span>
          <span class="tnum" style="padding:5px 12px; border-radius:10px; background:#0E0E0E; color:#93908A; font-size:16px; font-weight:650;">{t['wk6_tag']}</span>
        </div>
      </div>
    </div>
    """
    bars = [
        (48, "#351D0E", "#93908A"),
        (62, "#7C2D12", "#FDBA74"),
        (78, "#C2410C", "#FDBA74"),
        (94, "#FB923C", "#F5F4F0"),
        (110, "#FDBA74", "#93908A"),
        (54, "#262626", "#93908A"),
    ]
    bar_cols = []
    for lbl, (bh, bg, tc) in zip(t["ramp_weeks"], bars):
        glow = "box-shadow:0 0 18px rgba(251,146,60,0.45);" if bg == "#FB923C" else ""
        bar_cols.append(f"""
        <div style="display:flex; flex-direction:column; align-items:center; gap:8px; flex:1;">
          <div style="width:100%; height:114px; display:flex; align-items:flex-end;">
            <div style="width:100%; height:{bh}px; border-radius:10px; background:{bg}; {glow}"></div>
          </div>
          <span class="tnum" style="font-size:15px; font-weight:700; color:{tc};">{lbl}</span>
        </div>
        """)

    stage = f"""
    <div class="floor-glow" style="left:58%;"></div>
    {phone_frame(phone_inner, style="right:108px; top:38px; transform:rotate(1.8deg);")}

    <div class="float-card" style="left:44px; top:250px; width:360px; padding:22px 24px; transform:rotate(-1.8deg);">
      <div style="font-size:14px; font-weight:700; letter-spacing:0.12em; color:#FB923C; margin-bottom:14px;">{t['ramp_title']}</div>
      <div style="display:flex; align-items:flex-end; gap:12px;">
        {"".join(bar_cols)}
      </div>
    </div>

    <div class="float-card" style="left:40px; bottom:240px; width:390px; padding:22px 24px; transform:rotate(1.4deg);">
      <div style="display:inline-flex; align-items:center; gap:8px; padding:5px 12px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:14px; font-weight:700; letter-spacing:0.06em;">
        {svg_icon("link", 16, "#FB923C", 2.3)}<span>{t['ss_badge']}</span>
      </div>
      <div style="font-size:21px; font-weight:700; color:#F5F4F0; margin-top:10px;">{t['ss_title']}</div>
      <div class="wm-hairline" style="margin:14px 0;"></div>
      <div style="font-size:13px; font-weight:700; letter-spacing:0.09em; color:#93908A;">{t['uni_badge']}</div>
      <div class="tnum" style="font-size:18px; font-weight:650; color:#FDBA74; margin-top:5px;">{t['uni_val']}</div>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=3, glow1_style="top: 300px; right: -80px;")


def slide_04_progress_analytics(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s4"]
    nav = COPY[lang]["nav"]

    heat = [
        "#1A1A1A", "#331D0D", "#7C2D12", "#FB923C", "#1A1A1A", "#C2410C", "#FB923C",
        "#7C2D12", "#FB923C", "#1A1A1A", "#C2410C", "#331D0D", "#FB923C", "#7C2D12",
        "#C2410C", "#FB923C", "#7C2D12", "#1A1A1A", "#FB923C", "#C2410C", "#1A1A1A",
        "#7C2D12", "#FB923C", "#C2410C", "#FB923C", "#7C2D12", "#331D0D", "#FB923C",
    ]
    cells = "".join(f'<div style="aspect-ratio:1; border-radius:9px; background:{c};"></div>' for c in heat)

    muscles_html = []
    for name, sets_lbl, pct in t["muscles"]:
        muscles_html.append(f"""
        <div>
          <div style="display:flex; justify-content:space-between; font-size:19px; margin-bottom:7px;">
            <span style="color:#F5F4F0; font-weight:500;">{name}</span>
            <span class="tnum" style="color:#93908A; font-weight:600;">{sets_lbl}</span>
          </div>
          <div style="height:8px; border-radius:99px; background:#1A1A1A; overflow:hidden;">
            <div style="width:{pct}%; height:100%; border-radius:99px; background:#FB923C;"></div>
          </div>
        </div>
        """)

    phone_inner = f"""
    <div style="padding:18px 28px 0 28px; display:flex; flex-direction:column; flex:1;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <span class="display" style="font-size:42px; font-weight:700; letter-spacing:-0.025em; color:#F5F4F0;">{t['title']}</span>
        {svg_icon("share", 26, "#F5F4F0", 2.0)}
      </div>

      <div style="margin-top:18px; padding:5px; border-radius:999px; background:#1A1A1A; display:grid; grid-template-columns:repeat(3, 1fr);">
        <div style="text-align:center; padding:11px 0; font-size:18px; font-weight:600; color:#93908A;">{t['segs'][0]}</div>
        <div style="text-align:center; padding:11px 0; border-radius:999px; background:#222222; font-size:18px; font-weight:700; color:#F5F4F0;">{t['segs'][1]}</div>
        <div style="text-align:center; padding:11px 0; font-size:18px; font-weight:600; color:#93908A;">{t['segs'][2]}</div>
      </div>

      <div class="wm-hairline" style="margin-top:20px;"></div>
      <div style="display:grid; grid-template-columns:repeat(3, 1fr); gap:12px; padding:18px 0;">
        <div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_workouts']}</div>
          <div class="display tnum" style="font-size:32px; font-weight:700; color:#F5F4F0; margin-top:4px;">148</div>
        </div>
        <div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_streak']}</div>
          <div class="display tnum" style="font-size:32px; font-weight:700; color:#FB923C; margin-top:4px;">18d</div>
        </div>
        <div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_best']}</div>
          <div class="display tnum" style="font-size:32px; font-weight:700; color:#F5F4F0; margin-top:4px;">34d</div>
        </div>
      </div>
      <div class="wm-hairline"></div>

      <div class="wm-surface-sm" style="margin-top:20px; padding:18px 20px;">
        <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px;">
          <span style="font-size:20px; font-weight:700; color:#F5F4F0;">{t['month']}</span>
          <div style="display:flex; gap:5px; align-items:center;">
            <span style="width:12px; height:12px; border-radius:3px; background:#331D0D;"></span>
            <span style="width:12px; height:12px; border-radius:3px; background:#7C2D12;"></span>
            <span style="width:12px; height:12px; border-radius:3px; background:#C2410C;"></span>
            <span style="width:12px; height:12px; border-radius:3px; background:#FB923C;"></span>
          </div>
        </div>
        <div style="display:grid; grid-template-columns:repeat(7, 1fr); gap:8px;">
          {cells}
        </div>
        <div class="tnum" style="margin-top:12px; font-size:16px; color:#93908A;">{t['month_sum']}</div>
      </div>

      <div style="margin-top:24px;">
        <div style="display:flex; align-items:center; justify-content:space-between; margin-bottom:14px;">
          <span style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['muscle_hdr']}</span>
          <div style="display:flex; padding:3px; border-radius:999px; background:#1A1A1A;">
            <span style="padding:4px 12px; border-radius:999px; background:#351D0E; color:#FDBA74; font-size:14px; font-weight:700;">{t['det']}</span>
            <span style="padding:4px 12px; color:#93908A; font-size:14px;">{t['grp']}</span>
          </div>
        </div>
        <div style="display:flex; flex-direction:column; gap:13px;">
          {"".join(muscles_html)}
        </div>
      </div>
    </div>
    {app_bottom_nav(3, nav)}
    """

    stage = f"""
    <div class="floor-glow"></div>
    {phone_frame(phone_inner, style="left:212px; top:48px;")}

    <!-- Pop-out Bodyweight Pill (cleanly above 'Progreso' title, grazing only top-left bezel) -->
    <div class="float-card-subtle" style="left:36px; top:16px; padding:14px 20px; display:flex; align-items:center; gap:12px; transform:rotate(-1.5deg);">
      <div style="width:38px; height:38px; border-radius:11px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("ruler", 20, "#FB923C", 2.1)}
      </div>
      <div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{t['bw_kicker']}</div>
        <div class="tnum" style="font-size:19px; font-weight:700; color:#F5F4F0; margin-top:2px;">{t['bw_val']}</div>
      </div>
    </div>

    <!-- Pop-out e1RM Chart Card (nudged lower-right so muscle rows stay readable) -->
    <div class="float-card" style="right:36px; bottom:128px; width:448px; padding:24px 26px; transform:rotate(1.6deg);">
      <div style="display:flex; align-items:flex-start; justify-content:space-between;">
        <div>
          <div style="font-size:13px; font-weight:700; letter-spacing:0.11em; color:#FDBA74;">{t['chart_kicker']}</div>
          <div class="display tnum" style="font-size:44px; font-weight:700; color:#F5F4F0; margin-top:4px; line-height:1;">{t['chart_val']}</div>
        </div>
        <div class="tnum" style="padding:7px 14px; border-radius:999px; background:#0D2E23; border:1px solid rgba(52,211,153,0.45); font-size:16px; font-weight:700; color:#34D399;">
          {t['chart_badge']}
        </div>
      </div>
      <svg viewBox="0 0 380 120" width="100%" height="120" style="margin-top:16px; overflow:visible;">
        <defs>
          <linearGradient id="areaGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#FB923C" stop-opacity="0.38"/>
            <stop offset="100%" stop-color="#FB923C" stop-opacity="0"/>
          </linearGradient>
        </defs>
        <line x1="0" y1="30" x2="380" y2="30" stroke="rgba(245,244,240,0.06)" stroke-dasharray="4 4"/>
        <line x1="0" y1="70" x2="380" y2="70" stroke="rgba(245,244,240,0.06)" stroke-dasharray="4 4"/>
        <path d="M 10 98 C 75 94, 115 76, 175 68 C 235 60, 285 36, 362 16 L 362 115 L 10 115 Z" fill="url(#areaGrad)"/>
        <path d="M 10 98 C 75 94, 115 76, 175 68 C 235 60, 285 36, 362 16" fill="none" stroke="#FB923C" stroke-width="4.5" stroke-linecap="round"/>
        <circle cx="96" cy="84" r="5" fill="#FDBA74"/>
        <circle cx="175" cy="68" r="5" fill="#FDBA74"/>
        <circle cx="272" cy="44" r="5" fill="#FDBA74"/>
        <circle cx="362" cy="16" r="11" fill="rgba(251,146,60,0.28)"/>
        <circle cx="362" cy="16" r="6" fill="#FB923C" stroke="#F5F4F0" stroke-width="2"/>
      </svg>
      <div style="display:flex; justify-content:space-between; margin-top:4px; font-size:14px; font-weight:600; color:#63605B;">
        <span>{t['chart_months'][0]}</span>
        <span>{t['chart_months'][1]}</span>
        <span>{t['chart_months'][2]}</span>
        <span style="color:#FDBA74;">{t['chart_months'][3]}</span>
      </div>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=4)


def slide_05_gym_tools(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s5"]
    wt = "125,0" if lang == "es" else "125.0"
    p25 = "2,5 kg" if lang == "es" else "2.5 kg"

    # Math verification: 20 kg bar + 2*(25 + 20 + 5 + 2.5) = 20 + 105 = 125 kg exact!
    phone_inner = f"""
    <div style="position:relative; flex:1; display:flex; flex-direction:column;">
      <!-- Clean dimmed underlying workout header (centered so floating cards never leave clipped half-words) -->
      <div style="padding:18px 28px; opacity:0.38;">
        <div style="display:flex; justify-content:space-between; align-items:center;">
          {svg_icon("chevron_down", 24, "#F5F4F0")}
          <span class="tnum" style="font-size:22px; font-weight:700; color:#93908A;">31:08</span>
          {svg_icon("more_vert", 22, "#F5F4F0")}
        </div>
        <div style="display:grid; grid-template-columns:repeat(4, 1fr); gap:6px; margin-top:10px;">
          <div style="height:4.5px; border-radius:99px; background:#FB923C;"></div>
          <div style="height:4.5px; border-radius:99px; background:#FB923C;"></div>
          <div style="height:4.5px; border-radius:99px; background:#262626;"></div>
          <div style="height:4.5px; border-radius:99px; background:#262626;"></div>
        </div>
        <div style="text-align:center; margin-top:96px;">
          <div class="display" style="font-size:32px; font-weight:700; color:#F5F4F0;">{t['bg_ex']}</div>
          <div class="tnum" style="font-size:18px; color:#93908A; margin-top:5px;">{t['bg_target']}</div>
        </div>
      </div>

      <!-- Modal Bottom Sheet (#222222) -->
      <div style="margin-top:auto; background:#222222; border-radius:36px 36px 0 0; padding:18px 28px 34px 28px; box-shadow:0 -24px 60px rgba(0,0,0,0.8); border-top:1px solid rgba(255,255,255,0.08);">
        <div style="width:56px; height:6px; border-radius:99px; background:#63605B; opacity:0.6; margin:0 auto 18px auto;"></div>

        <div style="display:flex; justify-content:space-between; align-items:flex-start;">
          <div>
            <div class="display" style="font-size:31px; font-weight:700; color:#F5F4F0;">{t['sheet_title']}</div>
            <div style="font-size:17px; color:#93908A; margin-top:4px;">{t['sheet_sub']}</div>
          </div>
          {svg_icon("close", 26, "#93908A")}
        </div>

        <div style="margin-top:20px;">
          <div style="font-size:15px; font-weight:600; color:#93908A; margin-bottom:8px;">{t['target_lbl']}</div>
          <div style="display:flex; align-items:center; justify-content:space-between; background:#1A1A1A; border-radius:20px; padding:14px 20px;">
            <div style="width:52px; height:52px; border-radius:50%; background:#262626; display:flex; align-items:center; justify-content:center; font-size:28px;">−</div>
            <div class="display tnum" style="font-size:40px; font-weight:700; color:#F5F4F0;">{wt} <span style="font-size:22px; color:#93908A;">kg</span></div>
            <div style="width:52px; height:52px; border-radius:50%; background:#262626; display:flex; align-items:center; justify-content:center; font-size:28px;">+</div>
          </div>
        </div>

        <div style="margin-top:18px;">
          <div style="font-size:15px; font-weight:600; color:#93908A; margin-bottom:10px;">{t['bar_lbl']}</div>
          <div style="display:flex; gap:10px;">
            <span class="tnum" style="padding:10px 18px; border-radius:99px; background:#351D0E; border:1.5px solid #FB923C; color:#FDBA74; font-size:17px; font-weight:700;">20 kg</span>
            <span class="tnum" style="padding:10px 18px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:17px; font-weight:600;">15 kg</span>
            <span class="tnum" style="padding:10px 18px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:17px; font-weight:600;">10 kg</span>
            <span style="padding:10px 18px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:17px; font-weight:600;">{t['none']}</span>
          </div>
        </div>

        <div class="wm-surface-sm" style="margin-top:20px; padding:22px;">
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['achieved_hdr']}</div>
          <div class="display tnum" style="font-size:46px; font-weight:700; color:#F5F4F0; margin-top:4px;">125 kg</div>

          <div style="display:flex; align-items:center; height:112px; margin-top:18px;">
            <div style="width:68px; height:16px; background:rgba(147,144,138,0.65); border-radius:4px 0 0 4px;"></div>
            <div style="width:14px; height:44px; border-radius:4px; background:#93908A;"></div>
            <div style="width:6px;"></div>
            <div style="width:26px; height:102px; border-radius:7px; background:#DC2626; border:1px solid rgba(255,255,255,0.2);"></div>
            <div style="width:5px;"></div>
            <div style="width:24px; height:96px; border-radius:7px; background:#2563EB; border:1px solid rgba(255,255,255,0.2);"></div>
            <div style="width:5px;"></div>
            <div style="width:18px; height:64px; border-radius:6px; background:#E5E5E0; border:1px solid rgba(0,0,0,0.25);"></div>
            <div style="width:5px;"></div>
            <div style="width:15px; height:52px; border-radius:5px; background:#B91C1C; border:1px solid rgba(255,255,255,0.18);"></div>
            <div style="flex:1; height:14px; background:rgba(147,144,138,0.35); border-radius:0 4px 4px 0; margin-left:4px;"></div>
          </div>

          <div class="wm-hairline" style="margin:18px 0 14px 0;"></div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B; margin-bottom:8px;">{t['per_side_hdr']}</div>
          <div style="display:flex; flex-direction:column; gap:7px; font-size:19px;">
            <div style="display:flex; justify-content:space-between;"><span class="tnum" style="font-weight:700; color:#F5F4F0;">1×  25 kg</span><span style="color:#93908A;">{t['each_side']}</span></div>
            <div style="display:flex; justify-content:space-between;"><span class="tnum" style="font-weight:700; color:#F5F4F0;">1×  20 kg</span><span style="color:#93908A;">{t['each_side']}</span></div>
            <div style="display:flex; justify-content:space-between;"><span class="tnum" style="font-weight:700; color:#F5F4F0;">1×  5 kg</span><span style="color:#93908A;">{t['each_side']}</span></div>
            <div style="display:flex; justify-content:space-between;"><span class="tnum" style="font-weight:700; color:#F5F4F0;">1×  {p25}</span><span style="color:#93908A;">{t['each_side']}</span></div>
          </div>
        </div>

        <div class="wm-pill-cta-mono" style="margin-top:20px;">{t['use_cta']}</div>
      </div>
    </div>
    """

    stage = f"""
    <div class="floor-glow"></div>
    {phone_frame(phone_inner, style="left:222px; top:38px;")}

    <div class="float-card" style="left:36px; top:110px; width:355px; padding:20px 24px; transform:rotate(-2deg);">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['tabata_badge']}</div>
          <div class="display tnum" style="font-size:46px; font-weight:700; color:#F5F4F0; line-height:1.05; margin-top:4px;">00:18</div>
          <div class="tnum" style="font-size:16px; color:#93908A; margin-top:4px;">{t['tabata_phase']}</div>
        </div>
        <svg width="78" height="78" viewBox="0 0 80 80">
          <circle cx="40" cy="40" r="32" fill="none" stroke="#262626" stroke-width="7"/>
          <circle cx="40" cy="40" r="32" fill="none" stroke="#FB923C" stroke-width="7" stroke-linecap="round"
                  stroke-dasharray="201" stroke-dashoffset="32" transform="rotate(-90 40 40)"/>
          <text x="40" y="45" text-anchor="middle" fill="#FDBA74" font-family="Space Grotesk" font-weight="700" font-size="18">6/8</text>
        </svg>
      </div>
    </div>

    <div class="float-card" style="right:36px; top:302px; width:365px; padding:18px 22px; transform:rotate(1.8deg);">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div style="display:flex; align-items:center; gap:10px;">
          <div style="width:36px; height:36px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
            {svg_icon("mic", 20, "#FB923C", 2.2)}
          </div>
          <span style="font-size:14px; font-weight:700; letter-spacing:0.09em; color:#FDBA74;">{t['hf_badge']}</span>
        </div>
        <div style="display:flex; align-items:center; gap:3.5px; height:24px;">
          <span style="width:3.5px; height:10px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:20px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:14px; border-radius:99px; background:#FDBA74;"></span>
          <span style="width:3.5px; height:22px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:11px; border-radius:99px; background:#FDBA74;"></span>
        </div>
      </div>
      <div style="font-size:18px; font-weight:500; color:#F5F4F0; margin-top:10px; line-height:1.3;">{t['hf_line']}</div>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=5)


def slide_06_ai_assistant(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s6"]
    rows_html = "".join(f"""
      <div style="display:flex; justify-content:space-between; align-items:center; padding:12px 14px; border-radius:14px; background:#0E0E0E;">
        <span style="font-size:18px; font-weight:650; color:#F5F4F0;">{ex}</span>
        <span class="tnum" style="font-size:16px; font-weight:600; color:#FDBA74;">{meta}</span>
      </div>
    """ for ex, meta in t["ai_rows"])

    phone_inner = f"""
    <div style="padding:18px 26px 26px 26px; display:flex; flex-direction:column; flex:1;">
      <div style="display:flex; align-items:center; justify-content:space-between; height:52px;">
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("arrow_left", 24, "#F5F4F0")}
          <span class="display" style="font-size:25px; font-weight:700; color:#F5F4F0;">{t['title']}</span>
        </div>
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("plus", 24, "#F5F4F0")}
          {svg_icon("history", 23, "#93908A")}
        </div>
      </div>
      <div class="wm-hairline" style="margin-top:8px;"></div>

      <div style="display:flex; flex-direction:column; gap:16px; margin-top:24px; flex:1;">
        <div style="align-self:flex-end; max-width:84%; padding:18px 22px; border-radius:24px 24px 6px 24px; background:#351D0E; border:1px solid rgba(251,146,60,0.38); font-size:20px; line-height:1.38; color:#F5F4F0; font-weight:500;">
          {t['user_msg']}
        </div>

        <div style="display:flex; flex-direction:column; gap:8px;">
          <div style="align-self:flex-start; display:inline-flex; align-items:center; gap:10px; padding:10px 16px; border-radius:14px; background:#1A1A1A; font-size:17px; color:#93908A; font-weight:550;">
            {svg_icon("check", 18, "#34D399", 2.8)}
            <span>{t['tool_1']}</span>
          </div>
          <div style="align-self:flex-start; display:inline-flex; align-items:center; gap:10px; padding:10px 16px; border-radius:14px; background:#1A1A1A; font-size:17px; color:#93908A; font-weight:550;">
            {svg_icon("check", 18, "#34D399", 2.8)}
            <span>{t['tool_2']}</span>
          </div>
        </div>

        <div class="wm-surface-sm" style="padding:22px;">
          <div style="display:flex; align-items:center; gap:10px; margin-bottom:12px;">
            <div style="width:32px; height:32px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
              {svg_icon("spark", 18, "#FB923C", 2.2)}
            </div>
            <span style="font-size:16px; font-weight:700; color:#FDBA74;">{t['coach_role']}</span>
          </div>
          <div style="font-size:20px; line-height:1.42; color:#F5F4F0;">
            {t['ai_p1']}
          </div>
          <div style="display:flex; flex-direction:column; gap:8px; margin-top:16px;">
            {rows_html}
          </div>
        </div>
      </div>

      <div style="margin-top:auto; display:flex; align-items:center; gap:12px; padding-bottom:10px;">
        <div style="flex:1; height:64px; border-radius:999px; background:#1A1A1A; border:1px solid #262626; display:flex; align-items:center; padding:0 22px; font-size:18px; color:#63605B;">
          {t['input_ph']}
        </div>
        <div style="width:64px; height:64px; border-radius:50%; background:#FB923C; display:flex; align-items:center; justify-content:center; box-shadow:0 8px 24px rgba(251,146,60,0.35);">
          {svg_icon("send", 24, "#231002", 2.2)}
        </div>
      </div>
    </div>
    """

    stage = f"""
    <div class="floor-glow"></div>
    {phone_frame(phone_inner, style="left:222px; top:48px;")}

    <!-- Top-left pill cleanly above the chat header (only touching top-left bezel) -->
    <div class="float-card" style="left:38px; top:14px; padding:15px 22px; display:flex; align-items:center; gap:12px; transform:rotate(-1.8deg);">
      <div style="width:40px; height:40px; border-radius:12px; background:linear-gradient(135deg,#FB923C,#C2410C); display:flex; align-items:center; justify-content:center;">
        {svg_icon("spark", 22, "#231002", 2.3)}
      </div>
      <span style="font-size:20px; font-weight:700; color:#F5F4F0;">{t['f_tools']}</span>
    </div>

    <!-- Both lower floating pills sit cleanly in the open chat whitespace BELOW the Assistant Card -->
    <div class="float-card-subtle" style="right:36px; bottom:330px; padding:15px 22px; display:flex; align-items:center; gap:12px; transform:rotate(1.6deg);">
      <div style="width:38px; height:38px; border-radius:11px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("lock", 20, "#FB923C", 2.2)}
      </div>
      <span style="font-size:18px; font-weight:650; color:#F5F4F0;">{t['f_byok']}</span>
    </div>

    <div class="float-card" style="left:40px; bottom:215px; padding:15px 22px; display:flex; align-items:center; gap:12px; transform:rotate(-1.4deg);">
      <div style="width:38px; height:38px; border-radius:11px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("bolt", 20, "#FB923C", 2.2)}
      </div>
      <span style="font-size:19px; font-weight:650; color:#F5F4F0;">{t['f_act']}</span>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=6)


def slide_07_coaching_sync(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s7"]
    clients_html = []
    for init, name, sub, active in t["clients"]:
        dot = '<span style="width:10px; height:10px; border-radius:50%; background:#34D399; box-shadow:0 0 10px #34D399;"></span>' if active else ""
        clients_html.append(f"""
        <div class="wm-surface-sm" style="padding:20px 22px; display:flex; align-items:center; gap:16px;">
          <div style="width:62px; height:62px; border-radius:50%; background:#351D0E; border:1px solid rgba(251,146,60,0.35); display:flex; align-items:center; justify-content:center; font-family:'Space Grotesk'; font-size:26px; font-weight:700; color:#FB923C; flex-shrink:0;">
            {init}
          </div>
          <div style="flex:1; min-width:0;">
            <div style="display:flex; align-items:center; gap:10px;">
              <span style="font-size:23px; font-weight:700; color:#F5F4F0;">{name}</span>
              {dot}
            </div>
            <div style="font-size:17px; color:#93908A; margin-top:4px;">{sub}</div>
          </div>
          {svg_icon("chevron_right", 22, "#63605B")}
        </div>
        """)

    stats_html = "".join(f"""
      <div style="background:#0E0E0E; border-radius:14px; padding:13px 14px; flex:1; white-space:nowrap;">
        <div class="display tnum" style="font-size:21px; font-weight:700; color:#F5F4F0;">{val}</div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.08em; color:#63605B; margin-top:4px;">{lbl}</div>
      </div>
    """ for val, lbl in t["report_stats"])

    phone_inner = f"""
    <div style="padding:18px 28px 0 28px; display:flex; flex-direction:column; flex:1;">
      <div style="display:flex; align-items:flex-start; justify-content:space-between;">
        <div>
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['kicker']}</div>
          <div class="display" style="font-size:40px; font-weight:700; color:#F5F4F0; margin-top:3px;">{t['title']}</div>
        </div>
        <div style="display:flex; align-items:center; gap:10px;">
          <span style="padding:8px 16px; border-radius:99px; background:#1A1A1A; font-size:17px; font-weight:600; color:#F5F4F0;">{t['athlete_chip']}</span>
          {svg_icon("refresh", 22, "#93908A")}
        </div>
      </div>

      <div style="display:flex; flex-direction:column; gap:14px; margin-top:26px;">
        {"".join(clients_html)}
      </div>

      <div class="wm-surface-sm" style="margin-top:22px; padding:20px 22px; border:1px solid rgba(251,146,60,0.22);">
        <div style="display:flex; justify-content:space-between; align-items:center;">
          <span style="font-size:14px; font-weight:700; letter-spacing:0.09em; color:#FB923C;">{t['note_hdr']}</span>
          <span style="font-size:15px; color:#63605B;">{t['note_sub']}</span>
        </div>
        <div style="font-size:19px; line-height:1.4; color:#F5F4F0; margin-top:10px;">
          {t['note_body']}
        </div>
      </div>
    </div>

    <div style="margin-top:auto; border-top:1px solid #262626; background:#0E0E0E; padding:12px 48px 26px 48px; display:grid; grid-template-columns:1fr 1fr;">
      <div class="nav-item active">{svg_icon("groups", 28, "#FB923C")}<span>{t['c_nav'][0]}</span></div>
      <div class="nav-item">{svg_icon("mail", 28, "#63605B")}<span>{t['c_nav'][1]}</span></div>
    </div>
    """

    stage = f"""
    <div class="floor-glow" style="left:41%;"></div>
    {phone_frame(phone_inner, style="left:108px; top:38px; transform:rotate(-1.8deg);")}

    <div class="float-card" style="right:36px; top:220px; width:392px; padding:20px 22px; transform:rotate(1.8deg);">
      <div style="display:flex; align-items:center; gap:12px;">
        <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
          {svg_icon("cloud_sync", 22, "#FB923C", 2.2)}
        </div>
        <div>
          <div style="display:flex; align-items:center; gap:8px;">
            <span style="width:8px; height:8px; border-radius:50%; background:#34D399; box-shadow:0 0 8px #34D399;"></span>
            <span style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['sync_badge']}</span>
          </div>
          <div style="font-size:18px; font-weight:650; color:#F5F4F0; margin-top:3px; white-space:nowrap;">{t['sync_sub']}</div>
        </div>
      </div>
    </div>

    <div class="float-card" style="right:34px; bottom:240px; width:462px; padding:24px; transform:rotate(2deg);">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <span style="font-size:13px; font-weight:700; letter-spacing:0.11em; color:#FB923C;">{t['report_tag']}</span>
        {svg_icon("pdf", 22, "#FDBA74")}
      </div>
      <div class="display" style="font-size:28px; font-weight:700; color:#F5F4F0; margin-top:8px;">{t['report_title']}</div>
      <div style="display:flex; gap:10px; margin-top:16px;">
        {stats_html}
      </div>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=7, glow1_style="top: 300px; left: 32%;")


def slide_08_themes_offline(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s8"]
    nav = COPY[lang]["nav"]

    left_inner = f"""
    <div style="padding:20px 26px 0 26px; display:flex; flex-direction:column; flex:1;">
      <div class="display" style="font-size:36px; font-weight:700; color:#161615;">Routine Manager</div>
      <div style="margin-top:22px; background:#F1EFEA; border-radius:26px; padding:24px;">
        <div style="font-size:15px; font-weight:700; letter-spacing:0.10em; color:#C2410C;">{t['light_badge']}</div>
        <div class="display" style="font-size:34px; font-weight:700; color:#161615; margin-top:10px;">6 × 22 {t['center_sets'].split()[-1]}</div>
        <div style="margin-top:22px; height:74px; border-radius:999px; background:#161615; color:#FAF9F7; display:flex; align-items:center; justify-content:center; font-size:21px; font-weight:700;">
          {t['light_cta']}
        </div>
      </div>
      <div style="margin-top:22px; height:1px; background:#E6E3DC;"></div>
      <div style="padding:18px 0; font-size:20px; font-weight:650; color:#161615;">{t['light_r1']}</div>
      <div style="height:1px; background:#E6E3DC;"></div>
      <div style="padding:18px 0; font-size:20px; font-weight:650; color:#161615;">{t['light_r2']}</div>
    </div>
    {app_bottom_nav(0, nav)}
    """

    right_inner = f"""
    <div style="padding:20px 26px 0 26px; display:flex; flex-direction:column; flex:1;">
      <div class="display" style="font-size:38px; font-weight:700; color:#F5F4F0;">{t['right_title']}</div>
      <div class="wm-surface-sm" style="margin-top:24px; padding:24px;">
        <div style="font-size:15px; font-weight:700; letter-spacing:0.10em; color:#60A5FA;">{t['right_sub']}</div>
        <div class="display tnum" style="font-size:48px; font-weight:700; color:#F5F4F0; margin-top:8px;">{t['right_metric']}</div>
        <svg viewBox="0 0 320 110" width="100%" height="110" style="margin-top:18px;">
          <path d="M 8 92 C 80 88, 140 60, 210 48 C 260 40, 290 22, 312 12" fill="none" stroke="#60A5FA" stroke-width="5" stroke-linecap="round"/>
          <circle cx="312" cy="12" r="7" fill="#60A5FA"/>
        </svg>
      </div>
      <div style="display:grid; grid-template-columns:repeat(7, 1fr); gap:8px; margin-top:22px;">
        <div style="aspect-ratio:1; border-radius:7px; background:#17253D;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#315FA3;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#60A5FA;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#1E3A63;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#60A5FA;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#315FA3;"></div>
        <div style="aspect-ratio:1; border-radius:7px; background:#60A5FA;"></div>
      </div>
    </div>
    {app_bottom_nav(3, nav, cobalt=True)}
    """

    center_muscles_html = "".join(f"""
      <div>
        <div style="display:flex; justify-content:space-between; font-size:17px; margin-bottom:6px;">
          <span style="color:#F5F4F0; font-weight:550;">{m_name}</span>
          <span class="tnum" style="color:#93908A; font-weight:600;">{m_sets}</span>
        </div>
        <div style="height:6px; border-radius:99px; background:#1A1A1A; overflow:hidden;">
          <div style="width:{m_pct}%; height:100%; border-radius:99px; background:#FB923C;"></div>
        </div>
      </div>
    """ for m_name, m_sets, m_pct in t["center_muscles"])

    center_inner = f"""
    <div style="padding:24px 30px 30px 30px; display:flex; flex-direction:column; flex:1; justify-content:space-between;">
      <div>
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <div style="width:68px; height:68px; border-radius:20px; background:linear-gradient(145deg,#261811,#161210); border:1.5px solid rgba(251,146,60,0.45); display:flex; align-items:center; justify-content:center; box-shadow:0 8px 24px rgba(251,146,60,0.2);">
            <img src="{icon_chalk}" style="width:42px; height:42px; object-fit:contain;" />
          </div>
          <span style="padding:8px 16px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:15px; font-weight:700; letter-spacing:0.09em;">{t['center_badge']}</span>
        </div>

        <div class="display" style="font-size:44px; font-weight:700; color:#F5F4F0; margin-top:26px; letter-spacing:-0.025em;">{t['center_title']}</div>

        <div class="wm-surface" style="margin-top:24px; padding:26px; border:1px solid rgba(251,146,60,0.28);">
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['center_vol_lbl']}</div>
          <div class="display tnum" style="font-size:56px; font-weight:700; color:#FB923C; margin-top:6px;">{t['center_vol']}</div>
          <div style="display:flex; gap:24px; margin-top:18px; font-size:21px; font-weight:600; color:#F5F4F0;">
            <span class="tnum">54 min</span>
            <span style="color:#63605B;">·</span>
            <span class="tnum">{t['center_sets']}</span>
          </div>
        </div>

        <div style="margin-top:18px; padding:18px 22px; border-radius:22px; background:#0D2E23; border:1px solid rgba(52,211,153,0.35); display:flex; align-items:center; gap:14px;">
          {svg_icon("trophy", 26, "#34D399", 2.2)}
          <span style="font-size:20px; font-weight:700; color:#34D399;">{t['center_prs']}</span>
        </div>

        <div style="margin-top:26px;">
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#63605B; margin-bottom:14px;">{t['center_muscles_hdr']}</div>
          <div style="display:flex; flex-direction:column; gap:13px;">
            {center_muscles_html}
          </div>
        </div>
      </div>

      <div class="wm-pill-cta-orange" style="margin-bottom:14px;">
        {svg_icon("check", 24, "#231002", 2.8)}
        <span>Routine Manager</span>
      </div>
    </div>
    """

    swatches = []
    for name, hx, sel in t["palettes"]:
        ring = "box-shadow:0 0 0 3px #181412, 0 0 0 6px #FB923C, 0 0 20px rgba(251,146,60,0.5);" if sel else ""
        swatches.append(f"""
        <div style="display:flex; flex-direction:column; align-items:center; gap:9px;">
          <div style="width:42px; height:42px; border-radius:50%; background:{hx}; {ring}"></div>
          <span style="font-size:16px; font-weight:{'700' if sel else '550'}; color:{'#F5F4F0' if sel else '#93908A'};">{name}</span>
        </div>
        """)

    trust_icons = ["bolt", "shield_off", "package"]
    trust_pills = "".join(f"""
      <div style="padding:11px 18px; border-radius:99px; background:rgba(255,255,255,0.05); border:1px solid rgba(255,255,255,0.12); display:flex; align-items:center; gap:9px; font-size:18px; font-weight:650; color:#F5F4F0;">
        {svg_icon(ic, 19, "#FB923C", 2.2)}<span>{lbl}</span>
      </div>
    """ for ic, lbl in zip(trust_icons, t["trust"]))

    stage = f"""
    <div class="floor-glow" style="bottom:280px; width:820px;"></div>
    {phone_frame(left_inner, light=True, show_buttons=False, style="left:50%; top:120px; transform:translateX(-50%) translateX(-230px) rotate(-9deg) scale(0.68); transform-origin:top center; opacity:0.94;")}
    {phone_frame(right_inner, show_buttons=False, style="left:50%; top:120px; transform:translateX(-50%) translateX(230px) rotate(9deg) scale(0.68); transform-origin:top center; opacity:0.94;")}
    {phone_frame(center_inner, style="left:50%; top:46px; transform:translateX(-50%) scale(0.76); transform-origin:top center; z-index:28;")}

    <div class="float-card" style="left:56px; right:56px; bottom:48px; padding:26px 32px; display:flex; flex-direction:column; align-items:center; gap:22px; z-index:40;">
      <div style="width:100%; display:flex; justify-content:space-around;">
        {"".join(swatches)}
      </div>
      <div class="wm-hairline" style="background:rgba(245,244,240,0.09);"></div>
      <div style="display:flex; flex-wrap:wrap; justify-content:center; gap:12px;">
        {trust_pills}
      </div>
    </div>
    """
    return wrap_slide_html(t["eyebrow"], t["headline"], t["sub"], stage, variant=8)


def build_feature_graphic(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["fg"]
    wt = "82,5" if lang == "es" else "82.5"
    e1rm = "108,5 kg" if lang == "es" else "108.5 kg"
    chips = "".join(f'<span style="padding:8px 15px; border-radius:99px; background:rgba(251,146,60,0.12); border:1px solid rgba(251,146,60,0.34); font-size:15px; font-weight:650; color:#FDBA74;">{c}</span>' for c in t["chips"])

    return f"""<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<style>{BASE_CSS}
.fg-canvas {{
  position: relative;
  width: 1024px;
  height: 500px;
  overflow: hidden;
  background: radial-gradient(95% 110% at 85% 45%, #23130A 0%, #100C0A 45%, #070606 100%);
}}
</style>
</head>
<body>
  <div class="fg-canvas">
    <div class="bg-grid" style="background-size:48px 48px;"></div>
    <div style="position:absolute; right:-90px; top:-80px; width:560px; height:560px; border-radius:50%; background:radial-gradient(circle, rgba(251,146,60,0.28) 0%, rgba(194,65,12,0.12) 48%, transparent 72%); filter:blur(24px);"></div>

    <!-- Left Content Zone -->
    <div style="position:relative; z-index:20; width:545px; height:100%; padding:42px 0 42px 58px; display:flex; flex-direction:column; justify-content:center;">
      <div style="display:flex; align-items:center; gap:16px;">
        <div style="width:64px; height:64px; border-radius:18px; background:linear-gradient(145deg,#271810,#15110F); border:1.5px solid rgba(251,146,60,0.48); display:flex; align-items:center; justify-content:center; box-shadow:0 10px 26px rgba(251,146,60,0.22);">
          <img src="{icon_chalk}" style="width:40px; height:40px; object-fit:contain;" />
        </div>
        <span style="font-size:15px; font-weight:700; letter-spacing:0.15em; color:#FDBA74;">ROUTINE MANAGER</span>
      </div>

      <h1 class="display" style="margin-top:22px; font-size:46px; font-weight:700; line-height:1.06; letter-spacing:-0.03em; color:#F5F4F0;">
        {t['headline']}
      </h1>

      <div style="display:flex; gap:10px; margin-top:24px;">
        {chips}
      </div>
    </div>

    <!-- Back Phone: Progress Heatmap + Curve (cleanly clear of PR badge) -->
    <div style="position:absolute; right:34px; top:32px; width:256px; height:490px; border-radius:36px; padding:8px; background:linear-gradient(150deg,#3D3631,#181615); transform:rotate(8deg); box-shadow:0 32px 68px rgba(0,0,0,0.85);">
      <div style="width:100%; height:100%; border-radius:28px; background:#0E0E0E; padding:20px 18px; overflow:hidden;">
        <div class="tnum" style="font-size:14px; font-weight:700; color:#FDBA74; letter-spacing:0.06em; text-align:right;">e1RM · {e1rm}</div>
        <svg viewBox="0 0 210 75" width="100%" height="75" style="margin-top:12px;">
          <path d="M 4 64 C 55 58, 95 45, 135 34 C 170 25, 190 14, 204 8" fill="none" stroke="#FB923C" stroke-width="3.5" stroke-linecap="round"/>
          <circle cx="204" cy="8" r="5" fill="#FB923C"/>
        </svg>
        <div style="display:grid; grid-template-columns:repeat(7,1fr); gap:5px; margin-top:16px;">
          <div style="aspect-ratio:1; border-radius:4px; background:#331D0D;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#C2410C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#1A1A1A;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#7C2D12;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#C2410C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#7C2D12;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#C2410C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#331D0D;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
          <div style="aspect-ratio:1; border-radius:4px; background:#FB923C;"></div>
        </div>
      </div>
    </div>

    <!-- Front Hero Phone: Active Workout (CTA cleanly visible with breathing room) -->
    <div style="position:absolute; right:202px; top:20px; width:276px; height:495px; border-radius:38px; padding:9px; background:linear-gradient(148deg,#4E463F,#171514); transform:rotate(-6deg); box-shadow:0 36px 76px rgba(0,0,0,0.9), 0 0 48px rgba(251,146,60,0.22);">
      <div style="width:100%; height:100%; border-radius:30px; background:#0E0E0E; padding:18px 18px 20px 18px; display:flex; flex-direction:column; justify-content:space-between; overflow:hidden;">
        <div>
          <div style="display:grid; grid-template-columns:repeat(4,1fr); gap:5px;">
            <div style="height:4px; border-radius:99px; background:#FB923C;"></div>
            <div style="height:4px; border-radius:99px; background:#FB923C;"></div>
            <div style="height:4px; border-radius:99px; background:#262626;"></div>
            <div style="height:4px; border-radius:99px; background:#262626;"></div>
          </div>
          <div class="display" style="font-size:21px; font-weight:700; color:#F5F4F0; margin-top:12px;">{t['ex']}</div>
          <div class="tnum" style="font-size:12px; color:#93908A; margin-top:2px;">{t['target']}</div>

          <!-- Compact Set Pill Strip -->
          <div style="display:flex; gap:6px; margin-top:12px;">
            <span style="padding:4px 9px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:11px; font-weight:700;">✓ 1</span>
            <span style="padding:4px 9px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:11px; font-weight:700;">✓ 2</span>
            <span style="padding:4px 12px; border-radius:99px; background:#FB923C; color:#231002; font-size:11px; font-weight:800;">{t['set_active']}</span>
            <span style="padding:4px 9px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:11px; font-weight:600;">4</span>
          </div>

          <div style="display:flex; justify-content:space-around; align-items:center; margin-top:20px;">
            <div style="text-align:center;">
              <div style="font-size:10px; color:#63605B; font-weight:700;">KG</div>
              <div class="display tnum" style="font-size:38px; font-weight:700; color:#F5F4F0;">{wt}</div>
            </div>
            <div style="width:1px; height:36px; background:#262626;"></div>
            <div style="text-align:center;">
              <div style="font-size:10px; color:#63605B; font-weight:700;">REPS</div>
              <div class="display tnum" style="font-size:38px; font-weight:700; color:#F5F4F0;">6</div>
            </div>
          </div>
        </div>

        <div style="display:flex; flex-direction:column; gap:10px; padding-bottom:24px;">
          <div style="background:#1A1A1A; border-radius:14px; padding:10px 14px; display:flex; justify-content:space-between; align-items:center;">
            <span style="font-size:13px; font-weight:650; color:#FB923C;">{t['rest']}</span>
            <span class="display tnum" style="font-size:22px; font-weight:700; color:#F5F4F0;">01:45</span>
          </div>
          <div style="height:42px; border-radius:99px; background:#FB923C; color:#231002; display:flex; align-items:center; justify-content:center; font-size:14px; font-weight:700;">
            {t['cta']}
          </div>
        </div>
      </div>
    </div>

    <!-- 3D Wear OS Smartwatch Companion (foreground lower-right) -->
    {wear_watch_3d_mockup(lang, size=168, style="right:26px; bottom:18px; transform:rotate(7deg); z-index:30;", show_badge=False)}

    <!-- Floating PR Badge cleanly placed in open upper-center studio space (zero overlap with CTA) -->
    <div class="float-card" style="left:368px; top:42px; padding:9px 15px; border-radius:16px; display:flex; align-items:center; gap:8px; transform:rotate(-3deg); z-index:32;">
      {svg_icon("trophy", 18, "#FB923C", 2.3)}
      <span class="tnum" style="font-size:15px; font-weight:700; color:#F5F4F0;">{t['pr']}</span>
    </div>
  </div>
</body>
</html>"""


TABLET_CSS = BASE_CSS + """
.t-canvas {
  position: relative;
  width: 1920px;
  height: 1080px;
  overflow: hidden;
  display: flex;
  align-items: stretch;
  background: radial-gradient(92% 110% at 72% 48%, #1C120C 0%, #0D0A09 48%, #070606 100%);
}
.t-bg-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(to right, rgba(245, 244, 240, 0.03) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(245, 244, 240, 0.03) 1px, transparent 1px);
  background-size: 64px 64px;
  mask-image: radial-gradient(ellipse 90% 88% at 58% 50%, rgba(0,0,0,0.95) 0%, transparent 100%);
  pointer-events: none;
}
.t-left {
  position: relative;
  z-index: 30;
  width: 670px;
  flex-shrink: 0;
  padding: 68px 26px 68px 72px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.t-headline {
  margin-top: 22px;
  font-family: 'Space Grotesk', sans-serif;
  font-size: 66px;
  font-weight: 700;
  line-height: 1.05;
  letter-spacing: -0.038em;
  color: #F5F4F0;
}
.t-subtitle {
  margin-top: 18px;
  font-size: 25px;
  font-weight: 450;
  line-height: 1.38;
  color: #A8A59E;
  max-width: 560px;
}
.t-cards {
  margin-top: 34px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.t-glass {
  border-radius: 22px;
  background: rgba(22, 18, 16, 0.88);
  backdrop-filter: blur(20px);
  border: 1.5px solid rgba(251, 146, 60, 0.36);
  box-shadow:
    0 22px 48px rgba(0, 0, 0, 0.72),
    0 0 30px rgba(251, 146, 60, 0.14),
    inset 0 1px 0 rgba(255, 244, 232, 0.10);
}
.t-glass-subtle {
  border-radius: 20px;
  background: rgba(22, 19, 17, 0.90);
  backdrop-filter: blur(18px);
  border: 1.5px solid rgba(245, 244, 240, 0.15);
  box-shadow: 0 18px 42px rgba(0, 0, 0, 0.68), inset 0 1px 0 rgba(255, 255, 255, 0.08);
}
.t-right {
  position: relative;
  z-index: 20;
  flex: 1;
  padding: 58px 66px 58px 18px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.t-floor-glow {
  position: absolute;
  left: 52%;
  bottom: 58px;
  transform: translateX(-50%);
  width: 980px;
  height: 110px;
  border-radius: 50%;
  background: radial-gradient(ellipse at center, rgba(251, 146, 60, 0.28) 0%, rgba(194, 65, 12, 0.12) 48%, transparent 74%);
  filter: blur(26px);
  pointer-events: none;
}

/* Landscape Android Tablet Frame */
.tablet-chassis {
  position: relative;
  width: 1136px;
  height: 758px;
  padding: 13px;
  border-radius: 46px;
  background: linear-gradient(148deg, #4B443E 0%, #24211F 26%, #141312 68%, #342B24 100%);
  box-shadow:
    0 52px 115px rgba(0, 0, 0, 0.88),
    0 18px 44px rgba(0, 0, 0, 0.65),
    0 0 88px rgba(251, 146, 60, 0.16),
    inset 0 1.5px 1.5px rgba(255, 224, 198, 0.26),
    inset 0 -1.5px 2px rgba(251, 146, 60, 0.14);
}
.tablet-chassis.light-frame {
  background: linear-gradient(148deg, #E2DED6 0%, #B8B2A8 35%, #9B958C 72%, #D4CFC6 100%);
  box-shadow:
    0 44px 90px rgba(0, 0, 0, 0.78),
    inset 0 1.5px 1.5px rgba(255, 255, 255, 0.7);
}
.tablet-btn-top-1 {
  position: absolute;
  top: -4px;
  left: 165px;
  width: 68px;
  height: 4px;
  border-radius: 3px 3px 0 0;
  background: linear-gradient(90deg, #524A43, #2A2522);
}
.tablet-btn-top-2 {
  position: absolute;
  top: -4px;
  left: 248px;
  width: 110px;
  height: 4px;
  border-radius: 3px 3px 0 0;
  background: linear-gradient(90deg, #4B433D, #25211E);
}
.tablet-bezel {
  position: relative;
  width: 100%;
  height: 100%;
  padding: 5px;
  border-radius: 34px;
  background: #070707;
}
.tablet-screen {
  position: relative;
  width: 100%;
  height: 100%;
  border-radius: 30px;
  overflow: hidden;
  background: #0E0E0E;
  display: flex;
  flex-direction: column;
}
.tablet-screen.light {
  background: #FAF9F7;
  color: #161615;
}
.tablet-camera {
  position: absolute;
  top: 12px;
  left: 50%;
  transform: translateX(-50%);
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: #040404;
  box-shadow: inset 0 0 0 1.5px #19191B, 0 0 0 1px rgba(255,255,255,0.06);
  z-index: 40;
}
.tablet-status-bar {
  height: 38px;
  padding: 10px 26px 0 26px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 16px;
  font-weight: 600;
  color: #F5F4F0;
  flex-shrink: 0;
  z-index: 30;
}
.tablet-screen.light .tablet-status-bar {
  color: #161615;
}
.tablet-gesture-bar {
  position: absolute;
  bottom: 9px;
  left: 50%;
  transform: translateX(-50%);
  width: 210px;
  height: 5px;
  border-radius: 99px;
  background: rgba(245, 244, 240, 0.30);
  z-index: 40;
}
.tablet-screen.light .tablet-gesture-bar {
  background: rgba(22, 22, 21, 0.22);
}
.tablet-pane-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 360px 1fr;
}
.tablet-rail-nav {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 26px 14px 26px;
  border-top: 1px solid #262626;
  height: 54px;
  flex-shrink: 0;
}
"""


TABLET_EXTRA = {
    "es": {
        "exercises_hdr": "SESIÓN ACTUAL · 5 EJERCICIOS",
        "ex_list": [
            ("Press de banca", "2/4 series", True),
            ("Press inclinado mancuernas", "0/3 series", False),
            ("Aperturas en polea", "0/3 series", False),
            ("Fondos lastrados", "0/3 series", False),
            ("Extensión tríceps cuerda", "0/3 series", False),
        ],
        "done_tag": "HECHO",
        "active_tag": "EN CURSO",
        "today_hdr": "HOY · TORSO A",
        "tablet_nav": ["Inicio", "Rutinas", "Ejercicios", "Progreso"],
        "sync_card_title": "Copia y sincronización en nube",
        "sync_card_sub": "Outbox offline + Realtime · Supabase",
    },
    "en": {
        "exercises_hdr": "CURRENT SESSION · 5 EXERCISES",
        "ex_list": [
            ("Bench Press", "2/4 sets", True),
            ("Incline Dumbbell Press", "0/3 sets", False),
            ("Cable Flyes", "0/3 sets", False),
            ("Weighted Dips", "0/3 sets", False),
            ("Rope Triceps Pushdown", "0/3 sets", False),
        ],
        "done_tag": "DONE",
        "active_tag": "ACTIVE",
        "today_hdr": "TODAY · UPPER A",
        "tablet_nav": ["Home", "Routines", "Exercises", "Progress"],
        "sync_card_title": "Cloud Sync & Backups",
        "sync_card_sub": "Offline outbox + Realtime · Supabase",
    },
}


def tablet_status_bar_html(light: bool = False, lang: str = "es") -> str:
    ink = "#161615" if light else "#F5F4F0"
    date_lbl = "Thu, Dec 4" if lang == "en" else "Jue 4 dic"
    return f"""
    <div class="tablet-status-bar">
      <span class="tnum">9:41 · {date_lbl}</span>
      <div class="status-icons">
        <span style="font-size:14px;font-weight:700;">Wi-Fi</span>
        <svg width="24" height="13" viewBox="0 0 28 15" fill="none">
          <rect x="1" y="1.5" width="22" height="12" rx="3.5" stroke="{ink}" stroke-width="1.6"/>
          <rect x="3.5" y="4" width="17" height="7" rx="1.8" fill="#FB923C"/>
          <rect x="24.5" y="5" width="2.5" height="5" rx="1" fill="{ink}" opacity="0.7"/>
        </svg>
      </div>
    </div>
    """


def tablet_frame(inner_html: str, style: str = "", light: bool = False, show_buttons: bool = True, lang: str = "es") -> str:
    frame_cls = "tablet-chassis light-frame" if light else "tablet-chassis"
    screen_cls = "tablet-screen light" if light else "tablet-screen"
    btns = '<div class="tablet-btn-top-1"></div><div class="tablet-btn-top-2"></div>' if show_buttons else ""
    return f"""
    <div style="{style}">
      <div class="{frame_cls}">
        {btns}
        <div class="tablet-bezel">
          <div class="{screen_cls}">
            <div class="tablet-camera"></div>
            {tablet_status_bar_html(light=light, lang=lang)}
            {inner_html}
            <div class="tablet-gesture-bar"></div>
          </div>
        </div>
      </div>
    </div>
    """


def tablet_ribbon_svg(variant: int) -> str:
    y1 = 220 + (variant % 4) * 90
    y2 = 760 - (variant % 3) * 110
    return f"""
    <svg class="bg-ribbon" viewBox="0 0 1920 1080" fill="none" preserveAspectRatio="none">
      <defs>
        <linearGradient id="tEmberLine" x1="0" y1="0" x2="1920" y2="600" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#9A3412" stop-opacity="0"/>
          <stop offset="30%" stop-color="#FB923C" stop-opacity="0.46"/>
          <stop offset="70%" stop-color="#FDBA74" stop-opacity="0.58"/>
          <stop offset="100%" stop-color="#C2410C" stop-opacity="0"/>
        </linearGradient>
        <linearGradient id="tEmberSoft" x1="0" y1="0" x2="1920" y2="0" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#FB923C" stop-opacity="0"/>
          <stop offset="50%" stop-color="#FB923C" stop-opacity="0.16"/>
          <stop offset="100%" stop-color="#FB923C" stop-opacity="0"/>
        </linearGradient>
      </defs>
      <path d="M -80 {y1} C 480 {y1 + 260}, 1180 {y2 - 220}, 2000 {y2}" stroke="url(#tEmberSoft)" stroke-width="58" stroke-linecap="round"/>
      <path d="M -80 {y1} C 480 {y1 + 260}, 1180 {y2 - 220}, 2000 {y2}" stroke="url(#tEmberLine)" stroke-width="2.5" stroke-linecap="round"/>
    </svg>
    """


def wrap_tablet_html(
    eyebrow: str,
    headline_html: str,
    subtitle: str,
    left_cards_html: str,
    right_stage_html: str,
    variant: int = 1,
) -> str:
    return f"""<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<style>{TABLET_CSS}</style>
</head>
<body>
  <div class="t-canvas">
    <div class="t-bg-grid"></div>
    <div class="bg-glow-1" style="right:-120px; top:-160px; width:1080px; height:1080px;"></div>
    <div class="bg-glow-2" style="left:160px; bottom:-240px; width:820px; height:820px;"></div>
    {tablet_ribbon_svg(variant)}
    <svg class="noise-overlay" viewBox="0 0 1920 1080">
      <filter id="tn"><feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="3" stitchTiles="stitch"/></filter>
      <rect width="1920" height="1080" filter="url(#tn)"/>
    </svg>

    <aside class="t-left">
      <div class="eyebrow-pill" style="align-self:flex-start;"><span class="eyebrow-dot"></span>{html.escape(eyebrow)}</div>
      <h1 class="t-headline">{headline_html}</h1>
      <p class="t-subtitle">{html.escape(subtitle)}</p>
      {f'<div class="t-cards">{left_cards_html}</div>' if left_cards_html else ''}
    </aside>

    <main class="t-right">
      <div class="t-floor-glow"></div>
      {right_stage_html}
    </main>
  </div>
</body>
</html>"""


def t_slide_01_active_workout(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s1"]
    te = TABLET_EXTRA[lang]
    wt = "82,5" if lang == "es" else "82.5"

    ex_rows = []
    for idx, (ex_n, sets_lbl, active) in enumerate(te["ex_list"]):
        bg = "#1A1A1A" if active else "transparent"
        border = "border:1px solid rgba(251,146,60,0.42);" if active else "border-bottom:1px solid #1E1E1E;"
        num_bg = "#FB923C" if active else "#1A1A1A"
        num_col = "#231002" if active else "#93908A"
        ex_rows.append(f"""
        <div style="display:flex; align-items:center; gap:12px; padding:14px 16px; border-radius:16px; background:{bg}; {border}">
          <div class="tnum" style="width:32px; height:32px; border-radius:50%; background:{num_bg}; color:{num_col}; display:flex; align-items:center; justify-content:center; font-size:15px; font-weight:800; flex-shrink:0;">{idx + 1}</div>
          <div style="flex:1; min-width:0;">
            <div style="font-size:17px; font-weight:{'700' if active else '600'}; color:{'#F5F4F0' if active else '#D1CFC9'}; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;">{ex_n}</div>
            <div class="tnum" style="font-size:14px; color:{'#FDBA74' if active else '#63605B'}; margin-top:2px;">{sets_lbl}</div>
          </div>
        </div>
        """)

    left_cards = f"""
    <div class="t-glass" style="padding:18px 22px; display:flex; align-items:center; gap:16px;">
      <div style="width:50px; height:50px; border-radius:14px; background:linear-gradient(135deg,#FB923C,#C2410C); display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("trophy", 26, "#231002", 2.2)}
      </div>
      <div style="flex:1;">
        <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['pr_kicker']}</div>
        <div style="display:flex; align-items:baseline; gap:12px; margin-top:2px;">
          <span class="display tnum" style="font-size:26px; font-weight:700; color:#F5F4F0;">{t['pr_val']}</span>
          <span class="tnum" style="font-size:15px; font-weight:650; color:#34D399;">{t['pr_delta']}</span>
        </div>
      </div>
    </div>

    <div class="t-glass-subtle" style="padding:16px 20px; display:flex; align-items:center; justify-content:space-between; gap:14px;">
      <div style="display:flex; align-items:center; gap:12px;">
        <div style="width:34px; height:34px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
          {svg_icon("bell", 18, "#FB923C", 2.2)}
        </div>
        <div>
          <div style="font-size:15px; font-weight:650; color:#F5F4F0;">{t['notif_title']}</div>
          <div style="font-size:14px; color:#93908A;">{t['notif_sub']}</div>
        </div>
      </div>
      <span class="display tnum" style="font-size:24px; font-weight:700; color:#FB923C;">01:45</span>
    </div>
    """

    tablet_inner = f"""
    <div style="display:flex; flex-direction:column; flex:1; min-height:0;">
      <!-- Top Bar -->
      <div style="display:flex; align-items:center; justify-content:space-between; padding:10px 28px; border-bottom:1px solid #1E1E1E;">
        <div style="display:flex; align-items:center; gap:12px;">
          {svg_icon("chevron_down", 24, "#F5F4F0")}
          <span class="display" style="font-size:22px; font-weight:700; color:#F5F4F0;">{COPY[lang]['s2']['hero_title']}</span>
        </div>
        <span class="tnum" style="font-size:21px; font-weight:700; color:#93908A;">28:14</span>
        <div style="display:flex; align-items:center; gap:14px;">
          <span style="padding:7px 16px; border-radius:99px; background:#1A1A1A; font-size:16px; font-weight:650; color:#F5F4F0;">{t['finish']}</span>
          {svg_icon("more_vert", 22, "#F5F4F0")}
        </div>
      </div>

      <!-- Two-Pane Stage -->
      <div class="tablet-pane-grid">
        <!-- Left Sidebar: Exercise List -->
        <div style="border-right:1px solid #1E1E1E; padding:20px 18px; display:flex; flex-direction:column; gap:8px;">
          <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#63605B; padding:0 6px 6px 6px;">{te['exercises_hdr']}</div>
          {"".join(ex_rows)}
        </div>

        <!-- Right Main Focus Stage -->
        <div style="padding:24px 36px 28px 36px; display:flex; flex-direction:column; justify-content:space-between;">
          <div>
            <div style="display:flex; align-items:center; justify-content:space-between;">
              <div>
                <div style="display:flex; align-items:center; gap:10px;">
                  <span class="display" style="font-size:36px; font-weight:700; color:#F5F4F0; letter-spacing:-0.025em;">{t['ex_name']}</span>
                  {svg_icon("info", 22, "#63605B")}
                </div>
                <div class="tnum" style="font-size:18px; color:#93908A; margin-top:4px;">{t['target']}</div>
              </div>
              <div style="display:flex; align-items:center; gap:9px;">
                <span class="tnum" style="height:42px; padding:0 14px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:16px; font-weight:700; display:flex; align-items:center; gap:5px;">{svg_icon("check", 15, "#FDBA74", 2.8)}1</span>
                <span class="tnum" style="height:42px; padding:0 14px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:16px; font-weight:700; display:flex; align-items:center; gap:5px;">{svg_icon("check", 15, "#FDBA74", 2.8)}2</span>
                <span class="tnum" style="height:42px; padding:0 18px; border-radius:99px; background:#FB923C; color:#231002; font-size:17px; font-weight:800; display:flex; align-items:center;">{t['set_active']}</span>
                <span class="tnum" style="height:42px; width:42px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:16px; font-weight:600; display:flex; align-items:center; justify-content:center;">4</span>
              </div>
            </div>
          </div>

          <!-- Dual Open-Canvas KG + REPS Controls side by side on Tablet! -->
          <div style="display:grid; grid-template-columns:1fr 1fr; gap:26px; align-items:center; margin:10px 0;">
            <div style="background:#141414; border-radius:24px; padding:22px 20px; display:flex; flex-direction:column; align-items:center;">
              <div style="font-size:13px; font-weight:700; letter-spacing:0.12em; color:#63605B;">KG</div>
              <div style="width:100%; display:flex; align-items:center; justify-content:space-between; margin-top:12px;">
                <div style="width:56px; height:56px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:28px;">−</div>
                <span class="display tnum" style="font-size:62px; font-weight:700; color:#F5F4F0; line-height:1;">{wt}</span>
                <div style="width:56px; height:56px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:28px;">+</div>
              </div>
            </div>

            <div style="background:#141414; border-radius:24px; padding:22px 20px; display:flex; flex-direction:column; align-items:center;">
              <div style="font-size:13px; font-weight:700; letter-spacing:0.12em; color:#63605B;">REPS</div>
              <div style="width:100%; display:flex; align-items:center; justify-content:space-between; margin-top:12px;">
                <div style="width:56px; height:56px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:28px;">−</div>
                <span class="display tnum" style="font-size:62px; font-weight:700; color:#F5F4F0; line-height:1;">6</span>
                <div style="width:56px; height:56px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:28px;">+</div>
              </div>
            </div>
          </div>

          <div class="tnum" style="text-align:center; font-size:17px; color:#93908A;">
            {t['last_time']} · <span style="color:#FDBA74; font-weight:600;">{t['plates']}</span> · {t['rpe_notes']}
          </div>

          <!-- Docked Rest + CTA side by side -->
          <div style="display:grid; grid-template-columns:1fr 1fr; gap:16px; align-items:stretch; padding-bottom:10px;">
            <div class="wm-surface-sm" style="padding:14px 20px; display:flex; flex-direction:column; justify-content:center;">
              <div style="display:flex; justify-content:space-between; align-items:center;">
                <span style="display:flex; align-items:center; gap:8px; font-size:18px; font-weight:650; color:#FB923C;">{svg_icon("timer", 20, "#FB923C")} {t['rest']}</span>
                <span class="display tnum" style="font-size:32px; font-weight:700; color:#F5F4F0; line-height:1;">01:45</span>
              </div>
              <div style="margin-top:10px; height:4.5px; border-radius:99px; background:#262626; overflow:hidden;">
                <div style="width:66%; height:100%; background:#FB923C; border-radius:99px;"></div>
              </div>
            </div>
            <div class="wm-pill-cta-orange" style="height:auto; min-height:74px; font-size:21px;">
              {svg_icon("check", 24, "#231002", 3.0)}
              <span>{t['cta']}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=1)


def t_slide_02_smart_home(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s2"]
    te = TABLET_EXTRA[lang]
    day_pills = []
    trained = {0, 1, 3}
    for i, d in enumerate(t["days"]):
        if i == 3:
            st = "background:#FB923C; color:#231002; font-weight:800;"
        elif i in trained:
            st = "background:#351D0E; color:#FDBA74; border:1.5px solid #FB923C; font-weight:700;"
        else:
            st = "background:#1A1A1A; color:#63605B; font-weight:600;"
        day_pills.append(f'<div style="width:52px; height:52px; border-radius:50%; display:flex; align-items:center; justify-content:center; font-size:18px; {st}">{d}</div>')

    left_cards = f"""
    <div class="t-glass" style="padding:18px 22px; display:flex; align-items:center; gap:14px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("bolt", 22, "#FB923C", 2.3)}
      </div>
      <span style="font-size:19px; font-weight:650; color:#F5F4F0;">{t['float_offline']}</span>
    </div>
    """

    nav_items = "".join(
        f'<div style="display:flex; align-items:center; gap:8px; font-size:16px; font-weight:{"700" if i==0 else "550"}; color:{"#FB923C" if i==0 else "#63605B"};">{svg_icon(ic, 20, "#FB923C" if i==0 else "#63605B")}<span>{lbl}</span></div>'
        for i, (ic, lbl) in enumerate(zip(["home", "layers", "dumbbell", "chart"], te["tablet_nav"]))
    )

    tablet_inner = f"""
    <div style="display:flex; flex-direction:column; flex:1; min-height:0; padding:18px 34px 18px 34px;">
      <!-- Top Editorial Header -->
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div>
          <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['date']}</div>
          <div class="display" style="font-size:34px; font-weight:700; color:#F5F4F0;">Routine Manager</div>
        </div>
        <div style="display:flex; gap:10px;">
          <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:16px; font-weight:600; color:#F5F4F0;">{svg_icon("spark", 18, "#FB923C")}<span>{t['chip_ai']}</span></div>
          <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:16px; font-weight:600; color:#F5F4F0;">{svg_icon("timer", 18, "#93908A")}<span>{t['chip_timers']}</span></div>
          <div style="padding:10px 16px; border-radius:999px; background:#1A1A1A; display:flex; align-items:center; gap:8px; font-size:16px; font-weight:600; color:#F5F4F0;">{svg_icon("groups", 18, "#FB923C")}<span>{t['chip_coach']}</span></div>
        </div>
      </div>

      <!-- Two Columns -->
      <div style="display:grid; grid-template-columns:1.1fr 0.9fr; gap:26px; margin-top:20px; flex:1; min-height:0;">
        <!-- Left Col: Week Strip + Hero Spotlight -->
        <div style="display:flex; flex-direction:column; gap:18px;">
          <div style="display:flex; justify-content:space-between;">{"".join(day_pills)}</div>
          <div class="wm-surface" style="padding:26px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
            <div>
              <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['hero_badge']}</div>
              <div class="display" style="font-size:36px; font-weight:700; color:#F5F4F0; margin-top:8px;">{t['hero_title']}</div>
              <div class="tnum" style="font-size:18px; color:#93908A; margin-top:8px; line-height:1.4;">{t['hero_meta']}</div>
              <div style="font-size:16px; color:#63605B; margin-top:6px;">{t['hero_recency']}</div>
            </div>
            <div class="wm-pill-cta-mono" style="height:68px; font-size:20px; margin-top:16px;">
              {svg_icon("play", 18, "#0E0E0E")}<span>{t['hero_cta']}</span>
            </div>
          </div>
        </div>

        <!-- Right Col: Active Block + Last Workout + Routines -->
        <div style="display:flex; flex-direction:column; justify-content:space-between; gap:14px;">
          <div class="wm-surface-sm" style="padding:18px 22px; border:1px solid rgba(251,146,60,0.34);">
            <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['float_block_kicker']}</div>
            <div style="display:flex; justify-content:space-between; align-items:baseline; margin-top:4px;">
              <span class="display tnum" style="font-size:24px; font-weight:700; color:#F5F4F0;">{t['float_block_title']}</span>
              <span class="tnum" style="font-size:15px; color:#93908A;">{t['float_block_sub']}</span>
            </div>
            <div style="margin-top:12px; display:flex; gap:6px;">
              <div style="flex:1; height:5px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:5px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:5px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:5px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:5px; border-radius:99px; background:#262626;"></div>
              <div style="flex:1; height:5px; border-radius:99px; background:#262626;"></div>
            </div>
          </div>

          <div class="wm-surface-sm" style="padding:16px 20px; display:flex; align-items:center; justify-content:space-between;">
            <div>
              <div style="font-size:13px; font-weight:700; letter-spacing:0.08em; color:#63605B; text-transform:uppercase;">{t['last_label']}</div>
              <div class="tnum" style="font-size:18px; font-weight:600; color:#F5F4F0; margin-top:3px;">{t['last_val']}</div>
            </div>
            {svg_icon("chevron_right", 20, "#63605B")}
          </div>

          <div style="flex:1; display:flex; flex-direction:column; justify-content:center;">
            <div style="display:flex; justify-content:space-between; margin-bottom:6px;">
              <span style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['routines_hdr']}</span>
              <span style="font-size:15px; font-weight:600; color:#FB923C;">{t['all']}</span>
            </div>
            <div style="padding:12px 0; display:flex; align-items:center; justify-content:space-between;">
              <div>
                <div style="font-size:19px; font-weight:650; color:#F5F4F0;">{t['r1']}</div>
                <div class="tnum" style="font-size:15px; color:#93908A;">{t['r1_meta']}</div>
              </div>
              <div style="width:40px; height:40px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center;">{svg_icon("play", 15, "#F5F4F0")}</div>
            </div>
            <div class="wm-hairline"></div>
            <div style="padding:12px 0; display:flex; align-items:center; justify-content:space-between;">
              <div>
                <div style="font-size:19px; font-weight:650; color:#F5F4F0;">{t['r2']}</div>
                <div class="tnum" style="font-size:15px; color:#93908A;">{t['r2_meta']}</div>
              </div>
              <div style="width:40px; height:40px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center;">{svg_icon("play", 15, "#F5F4F0")}</div>
            </div>
          </div>
        </div>
      </div>
    </div>
    <div class="tablet-rail-nav" style="padding-bottom:20px;">{nav_items}</div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=2)


def t_slide_03_mesocycles(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s3"]
    day_chips = []
    for idx, dl in enumerate(t["d_days"]):
        is_rest = idx == 2
        bg = "#1A1A1A" if is_rest else "#0E0E0E"
        col = "#63605B" if is_rest else "#F5F4F0"
        border = "1px solid #262626" if not is_rest else "none"
        day_chips.append(f'<div style="padding:8px 13px; border-radius:11px; background:{bg}; border:{border}; font-size:15px; font-weight:600; color:{col};">{dl}</div>')

    bars = [
        (42, "#351D0E", "#93908A"),
        (56, "#7C2D12", "#FDBA74"),
        (72, "#C2410C", "#FDBA74"),
        (88, "#FB923C", "#F5F4F0"),
        (104, "#FDBA74", "#93908A"),
        (48, "#262626", "#93908A"),
    ]
    bar_cols = "".join(f"""
      <div style="display:flex; flex-direction:column; align-items:center; gap:7px; flex:1;">
        <div style="width:100%; height:108px; display:flex; align-items:flex-end;">
          <div style="width:100%; height:{bh}px; border-radius:9px; background:{bg}; {'box-shadow:0 0 16px rgba(251,146,60,0.45);' if bg == '#FB923C' else ''}"></div>
        </div>
        <span class="tnum" style="font-size:14px; font-weight:700; color:{tc};">{lbl}</span>
      </div>
    """ for lbl, (bh, bg, tc) in zip(t["ramp_weeks"], bars))

    left_cards = f"""
    <div class="t-glass" style="padding:20px 22px;">
      <div style="display:inline-flex; align-items:center; gap:8px; padding:4px 11px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:13px; font-weight:700;">
        {svg_icon("link", 15, "#FB923C", 2.3)}<span>{t['ss_badge']}</span>
      </div>
      <div style="font-size:20px; font-weight:700; color:#F5F4F0; margin-top:8px;">{t['ss_title']}</div>
      <div class="wm-hairline" style="margin:12px 0;"></div>
      <div style="font-size:12px; font-weight:700; letter-spacing:0.09em; color:#93908A;">{t['uni_badge']}</div>
      <div class="tnum" style="font-size:17px; font-weight:650; color:#FDBA74; margin-top:4px;">{t['uni_val']}</div>
    </div>
    """

    tablet_inner = f"""
    <div style="padding:18px 34px 24px 34px; display:flex; flex-direction:column; flex:1; min-height:0;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("arrow_left", 24, "#F5F4F0")}
          <div>
            <div class="display" style="font-size:32px; font-weight:700; color:#F5F4F0;">{t['title']}</div>
            <div class="tnum" style="font-size:16px; color:#93908A;">{t['meta']}</div>
          </div>
        </div>
        <div class="wm-pill-cta-mono" style="height:56px; padding:0 26px; font-size:18px;">
          {svg_icon("play", 17, "#0E0E0E")}<span>{t['cta']}</span>
        </div>
      </div>

      <div style="display:grid; grid-template-columns:0.86fr 1.14fr; gap:24px; margin-top:22px; flex:1; min-height:0;">
        <!-- Left Col: Adherence + Ramp -->
        <div style="display:flex; flex-direction:column; gap:18px;">
          <div class="wm-surface-sm" style="padding:20px 22px;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:17px; color:#93908A; font-weight:500;">{t['adh_label']}</span>
              <span class="tnum" style="font-size:19px; font-weight:700; color:#FB923C;">{t['adh_val']}</span>
            </div>
            <div style="margin-top:12px; height:8px; border-radius:99px; background:#262626; overflow:hidden;">
              <div style="width:90%; height:100%; border-radius:99px; background:linear-gradient(90deg, #C2410C, #FB923C);"></div>
            </div>
          </div>

          <div class="wm-surface-sm" style="padding:22px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
            <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['ramp_title']}</div>
            <div style="display:flex; align-items:flex-end; gap:12px; margin-top:10px;">
              {bar_cols}
            </div>
            <div class="tnum" style="font-size:15px; color:#93908A;">{t['wk4']} · {t['wk4_tag']}</div>
          </div>
        </div>

        <!-- Right Col: Weekly Schedule Cards -->
        <div style="display:flex; flex-direction:column; gap:14px;">
          <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['sched_hdr']}</div>
          <div class="wm-surface-sm" style="padding:18px 20px; border:1px solid rgba(251,146,60,0.40);">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span class="display" style="font-size:21px; font-weight:700; color:#FB923C;">{t['wk4']}</span>
              <span class="tnum" style="padding:4px 11px; border-radius:9px; background:#351D0E; color:#FDBA74; font-size:15px; font-weight:700;">{t['wk4_tag']}</span>
            </div>
            <div style="display:flex; flex-wrap:wrap; gap:8px; margin-top:12px;">{"".join(day_chips)}</div>
          </div>

          <div class="wm-surface-sm" style="padding:18px 20px;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span class="display" style="font-size:20px; font-weight:700; color:#F5F4F0;">{t['wk5']}</span>
              <span class="tnum" style="padding:4px 11px; border-radius:9px; background:#351D0E; color:#FDBA74; font-size:15px; font-weight:700;">{t['wk5_tag']}</span>
            </div>
            <div style="display:flex; flex-wrap:wrap; gap:8px; margin-top:12px;">{"".join(day_chips[:3])}</div>
          </div>

          <div class="wm-surface-sm" style="padding:16px 20px;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span class="display" style="font-size:20px; font-weight:700; color:#F5F4F0;">{t['wk6']}</span>
              <span class="tnum" style="padding:4px 11px; border-radius:9px; background:#0E0E0E; color:#93908A; font-size:15px; font-weight:650;">{t['wk6_tag']}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=3)


def t_slide_04_progress_analytics(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s4"]
    te = TABLET_EXTRA[lang]
    heat = [
        "#1A1A1A", "#331D0D", "#7C2D12", "#FB923C", "#1A1A1A", "#C2410C", "#FB923C",
        "#7C2D12", "#FB923C", "#1A1A1A", "#C2410C", "#331D0D", "#FB923C", "#7C2D12",
        "#C2410C", "#FB923C", "#7C2D12", "#1A1A1A", "#FB923C", "#C2410C", "#1A1A1A",
        "#7C2D12", "#FB923C", "#C2410C", "#FB923C", "#7C2D12", "#331D0D", "#FB923C",
    ]
    cells = "".join(f'<div style="aspect-ratio:1; border-radius:7px; background:{c};"></div>' for c in heat)
    muscles_html = "".join(f"""
      <div>
        <div style="display:flex; justify-content:space-between; font-size:16px; margin-bottom:5px;">
          <span style="color:#F5F4F0; font-weight:550;">{m_name}</span>
          <span class="tnum" style="color:#93908A; font-weight:600;">{m_sets}</span>
        </div>
        <div style="height:6px; border-radius:99px; background:#141414; overflow:hidden;">
          <div style="width:{m_pct}%; height:100%; border-radius:99px; background:#FB923C;"></div>
        </div>
      </div>
    """ for m_name, m_sets, m_pct in t["muscles"])

    left_cards = f"""
    <div class="t-glass-subtle" style="padding:16px 20px; display:flex; align-items:center; gap:14px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("ruler", 21, "#FB923C", 2.1)}
      </div>
      <div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{t['bw_kicker']}</div>
        <div class="tnum" style="font-size:20px; font-weight:700; color:#F5F4F0; margin-top:2px;">{t['bw_val']}</div>
      </div>
    </div>
    """

    nav_items = "".join(
        f'<div style="display:flex; align-items:center; gap:8px; font-size:16px; font-weight:{"700" if i==3 else "550"}; color:{"#FB923C" if i==3 else "#63605B"};">{svg_icon(ic, 20, "#FB923C" if i==3 else "#63605B")}<span>{lbl}</span></div>'
        for i, (ic, lbl) in enumerate(zip(["home", "layers", "dumbbell", "chart"], te["tablet_nav"]))
    )

    tablet_inner = f"""
    <div style="padding:16px 34px 16px 34px; display:flex; flex-direction:column; flex:1; min-height:0;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <span class="display" style="font-size:34px; font-weight:700; color:#F5F4F0;">{t['title']}</span>
        <div style="padding:4px; border-radius:999px; background:#1A1A1A; display:grid; grid-template-columns:repeat(3, 128px);">
          <div style="text-align:center; padding:8px 0; font-size:16px; font-weight:600; color:#93908A;">{t['segs'][0]}</div>
          <div style="text-align:center; padding:8px 0; border-radius:999px; background:#222222; font-size:16px; font-weight:700; color:#F5F4F0;">{t['segs'][1]}</div>
          <div style="text-align:center; padding:8px 0; font-size:16px; font-weight:600; color:#93908A;">{t['segs'][2]}</div>
        </div>
        {svg_icon("share", 22, "#F5F4F0")}
      </div>

      <div style="display:grid; grid-template-columns:1fr 1.05fr; gap:24px; margin-top:18px; flex:1; min-height:0;">
        <!-- Left Col: Stats Strip + Calendar Heatmap -->
        <div style="display:flex; flex-direction:column; gap:16px;">
          <div style="display:grid; grid-template-columns:repeat(3, 1fr); gap:12px; padding:14px 18px; background:#141414; border-radius:18px;">
            <div>
              <div style="font-size:12px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_workouts']}</div>
              <div class="display tnum" style="font-size:28px; font-weight:700; color:#F5F4F0; margin-top:2px;">148</div>
            </div>
            <div>
              <div style="font-size:12px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_streak']}</div>
              <div class="display tnum" style="font-size:28px; font-weight:700; color:#FB923C; margin-top:2px;">18d</div>
            </div>
            <div>
              <div style="font-size:12px; font-weight:700; letter-spacing:0.08em; color:#63605B;">{t['st_best']}</div>
              <div class="display tnum" style="font-size:28px; font-weight:700; color:#F5F4F0; margin-top:2px;">34d</div>
            </div>
          </div>

          <div class="wm-surface-sm" style="padding:18px 20px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:19px; font-weight:700; color:#F5F4F0;">{t['month']}</span>
              <div style="display:flex; gap:5px;">
                <span style="width:11px; height:11px; border-radius:3px; background:#331D0D;"></span>
                <span style="width:11px; height:11px; border-radius:3px; background:#7C2D12;"></span>
                <span style="width:11px; height:11px; border-radius:3px; background:#C2410C;"></span>
                <span style="width:11px; height:11px; border-radius:3px; background:#FB923C;"></span>
              </div>
            </div>
            <div style="display:grid; grid-template-columns:repeat(7, 1fr); gap:8px; max-width:390px;">
              {cells}
            </div>
            <div class="tnum" style="font-size:15px; color:#93908A;">{t['month_sum']}</div>
          </div>
        </div>

        <!-- Right Col: Big e1RM Chart + Muscle Focus -->
        <div style="display:flex; flex-direction:column; gap:16px;">
          <div class="wm-surface-sm" style="padding:20px 22px; border:1px solid rgba(251,146,60,0.30);">
            <div style="display:flex; justify-content:space-between; align-items:flex-start;">
              <div>
                <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['chart_kicker']}</div>
                <div class="display tnum" style="font-size:38px; font-weight:700; color:#F5F4F0; margin-top:2px; line-height:1;">{t['chart_val']}</div>
              </div>
              <span class="tnum" style="padding:6px 12px; border-radius:99px; background:#0D2E23; border:1px solid rgba(52,211,153,0.45); font-size:15px; font-weight:700; color:#34D399;">{t['chart_badge']}</span>
            </div>
            <svg viewBox="0 0 460 110" width="100%" height="110" style="margin-top:10px; overflow:visible;">
              <defs>
                <linearGradient id="tAreaGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stop-color="#FB923C" stop-opacity="0.38"/>
                  <stop offset="100%" stop-color="#FB923C" stop-opacity="0"/>
                </linearGradient>
              </defs>
              <path d="M 10 92 C 95 88, 145 70, 225 60 C 295 52, 360 30, 444 14 L 444 106 L 10 106 Z" fill="url(#tAreaGrad)"/>
              <path d="M 10 92 C 95 88, 145 70, 225 60 C 295 52, 360 30, 444 14" fill="none" stroke="#FB923C" stroke-width="4.5" stroke-linecap="round"/>
              <circle cx="118" cy="78" r="5" fill="#FDBA74"/>
              <circle cx="225" cy="60" r="5" fill="#FDBA74"/>
              <circle cx="338" cy="39" r="5" fill="#FDBA74"/>
              <circle cx="444" cy="14" r="10" fill="rgba(251,146,60,0.28)"/>
              <circle cx="444" cy="14" r="5.5" fill="#FB923C" stroke="#F5F4F0" stroke-width="2"/>
            </svg>
            <div style="display:flex; justify-content:space-between; font-size:13px; font-weight:600; color:#63605B;">
              <span>{t['chart_months'][0]}</span><span>{t['chart_months'][1]}</span><span>{t['chart_months'][2]}</span><span style="color:#FDBA74;">{t['chart_months'][3]}</span>
            </div>
          </div>

          <div class="wm-surface-sm" style="padding:18px 22px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['muscle_hdr']}</span>
              <span style="padding:3px 10px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:13px; font-weight:700;">{t['det']}</span>
            </div>
            <div style="display:flex; flex-direction:column; gap:10px;">
              {muscles_html}
            </div>
          </div>
        </div>
      </div>
    </div>
    <div class="tablet-rail-nav" style="padding-bottom:20px;">{nav_items}</div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=4)


def t_slide_05_gym_tools(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s5"]
    wt = "125,0" if lang == "es" else "125.0"
    p25 = "2,5 kg" if lang == "es" else "2.5 kg"

    left_cards = f"""
    <div class="t-glass" style="padding:18px 22px;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div style="display:flex; align-items:center; gap:10px;">
          <div style="width:36px; height:36px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
            {svg_icon("mic", 20, "#FB923C", 2.2)}
          </div>
          <span style="font-size:14px; font-weight:700; letter-spacing:0.09em; color:#FDBA74;">{t['hf_badge']}</span>
        </div>
        <div style="display:flex; align-items:center; gap:3.5px; height:22px;">
          <span style="width:3.5px; height:10px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:20px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:14px; border-radius:99px; background:#FDBA74;"></span>
          <span style="width:3.5px; height:22px; border-radius:99px; background:#FB923C;"></span>
          <span style="width:3.5px; height:11px; border-radius:99px; background:#FDBA74;"></span>
        </div>
      </div>
      <div style="font-size:18px; font-weight:500; color:#F5F4F0; margin-top:8px;">{t['hf_line']}</div>
    </div>
    """

    tablet_inner = f"""
    <div style="padding:20px 34px 26px 34px; display:flex; flex-direction:column; flex:1; min-height:0;">
      <div style="display:flex; justify-content:space-between; align-items:center;">
        <div>
          <div class="display" style="font-size:32px; font-weight:700; color:#F5F4F0;">{t['sheet_title']}</div>
          <div style="font-size:16px; color:#93908A; margin-top:2px;">{t['sheet_sub']}</div>
        </div>
        <div style="display:flex; gap:10px; align-items:center;">
          <span class="tnum" style="padding:9px 16px; border-radius:99px; background:#351D0E; border:1.5px solid #FB923C; color:#FDBA74; font-size:16px; font-weight:700;">20 kg</span>
          <span class="tnum" style="padding:9px 16px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:16px; font-weight:600;">15 kg</span>
          <span class="tnum" style="padding:9px 16px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:16px; font-weight:600;">10 kg</span>
          <span class="tnum" style="padding:9px 16px; border-radius:99px; background:#1A1A1A; color:#93908A; font-size:16px; font-weight:600;">{t['none']}</span>
        </div>
      </div>

      <div style="display:grid; grid-template-columns:1.22fr 0.78fr; gap:24px; margin-top:20px; flex:1; min-height:0;">
        <!-- Left: Visual Sleeve + Breakdown -->
        <div class="wm-surface" style="padding:26px; display:flex; flex-direction:column; justify-content:space-between;">
          <div style="display:flex; justify-content:space-between; align-items:flex-end;">
            <div>
              <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['achieved_hdr']}</div>
              <div class="display tnum" style="font-size:52px; font-weight:700; color:#F5F4F0; line-height:1.05; margin-top:4px;">{wt} kg</div>
            </div>
            <div style="display:flex; align-items:center; gap:12px; background:#0E0E0E; padding:10px 16px; border-radius:99px;">
              <span style="width:36px; height:36px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:22px;">−</span>
              <span class="tnum" style="font-size:18px; font-weight:700; color:#F5F4F0;">2,5 kg</span>
              <span style="width:36px; height:36px; border-radius:50%; background:#1A1A1A; display:flex; align-items:center; justify-content:center; font-size:22px;">+</span>
            </div>
          </div>

          <!-- Large Olympic Barbell Sleeve (20 + 2*(25+20+5+2.5) = 125 kg) -->
          <div style="display:flex; align-items:center; height:146px; margin:14px 0;">
            <div style="width:92px; height:20px; background:rgba(147,144,138,0.65); border-radius:5px 0 0 5px;"></div>
            <div style="width:18px; height:58px; border-radius:5px; background:#93908A;"></div>
            <div style="width:8px;"></div>
            <div style="width:34px; height:136px; border-radius:9px; background:#DC2626; border:1px solid rgba(255,255,255,0.22);"></div>
            <div style="width:7px;"></div>
            <div style="width:30px; height:126px; border-radius:9px; background:#2563EB; border:1px solid rgba(255,255,255,0.22);"></div>
            <div style="width:7px;"></div>
            <div style="width:22px; height:84px; border-radius:7px; background:#E5E5E0; border:1px solid rgba(0,0,0,0.25);"></div>
            <div style="width:7px;"></div>
            <div style="width:18px; height:68px; border-radius:6px; background:#B91C1C; border:1px solid rgba(255,255,255,0.18);"></div>
            <div style="flex:1; height:18px; background:rgba(147,144,138,0.35); border-radius:0 5px 5px 0; margin-left:6px;"></div>
          </div>

          <div style="display:grid; grid-template-columns:repeat(4, 1fr); gap:10px; border-top:1px solid #262626; padding-top:16px;">
            <div style="background:#141414; padding:12px 14px; border-radius:14px;"><div class="tnum" style="font-size:19px; font-weight:700; color:#F5F4F0;">1× 25 kg</div><div style="font-size:13px; color:#93908A; margin-top:2px;">{t['each_side']}</div></div>
            <div style="background:#141414; padding:12px 14px; border-radius:14px;"><div class="tnum" style="font-size:19px; font-weight:700; color:#F5F4F0;">1× 20 kg</div><div style="font-size:13px; color:#93908A; margin-top:2px;">{t['each_side']}</div></div>
            <div style="background:#141414; padding:12px 14px; border-radius:14px;"><div class="tnum" style="font-size:19px; font-weight:700; color:#F5F4F0;">1× 5 kg</div><div style="font-size:13px; color:#93908A; margin-top:2px;">{t['each_side']}</div></div>
            <div style="background:#141414; padding:12px 14px; border-radius:14px;"><div class="tnum" style="font-size:19px; font-weight:700; color:#F5F4F0;">1× {p25}</div><div style="font-size:13px; color:#93908A; margin-top:2px;">{t['each_side']}</div></div>
          </div>

          <div class="wm-pill-cta-mono" style="height:64px; font-size:20px; margin-top:14px;">{t['use_cta']}</div>
        </div>

        <!-- Right: Standalone Tabata Timer Hub -->
        <div class="wm-surface-sm" style="padding:26px; display:flex; flex-direction:column; justify-content:space-between; border:1px solid rgba(251,146,60,0.28);">
          <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['tabata_badge']}</div>
          <div style="display:flex; flex-direction:column; align-items:center; justify-content:center; gap:14px;">
            <svg width="210" height="210" viewBox="0 0 180 180">
              <circle cx="90" cy="90" r="76" fill="none" stroke="#262626" stroke-width="11"/>
              <circle cx="90" cy="90" r="76" fill="none" stroke="#FB923C" stroke-width="11" stroke-linecap="round"
                      stroke-dasharray="477" stroke-dashoffset="76" transform="rotate(-90 90 90)"/>
              <text x="90" y="96" text-anchor="middle" fill="#F5F4F0" font-family="Space Grotesk" font-weight="700" font-size="44">00:18</text>
              <text x="90" y="122" text-anchor="middle" fill="#FDBA74" font-family="Inter Variable" font-weight="700" font-size="14">6 / 8</text>
            </svg>
            <div class="tnum" style="font-size:17px; color:#93908A; font-weight:600;">{t['tabata_phase']}</div>
          </div>
          <div style="display:flex; gap:12px;">
            <div style="flex:1; height:52px; border-radius:99px; background:#0E0E0E; display:flex; align-items:center; justify-content:center; font-size:16px; font-weight:650; color:#F5F4F0;">{t['bg_ex']}</div>
          </div>
        </div>
      </div>
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=5)


def t_slide_06_ai_assistant(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s6"]
    rows_html = "".join(f"""
      <div style="display:flex; justify-content:space-between; align-items:center; padding:14px 18px; border-radius:14px; background:#0E0E0E;">
        <span style="font-size:19px; font-weight:650; color:#F5F4F0;">{ex}</span>
        <span class="tnum" style="font-size:17px; font-weight:600; color:#FDBA74;">{meta}</span>
      </div>
    """ for ex, meta in t["ai_rows"])

    left_cards = f"""
    <div class="t-glass" style="padding:15px 20px; display:flex; align-items:center; gap:12px;">
      <div style="width:38px; height:38px; border-radius:11px; background:linear-gradient(135deg,#FB923C,#C2410C); display:flex; align-items:center; justify-content:center;">
        {svg_icon("spark", 21, "#231002", 2.3)}
      </div>
      <span style="font-size:19px; font-weight:700; color:#F5F4F0;">{t['f_tools']}</span>
    </div>
    <div class="t-glass-subtle" style="padding:14px 20px; display:flex; align-items:center; gap:12px;">
      <div style="width:36px; height:36px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
        {svg_icon("lock", 19, "#FB923C", 2.2)}
      </div>
      <span style="font-size:17px; font-weight:650; color:#F5F4F0;">{t['f_byok']}</span>
    </div>
    """

    tablet_inner = f"""
    <div style="padding:16px 36px 28px 36px; display:flex; flex-direction:column; flex:1; min-height:0;">
      <div style="display:flex; align-items:center; justify-content:space-between; height:48px;">
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("arrow_left", 24, "#F5F4F0")}
          <span class="display" style="font-size:26px; font-weight:700; color:#F5F4F0;">{t['title']}</span>
        </div>
        <div style="display:flex; align-items:center; gap:14px;">
          {svg_icon("plus", 24, "#F5F4F0")}
          {svg_icon("history", 23, "#93908A")}
        </div>
      </div>
      <div class="wm-hairline" style="margin-top:8px;"></div>

      <div style="display:flex; flex-direction:column; gap:14px; margin-top:20px; flex:1;">
        <div style="align-self:flex-end; max-width:68%; padding:16px 22px; border-radius:22px 22px 6px 22px; background:#351D0E; border:1px solid rgba(251,146,60,0.40); font-size:20px; line-height:1.38; color:#F5F4F0; font-weight:500;">
          {t['user_msg']}
        </div>

        <div style="display:flex; gap:12px; flex-wrap:wrap;">
          <div style="display:inline-flex; align-items:center; gap:9px; padding:9px 16px; border-radius:14px; background:#1A1A1A; font-size:16px; color:#93908A; font-weight:600;">
            {svg_icon("check", 17, "#34D399", 2.8)}<span>{t['tool_1']}</span>
          </div>
          <div style="display:inline-flex; align-items:center; gap:9px; padding:9px 16px; border-radius:14px; background:#1A1A1A; font-size:16px; color:#93908A; font-weight:600;">
            {svg_icon("check", 17, "#34D399", 2.8)}<span>{t['tool_2']}</span>
          </div>
        </div>

        <div class="wm-surface-sm" style="padding:22px 24px;">
          <div style="display:flex; align-items:center; gap:10px; margin-bottom:10px;">
            <div style="width:32px; height:32px; border-radius:10px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
              {svg_icon("spark", 18, "#FB923C", 2.2)}
            </div>
            <span style="font-size:16px; font-weight:700; color:#FDBA74;">{t['coach_role']}</span>
          </div>
          <div style="font-size:20px; line-height:1.4; color:#F5F4F0;">{t['ai_p1']}</div>
          <div style="display:grid; grid-template-columns:repeat(3, 1fr); gap:12px; margin-top:16px;">
            {rows_html}
          </div>
        </div>
      </div>

      <div style="margin-top:auto; display:flex; align-items:center; gap:12px; padding-top:12px;">
        <div style="flex:1; height:58px; border-radius:999px; background:#1A1A1A; border:1px solid #262626; display:flex; align-items:center; padding:0 22px; font-size:18px; color:#63605B;">
          {t['input_ph']}
        </div>
        <div style="width:58px; height:58px; border-radius:50%; background:#FB923C; display:flex; align-items:center; justify-content:center;">
          {svg_icon("send", 23, "#231002", 2.2)}
        </div>
      </div>
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=6)


def t_slide_07_coaching_sync(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s7"]
    clients_html = "".join(f"""
      <div class="wm-surface-sm" style="padding:16px 18px; display:flex; align-items:center; gap:14px;">
        <div style="width:50px; height:50px; border-radius:50%; background:#351D0E; border:1px solid rgba(251,146,60,0.35); display:flex; align-items:center; justify-content:center; font-family:'Space Grotesk'; font-size:22px; font-weight:700; color:#FB923C; flex-shrink:0;">{init}</div>
        <div style="flex:1; min-width:0;">
          <div style="display:flex; align-items:center; gap:8px;">
            <span style="font-size:20px; font-weight:700; color:#F5F4F0;">{name}</span>
            {'<span style="width:8px; height:8px; border-radius:50%; background:#34D399; box-shadow:0 0 8px #34D399;"></span>' if active else ''}
          </div>
          <div style="font-size:15px; color:#93908A; margin-top:2px;">{sub}</div>
        </div>
        {svg_icon("chevron_right", 20, "#63605B")}
      </div>
    """ for init, name, sub, active in t["clients"])

    stats_html = "".join(f"""
      <div style="background:#0E0E0E; border-radius:14px; padding:14px 16px; flex:1; white-space:nowrap;">
        <div class="display tnum" style="font-size:24px; font-weight:700; color:#F5F4F0;">{val}</div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.08em; color:#63605B; margin-top:3px;">{lbl}</div>
      </div>
    """ for val, lbl in t["report_stats"])

    left_cards = f"""
    <div class="t-glass" style="padding:18px 22px; display:flex; align-items:center; gap:14px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("cloud_sync", 22, "#FB923C", 2.2)}
      </div>
      <div>
        <div style="display:flex; align-items:center; gap:8px;">
          <span style="width:8px; height:8px; border-radius:50%; background:#34D399;"></span>
          <span style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['sync_badge']}</span>
        </div>
        <div style="font-size:18px; font-weight:650; color:#F5F4F0; margin-top:2px;">{t['sync_sub']}</div>
      </div>
    </div>
    """

    tablet_inner = f"""
    <div style="padding:18px 34px 26px 34px; display:flex; flex-direction:column; flex:1; min-height:0;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div>
          <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['kicker']}</div>
          <div class="display" style="font-size:34px; font-weight:700; color:#F5F4F0;">{t['title']}</div>
        </div>
        <div style="display:flex; align-items:center; gap:10px;">
          <span style="padding:8px 16px; border-radius:99px; background:#1A1A1A; font-size:16px; font-weight:600; color:#F5F4F0;">{t['athlete_chip']}</span>
          {svg_icon("refresh", 22, "#93908A")}
        </div>
      </div>

      <div style="display:grid; grid-template-columns:1fr 1fr; gap:24px; margin-top:20px; flex:1; min-height:0;">
        <!-- Left: Clients List -->
        <div style="display:flex; flex-direction:column; gap:12px;">
          {clients_html}
        </div>

        <!-- Right: Private Notes + Shareable PDF/PNG Report -->
        <div style="display:flex; flex-direction:column; gap:16px;">
          <div class="wm-surface-sm" style="padding:20px 22px; border:1px solid rgba(251,146,60,0.24);">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:13px; font-weight:700; letter-spacing:0.09em; color:#FB923C;">{t['note_hdr']}</span>
              <span style="font-size:14px; color:#63605B;">{t['note_sub']}</span>
            </div>
            <div style="font-size:18px; line-height:1.4; color:#F5F4F0; margin-top:10px;">{t['note_body']}</div>
          </div>

          <div class="wm-surface-sm" style="padding:22px; flex:1; display:flex; flex-direction:column; justify-content:space-between; border:1px solid rgba(251,146,60,0.34);">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['report_tag']}</span>
              {svg_icon("pdf", 22, "#FDBA74")}
            </div>
            <div class="display" style="font-size:28px; font-weight:700; color:#F5F4F0;">{t['report_title']}</div>
            <div style="display:flex; gap:10px;">{stats_html}</div>
          </div>
        </div>
      </div>
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, tablet_frame(tablet_inner, lang=lang), variant=7)


def t_slide_08_themes_offline(lang: str, icon_chalk: str) -> str:
    t = COPY[lang]["s8"]
    center_muscles_html = "".join(f"""
      <div>
        <div style="display:flex; justify-content:space-between; font-size:16px; margin-bottom:5px;">
          <span style="color:#F5F4F0; font-weight:550;">{m_name}</span>
          <span class="tnum" style="color:#93908A; font-weight:600;">{m_sets}</span>
        </div>
        <div style="height:6px; border-radius:99px; background:#1A1A1A; overflow:hidden;">
          <div style="width:{m_pct}%; height:100%; border-radius:99px; background:#FB923C;"></div>
        </div>
      </div>
    """ for m_name, m_sets, m_pct in t["center_muscles"])

    swatches = "".join(f"""
      <div style="display:flex; flex-direction:column; align-items:center; gap:7px;">
        <div style="width:36px; height:36px; border-radius:50%; background:{hx}; {'box-shadow:0 0 0 3px #181412, 0 0 0 5px #FB923C, 0 0 18px rgba(251,146,60,0.45);' if sel else ''}"></div>
        <span style="font-size:14px; font-weight:{'700' if sel else '550'}; color:{'#F5F4F0' if sel else '#93908A'};">{name}</span>
      </div>
    """ for name, hx, sel in t["palettes"])

    trust_icons = ["bolt", "shield_off", "package"]
    trust_pills = "".join(f"""
      <div style="padding:9px 14px; border-radius:99px; background:rgba(255,255,255,0.05); border:1px solid rgba(255,255,255,0.12); display:flex; align-items:center; gap:7px; font-size:15px; font-weight:650; color:#F5F4F0;">
        {svg_icon(ic, 16, "#FB923C", 2.2)}<span>{lbl}</span>
      </div>
    """ for ic, lbl in zip(trust_icons, t["trust"]))

    left_cards = f"""
    <div class="t-glass" style="padding:20px 22px; display:flex; flex-direction:column; gap:16px;">
      <div style="display:flex; justify-content:space-between;">{swatches}</div>
      <div class="wm-hairline" style="background:rgba(245,244,240,0.09);"></div>
      <div style="display:flex; flex-wrap:wrap; gap:8px;">{trust_pills}</div>
    </div>
    """

    # Back Light Tablet
    light_inner = f"""
    <div style="padding:24px 34px; display:flex; flex-direction:column; flex:1;">
      <div class="display" style="font-size:34px; font-weight:700; color:#161615;">Routine Manager</div>
      <div style="margin-top:20px; background:#F1EFEA; border-radius:24px; padding:24px;">
        <div style="font-size:14px; font-weight:700; letter-spacing:0.10em; color:#C2410C;">{t['light_badge']}</div>
        <div class="display" style="font-size:32px; font-weight:700; color:#161615; margin-top:8px;">6 × 22 {t['center_sets'].split()[-1]}</div>
        <div style="margin-top:20px; height:64px; border-radius:999px; background:#161615; color:#FAF9F7; display:flex; align-items:center; justify-content:center; font-size:19px; font-weight:700;">{t['light_cta']}</div>
      </div>
      <div style="margin-top:20px; padding:14px 0; border-bottom:1px solid #E6E3DC; font-size:19px; font-weight:650; color:#161615;">{t['light_r1']}</div>
      <div style="padding:14px 0; font-size:19px; font-weight:650; color:#161615;">{t['light_r2']}</div>
    </div>
    """

    # Foreground Dark Vibrant Summary Tablet
    dark_inner = f"""
    <div style="padding:24px 36px 28px 36px; display:flex; flex-direction:column; flex:1; justify-content:space-between;">
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div style="display:flex; align-items:center; gap:16px;">
          <div style="width:62px; height:62px; border-radius:18px; background:linear-gradient(145deg,#261811,#161210); border:1.5px solid rgba(251,146,60,0.45); display:flex; align-items:center; justify-content:center;">
            <img src="{icon_chalk}" style="width:38px; height:38px; object-fit:contain;" />
          </div>
          <div>
            <span style="padding:5px 12px; border-radius:99px; background:#351D0E; color:#FDBA74; font-size:13px; font-weight:700; letter-spacing:0.09em;">{t['center_badge']}</span>
            <div class="display" style="font-size:38px; font-weight:700; color:#F5F4F0; margin-top:6px;">{t['center_title']}</div>
          </div>
        </div>
        <div class="wm-pill-cta-orange" style="height:64px; padding:0 28px; font-size:20px;">
          {svg_icon("check", 22, "#231002", 2.8)}<span>Routine Manager</span>
        </div>
      </div>

      <div style="display:grid; grid-template-columns:1fr 1fr; gap:24px; margin-top:16px; flex:1; align-items:stretch;">
        <div style="display:flex; flex-direction:column; gap:16px;">
          <div class="wm-surface" style="padding:24px; border:1px solid rgba(251,146,60,0.28); flex:1; display:flex; flex-direction:column; justify-content:center;">
            <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['center_vol_lbl']}</div>
            <div class="display tnum" style="font-size:54px; font-weight:700; color:#FB923C; margin-top:6px;">{t['center_vol']}</div>
            <div style="display:flex; gap:20px; margin-top:14px; font-size:20px; font-weight:600; color:#F5F4F0;">
              <span class="tnum">54 min</span><span style="color:#63605B;">·</span><span class="tnum">{t['center_sets']}</span>
            </div>
          </div>
          <div style="padding:18px 22px; border-radius:20px; background:#0D2E23; border:1px solid rgba(52,211,153,0.35); display:flex; align-items:center; gap:14px;">
            {svg_icon("trophy", 25, "#34D399", 2.2)}
            <span style="font-size:19px; font-weight:700; color:#34D399;">{t['center_prs']}</span>
          </div>
        </div>

        <div class="wm-surface-sm" style="padding:24px; display:flex; flex-direction:column; justify-content:space-between;">
          <div style="font-size:13px; font-weight:700; letter-spacing:0.10em; color:#63605B;">{t['center_muscles_hdr']}</div>
          <div style="display:flex; flex-direction:column; gap:16px; margin-top:12px;">
            {center_muscles_html}
          </div>
          <div class="wm-hairline" style="margin-top:12px;"></div>
          <div style="font-size:15px; color:#93908A;">Warm Monolith · Vibrant</div>
        </div>
      </div>
    </div>
    """

    right_stage = f"""
    <div style="position:relative; width:100%; height:100%; display:flex; align-items:center; justify-content:center;">
      {tablet_frame(light_inner, light=True, show_buttons=False, lang=lang, style="position:absolute; right:-40px; top:38px; transform:rotate(6deg) scale(0.76); transform-origin:center; opacity:0.94;")}
      {tablet_frame(dark_inner, lang=lang, style="position:relative; left:-46px; top:26px; transform:rotate(-1.5deg) scale(0.86); transform-origin:center; z-index:25;")}
    </div>
    """
    return wrap_tablet_html(t["eyebrow"], t["headline"], t["sub"], left_cards, right_stage, variant=8)


SLIDES: list[tuple[str, Callable[[str, str], str], int, int]] = [
    ("01_active_workout.png", slide_01_active_workout, 1080, 1920),
    ("02_smart_home.png", slide_02_smart_home, 1080, 1920),
    ("03_mesocycles.png", slide_03_mesocycles, 1080, 1920),
    ("04_progress_analytics.png", slide_04_progress_analytics, 1080, 1920),
    ("05_gym_tools.png", slide_05_gym_tools, 1080, 1920),
    ("06_ai_assistant.png", slide_06_ai_assistant, 1080, 1920),
    ("07_coaching_sync.png", slide_07_coaching_sync, 1080, 1920),
    ("08_themes_offline.png", slide_08_themes_offline, 1080, 1920),
    ("feature_graphic.png", build_feature_graphic, 1024, 500),
]

TABLET_SLIDES: list[tuple[str, Callable[[str, str], str], int, int]] = [
    ("tablet/01_active_workout.png", t_slide_01_active_workout, 1920, 1080),
    ("tablet/02_smart_home.png", t_slide_02_smart_home, 1920, 1080),
    ("tablet/03_mesocycles.png", t_slide_03_mesocycles, 1920, 1080),
    ("tablet/04_progress_analytics.png", t_slide_04_progress_analytics, 1920, 1080),
    ("tablet/05_gym_tools.png", t_slide_05_gym_tools, 1920, 1080),
    ("tablet/06_ai_assistant.png", t_slide_06_ai_assistant, 1920, 1080),
    ("tablet/07_coaching_sync.png", t_slide_07_coaching_sync, 1920, 1080),
    ("tablet/08_themes_offline.png", t_slide_08_themes_offline, 1920, 1080),
]


# ==============================================================================
# Desktop / Web PWA (1920x1080) — Inspired by https://gym-setcounter.netlify.app/
# ==============================================================================

DESKTOP_CSS = TABLET_CSS + """
.d-left {
  position: relative;
  z-index: 30;
  width: 590px;
  flex-shrink: 0;
  padding: 52px 16px 52px 64px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.d-headline {
  margin-top: 20px;
  font-family: 'Space Grotesk', sans-serif;
  font-size: 60px;
  font-weight: 700;
  line-height: 1.06;
  letter-spacing: -0.038em;
  color: #F5F4F0;
}
.d-subtitle {
  margin-top: 16px;
  font-size: 22px;
  font-weight: 450;
  line-height: 1.38;
  color: #A8A59E;
  max-width: 500px;
}
.d-right {
  position: relative;
  z-index: 20;
  flex: 1;
  padding: 36px 50px 36px 10px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.laptop-wrap {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  z-index: 22;
}
.laptop-lid {
  position: relative;
  width: 1152px;
  height: 742px;
  padding: 11px 11px 14px 11px;
  border-radius: 26px 26px 10px 10px;
  background: linear-gradient(148deg, #4B443E 0%, #23201E 28%, #141312 68%, #342B24 100%);
  box-shadow:
    0 36px 86px rgba(0, 0, 0, 0.86),
    0 0 82px rgba(251, 146, 60, 0.16),
    inset 0 1.5px 1.5px rgba(255, 224, 198, 0.24),
    inset 0 -1px 2px rgba(251, 146, 60, 0.12);
  display: flex;
  flex-direction: column;
}
.laptop-cam {
  position: absolute;
  top: 4px;
  left: 50%;
  transform: translateX(-50%);
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #070707;
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.10);
  z-index: 40;
}
.laptop-screen {
  width: 100%;
  height: 100%;
  border-radius: 16px 16px 5px 5px;
  overflow: hidden;
  background: #14110F;
  display: flex;
  flex-direction: column;
  border: 1px solid #2A2521;
}
.laptop-screen.light {
  background: #FAF8F5;
  color: #1A1614;
  border-color: #DCD6CD;
}
.laptop-base {
  width: 1228px;
  height: 20px;
  margin-top: -2px;
  border-radius: 3px 3px 16px 16px;
  background: linear-gradient(180deg, #524B44 0%, #2E2A26 52%, #171514 100%);
  box-shadow:
    0 24px 56px rgba(0, 0, 0, 0.90),
    inset 0 1px 0 rgba(255, 232, 210, 0.25);
  position: relative;
}
.laptop-notch {
  width: 156px;
  height: 7px;
  border-radius: 0 0 8px 8px;
  background: #1A1715;
  margin: 0 auto;
  box-shadow: inset 0 -1px 1px rgba(255, 255, 255, 0.08);
}

/* Desktop Floating Window (used for Slide 08 Light vs Dark comparison) */
.desktop-win {
  width: 1136px;
  height: 740px;
  border-radius: 18px;
  overflow: hidden;
  background: #14110F;
  border: 1.5px solid #352E28;
  box-shadow:
    0 42px 96px rgba(0, 0, 0, 0.88),
    0 0 72px rgba(251, 146, 60, 0.14);
  display: flex;
  flex-direction: column;
}
.desktop-win.light {
  background: #FAF8F5;
  color: #1A1614;
  border-color: #CFC8BE;
  box-shadow: 0 36px 78px rgba(0, 0, 0, 0.72);
}

/* Browser Chrome */
.browser-bar {
  height: 36px;
  padding: 0 16px;
  background: #1A1614;
  border-bottom: 1px solid #28231F;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
}
.light .browser-bar {
  background: #EFECE6;
  border-bottom-color: #DED8CE;
}
.traffic-dots {
  display: flex;
  align-items: center;
  gap: 7px;
  width: 110px;
}
.t-dot {
  width: 11px;
  height: 11px;
  border-radius: 50%;
}
.url-pill {
  height: 24px;
  padding: 0 16px;
  border-radius: 99px;
  background: #110E0D;
  border: 1px solid #2E2823;
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  font-weight: 500;
  color: #A8A59E;
}
.light .url-pill {
  background: #FFFFFF;
  border-color: #DCD6CD;
  color: #5C564F;
}
.pwa-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 99px;
  background: rgba(251, 146, 60, 0.12);
  border: 1px solid rgba(251, 146, 60, 0.30);
  font-size: 11.5px;
  font-weight: 700;
  color: #FDBA74;
}
.light .pwa-pill {
  background: rgba(194, 65, 12, 0.10);
  border-color: rgba(194, 65, 12, 0.25);
  color: #C2410C;
}

/* Real SetCounter / Routine Manager Web App Shell */
.web-shell {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: #14110F;
}
.light .web-shell {
  background: #FAF8F5;
}
.web-topbar {
  height: 50px;
  padding: 0 22px 0 16px;
  border-bottom: 1px solid #24201D;
  background: #171412;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
}
.light .web-topbar {
  background: #FAF8F5;
  border-bottom-color: #E7E1D8;
}
.web-brand {
  display: flex;
  align-items: center;
  gap: 11px;
}
.web-brand-badge {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: #F5F4F0;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.45);
}
.web-brand-name {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: #F5F4F0;
}
.light .web-brand-name {
  color: #1A1614;
}
.web-body {
  flex: 1;
  min-height: 0;
  display: flex;
}
.web-rail {
  width: 66px;
  flex-shrink: 0;
  border-right: 1px solid #24201D;
  background: #171411;
  padding: 14px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
}
.light .web-rail {
  background: #F4EFE8;
  border-right-color: #E7E1D8;
}
.web-rail-top, .web-rail-bottom {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.web-rail-btn {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}
.web-rail-btn.active {
  background: #B8430A;
  box-shadow: 0 0 18px rgba(251, 146, 60, 0.35);
}
.light .web-rail-btn.active {
  background: #C2410C;
}
.web-rail-center {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: #F5F4F0;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.45);
}
.web-rail-center.active {
  background: linear-gradient(135deg, #FB923C, #EA580C);
  box-shadow: 0 0 20px rgba(251, 146, 60, 0.45);
}
.web-rail-dot {
  position: absolute;
  top: 1px;
  right: 1px;
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: #34D399;
  border: 2px solid #171411;
}
.web-main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.web-breadcrumb {
  padding: 10px 26px 0 26px;
  font-size: 12.5px;
  color: #8A857E;
  display: flex;
  align-items: center;
  gap: 7px;
  flex-shrink: 0;
}
.web-hero-banner {
  position: relative;
  border-radius: 20px;
  padding: 22px 28px;
  overflow: hidden;
  background: linear-gradient(108deg, #913810 0%, #6D232A 48%, #5E1855 100%);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.42), inset 0 1px 0 rgba(255, 224, 198, 0.16);
}
"""


DESKTOP_COPY = {
    "es": {
        "pwa_chip": "PWA instalable",
        "s1": {
            "eyebrow": "VERSIÓN WEB ESCRITORIO",
            "headline": 'Tu gimnasio,<br><span class="hl">también en PC</span>',
            "sub": "Mismo diseño Warm Monolith en Chrome, Edge o PWA instalada, sincronizado al instante con tu móvil.",
            "card1_k": "WEB PWA OFFLINE",
            "card1_v": "gym-setcounter.netlify.app",
            "card1_s": "Instalable en Windows, macOS y Linux",
            "card2_t": "Sync en vivo Android ↔ Navegador",
            "date": "VIERNES, 4 DE DICIEMBRE",
            "greeting": "Buenas tardes",
            "greeting_sub": "Listo para entrenar · Bloques y sync al día",
            "new_routine": "+ Nueva rutina",
            "synced": "En línea · Sync OK",
            "sched_hdr": "PROGRAMADO PARA HOY",
            "month_hdr": "ESTE MES",
            "month_chips": [("18", "sesiones"), ("194,6 t", "volumen"), ("7", "RPs")],
            "streak_hdr": "RACHA SEMANAL",
            "days": ["L", "M", "X", "J", "V", "S", "D"],
            "last_hdr": "ÚLTIMA SESIÓN",
            "last_val": "Pierna A · 52 min · 14.280 kg",
            "block_hdr": "MESOCICLO ACTIVO",
            "block_val": "Semana 4 de 6 · +2,5 kg hoy",
        },
        "s2": {
            "eyebrow": "ENTRENO EN DESKTOP",
            "headline": 'Registra tus series<br><span class="hl">a pantalla completa</span>',
            "sub": "Panel lateral con toda tu sesión, controles rápidos de peso/reps y descanso automático.",
            "finish_web": "Finalizar entreno",
        },
        "s3": {
            "eyebrow": "RUTINAS Y MESOCICLOS",
            "headline": 'Plantillas pro y<br><span class="hl">progresión real</span>',
            "sub": "Elige split preconfigurado o crea bloques de hipertrofia con sobrecarga y descargas automáticas.",
            "breadcrumb": "Inicio  ›  Rutinas  ›  Plantillas",
            "block_title": "Fuerza e Hipertrofia",
            "block_badge": "Semana 4 / 6 · +2,5 kg sobrecarga",
            "tpl_hdr": "PLANTILLAS DE INICIO",
            "tpls": [
                ("Full Body · 3 días", "Principiante", "3 sesiones/sem · Compuestos", False),
                ("Fuerza 5×5", "Intermedio", "Sentadilla, Banca, Peso muerto", False),
                ("Torso / Pierna · 4 días", "ACTIVA · +2,5 kg", "En curso · Semana 4", True),
                ("Split Arnold · 5 días", "Avanzado", "Alto volumen · Frecuencia 2", False),
                ("Push / Pull / Legs · 6d", "Avanzado", "Empuje, Tracción, Pierna", False),
                ("+ Sesión libre / Propia", "Acceso rápido", "Diseña desde cero hoy", False),
            ],
            "card1_t": "Superseries A1↔A2 y L/R",
            "card1_s": "Mismo motor de mesociclos que Android",
        },
        "s4": {
            "eyebrow": "HISTÓRICO Y ANALÍTICA",
            "headline": 'Toda tu evolución<br><span class="hl">en gran formato</span>',
            "sub": "Mapa mensual de constancia, curva 1RM estimado y volumen por sub-músculo en un vistazo.",
            "breadcrumb": "Inicio  ›  Histórico y Progreso",
            "kpis": [
                ("SESIONES", "148", "#F5F4F0"),
                ("RACHA", "18d", "#FB923C"),
                ("VOLUMEN MES", "194,6 t", "#F5F4F0"),
                ("1RM PRESS BANCA", "108,5 kg", "#34D399"),
            ],
        },
        "s5": {
            "eyebrow": "TEMPORIZADOR Y BARRA",
            "headline": 'Tabata, cuenta atrás<br><span class="hl">y discos al segundo</span>',
            "sub": "Cronómetro, intervalos programables y calculadora visual olímpica juntos en tu pantalla.",
            "tabs": ["Cronómetro", "Cuenta atrás", "Tabata"],
            "presets": ["30s", "60s", "90s", "120s", "180s"],
            "card_t": "Audio y alertas visuales en navegador",
            "card_s": "Presets 30s–180s · Trabajo 20s / Descanso 10s",
        },
        "s6": {
            "eyebrow": "ASISTENTE IA EN WEB",
            "headline": 'Diseña rutinas con<br><span class="hl">IA desde el teclado</span>',
            "sub": "Gemini conectado a tu historial con 55 herramientas locales: analiza récords y crea rutinas al instante.",
            "breadcrumb": "Inicio  ›  Asistente IA",
            "new_chat": "+ Nueva conversación",
            "chat_hist": "Historial",
            "chips": ["Calcula mi 1RM", "Crea rutina 4 días", "Resumen últimas 3 sesiones"],
        },
        "s7": {
            "eyebrow": "COACHING Y SINCRONIZACIÓN",
            "headline": 'Tu portal de<br><span class="hl">entrenador en PC</span>',
            "sub": "Gestiona atletas cómodamente en monitor grande, añade notas privadas y exporta informes PDF/PNG.",
            "breadcrumb": "Inicio  ›  Portal de Entrenador",
            "export_pdf": "Exportar PDF",
            "export_png": "Imagen PNG",
        },
        "s8": {
            "eyebrow": "TEMAS, OFFLINE Y BACKUP",
            "headline": 'Modo oscuro, claro<br><span class="hl">y 100% tuya</span>',
            "sub": "5 paletas de color, atenuación OLED, soporte offline como PWA y copia completa en JSON, CSV e ICS.",
            "breadcrumb": "Inicio  ›  Ajustes  ›  Apariencia",
            "mode_hdr": "MODO VISUAL",
            "modes": [("Sistema", False), ("Claro", False), ("Oscuro", True)],
            "themes_hdr": "COLOR DEL TEMA",
            "themes": [
                ("Vibrant Fitness", "#FB923C", "#7C2D56", True),
                ("Azure Blue", "#3B82F6", "#1D4ED8", False),
                ("Cyan & Orange", "#06B6D4", "#F97316", False),
                ("Magenta & Violet", "#D946EF", "#8B5CF6", False),
                ("Rose & Red", "#FB7185", "#E11D48", False),
            ],
            "oled_lbl": "Atenuar pantalla por inactividad (OLED)",
            "export_lbl": "Copia de seguridad y exportación · JSON · CSV · ICS",
            "light_greet": "Buenos días",
            "light_sub": "Vista previa Modo Claro · Routine Manager Web",
        },
    },
    "en": {
        "pwa_chip": "Installable PWA",
        "s1": {
            "eyebrow": "DESKTOP WEB APP",
            "headline": 'Your gym tracker,<br><span class="hl">now on desktop</span>',
            "sub": "The same Warm Monolith workspace in Chrome, Edge, or as an installed PWA — synced live with mobile.",
            "card1_k": "OFFLINE WEB PWA",
            "card1_v": "gym-setcounter.netlify.app",
            "card1_s": "Installable on Windows, macOS & Linux",
            "card2_t": "Live Android ↔ Browser Sync",
            "date": "FRIDAY, DECEMBER 4",
            "greeting": "Good afternoon",
            "greeting_sub": "Ready to train · Blocks & cloud sync up to date",
            "new_routine": "+ New routine",
            "synced": "Online · Sync OK",
            "sched_hdr": "SCHEDULED FOR TODAY",
            "month_hdr": "THIS MONTH",
            "month_chips": [("18", "workouts"), ("194.6 t", "volume"), ("7", "PRs")],
            "streak_hdr": "WEEKLY STREAK",
            "days": ["M", "T", "W", "T", "F", "S", "S"],
            "last_hdr": "LAST SESSION",
            "last_val": "Lower A · 52 min · 14,280 kg",
            "block_hdr": "ACTIVE MESOCYCLE",
            "block_val": "Week 4 of 6 · +2.5 kg today",
        },
        "s2": {
            "eyebrow": "DESKTOP WORKOUT",
            "headline": 'Log sets faster<br><span class="hl">on a full screen</span>',
            "sub": "Split-pane exercise list, crisp weight/rep steppers, and live automatic rest countdown.",
            "finish_web": "Finish Workout",
        },
        "s3": {
            "eyebrow": "ROUTINES & MESOCYCLES",
            "headline": 'Pro templates &<br><span class="hl">structured blocks</span>',
            "sub": "Pick ready-made splits or build progressive hypertrophy mesocycles with auto overload and deloads.",
            "breadcrumb": "Home  ›  Routines  ›  Templates",
            "block_title": "Strength & Hypertrophy",
            "block_badge": "Week 4 / 6 · +2.5 kg overload",
            "tpl_hdr": "STARTER TEMPLATES",
            "tpls": [
                ("Full Body · 3 days", "Beginner", "3 sessions/wk · Compounds", False),
                ("Strength 5×5", "Intermediate", "Squat, Bench, Deadlift", False),
                ("Upper / Lower · 4 days", "ACTIVE · +2.5 kg", "In progress · Week 4", True),
                ("Arnold Split · 5 days", "Advanced", "High volume · 2× freq", False),
                ("Push / Pull / Legs · 6d", "Advanced", "Push, Pull, Legs split", False),
                ("+ Free / Custom session", "Quick start", "Build from scratch today", False),
            ],
            "card1_t": "A1↔A2 Supersets & L/R splits",
            "card1_s": "Same progression engine as Android",
        },
        "s4": {
            "eyebrow": "HISTORY & ANALYTICS",
            "headline": 'All your progress<br><span class="hl">at full widescreen</span>',
            "sub": "Monthly consistency heatmap, estimated 1RM curve, and sub-muscle volume in one crisp view.",
            "breadcrumb": "Home  ›  History & Progress",
            "kpis": [
                ("WORKOUTS", "148", "#F5F4F0"),
                ("STREAK", "18d", "#FB923C"),
                ("MONTHLY VOL.", "194.6 t", "#F5F4F0"),
                ("BENCH EST. 1RM", "108.5 kg", "#34D399"),
            ],
        },
        "s5": {
            "eyebrow": "TIMERS & PLATE MATH",
            "headline": 'Tabata, countdowns<br><span class="hl">& plate math side-by-side</span>',
            "sub": "Stopwatch, interval timers, and visual Olympic barbell loader side-by-side on desktop.",
            "tabs": ["Stopwatch", "Countdown", "Tabata"],
            "presets": ["30s", "60s", "90s", "120s", "180s"],
            "card_t": "Visual & audio cues in browser",
            "card_s": "30s–180s presets · Work 20s / Rest 10s",
        },
        "s6": {
            "eyebrow": "WEB AI ASSISTANT",
            "headline": 'Plan routines with<br><span class="hl">AI at your keyboard</span>',
            "sub": "Gemini connected to your workout history via 55 local tools — analyze PRs and build splits fast.",
            "breadcrumb": "Home  ›  AI Assistant",
            "new_chat": "+ New conversation",
            "chat_hist": "History",
            "chips": ["Calculate my 1RM", "Build 4-day split", "Last 3 workouts summary"],
        },
        "s7": {
            "eyebrow": "COACHING & SYNC",
            "headline": 'Your full-screen<br><span class="hl">coach workspace</span>',
            "sub": "Manage athletes effortlessly on desktop, keep private coaching notes, and export PDF/PNG reports.",
            "breadcrumb": "Home  ›  Coach Portal",
            "export_pdf": "Export PDF",
            "export_png": "Export PNG",
        },
        "s8": {
            "eyebrow": "THEMES, OFFLINE & EXPORT",
            "headline": 'Dark, Light &<br><span class="hl">100% yours on web</span>',
            "sub": "5 signature color palettes, OLED dimming, offline PWA caching, and JSON, CSV & ICS exports.",
            "breadcrumb": "Home  ›  Settings  ›  Appearance",
            "mode_hdr": "APPEARANCE",
            "modes": [("System", False), ("Light", False), ("Dark", True)],
            "themes_hdr": "THEME PALETTE",
            "themes": [
                ("Vibrant Fitness", "#FB923C", "#7C2D56", True),
                ("Azure Blue", "#3B82F6", "#1D4ED8", False),
                ("Cyan & Orange", "#06B6D4", "#F97316", False),
                ("Magenta & Violet", "#D946EF", "#8B5CF6", False),
                ("Rose & Red", "#FB7185", "#E11D48", False),
            ],
            "oled_lbl": "Dim screen when idle (OLED)",
            "export_lbl": "Backups & data portability · JSON · CSV · ICS",
            "light_greet": "Good morning",
            "light_sub": "Light Mode Preview · Routine Manager Web",
        },
    },
}


def desktop_window_html(
    content_html: str,
    icon_dark: str,
    icon_chalk: str,
    active_nav: str,
    lang: str,
    url_path: str = "",
    topbar_right_html: str = "",
    breadcrumb: str = "",
    light: bool = False,
    active_workout_dot: bool = False,
) -> str:
    dc = DESKTOP_COPY[lang]
    ink = "#1A1614" if light else "#F5F4F0"
    muted = "#6E675E" if light else "#93908A"

    top_nav = [
        ("dashboard", "home"),
        ("exercises", "list"),
        ("routines", "center"),
        ("timer", "timer"),
        ("history", "history"),
    ]
    top_btns = []
    for key, ico in top_nav:
        if ico == "center":
            cls = "web-rail-center active" if active_nav == "routines" else "web-rail-center"
            img_src = icon_dark
            dot_html = '<span class="web-rail-dot"></span>' if active_workout_dot else ""
            top_btns.append(
                f'<div class="{cls}"><img src="{img_src}" style="width:22px;height:22px;object-fit:contain;" />{dot_html}</div>'
            )
        else:
            is_act = active_nav == key
            cls = "web-rail-btn active" if is_act else "web-rail-btn"
            c = "#F5F4F0" if is_act else muted
            top_btns.append(f'<div class="{cls}">{svg_icon(ico, 20, c, 2.0)}</div>')

    bot_btns = []
    for key, ico in [("assistant", "spark"), ("settings", "settings")]:
        is_act = active_nav == key
        cls = "web-rail-btn active" if is_act else "web-rail-btn"
        c = "#F5F4F0" if is_act else muted
        bot_btns.append(f'<div class="{cls}">{svg_icon(ico, 20, c, 2.0)}</div>')

    bc_html = (
        f'<div class="web-breadcrumb" style="color:{muted};">{html.escape(breadcrumb)}</div>'
        if breadcrumb
        else ""
    )
    url_str = f"gym-setcounter.netlify.app{url_path}"
    return f"""
    <div class="browser-bar">
      <div class="traffic-dots">
        <span class="t-dot" style="background:#FF5F56;"></span>
        <span class="t-dot" style="background:#FFBD2E;"></span>
        <span class="t-dot" style="background:#27C93F;"></span>
      </div>
      <div class="url-pill">
        {svg_icon("lock", 12, "#34D399", 2.2)}
        <span>{html.escape(url_str)}</span>
      </div>
      <div style="width:140px; display:flex; justify-content:flex-end;">
        <span class="pwa-pill">{svg_icon("download", 11, "currentColor", 2.3)}{html.escape(dc["pwa_chip"])}</span>
      </div>
    </div>

    <div class="web-shell">
      <header class="web-topbar">
        <div class="web-brand">
          <div class="web-brand-badge">
            <img src="{icon_dark}" style="width:18px; height:18px; object-fit:contain;" />
          </div>
          <span class="web-brand-name">Routine Manager</span>
        </div>
        <div style="display:flex; align-items:center; gap:10px;">
          {topbar_right_html}
        </div>
      </header>

      <div class="web-body">
        <nav class="web-rail">
          <div class="web-rail-top">{"".join(top_btns)}</div>
          <div class="web-rail-bottom">
            <div style="width:28px; height:1px; background:{'#E2DCD3' if light else '#28231F'}; margin-bottom:2px;"></div>
            {"".join(bot_btns)}
          </div>
        </nav>
        <div class="web-main">
          {bc_html}
          {content_html}
        </div>
      </div>
    </div>
    """


def laptop_mockup_html(window_inner_html: str, light: bool = False, style: str = "") -> str:
    scr_cls = "laptop-screen light" if light else "laptop-screen"
    return f"""
    <div class="laptop-wrap" style="{style}">
      <div class="laptop-lid">
        <div class="laptop-cam"></div>
        <div class="{scr_cls}">
          {window_inner_html}
        </div>
      </div>
      <div class="laptop-base">
        <div class="laptop-notch"></div>
      </div>
    </div>
    """


def wrap_desktop_html(
    eyebrow: str,
    headline_html: str,
    subtitle: str,
    left_cards_html: str,
    right_stage_html: str,
    variant: int = 1,
) -> str:
    return f"""<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<style>{DESKTOP_CSS}</style>
</head>
<body>
  <div class="t-canvas">
    <div class="t-bg-grid"></div>
    <div class="bg-glow-1" style="right:-100px; top:-160px; width:1060px; height:1060px;"></div>
    <div class="bg-glow-2" style="left:140px; bottom:-240px; width:800px; height:800px;"></div>
    {tablet_ribbon_svg(variant)}
    <svg class="noise-overlay" viewBox="0 0 1920 1080">
      <filter id="dn"><feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="3" stitchTiles="stitch"/></filter>
      <rect width="1920" height="1080" filter="url(#dn)"/>
    </svg>

    <aside class="d-left">
      <div class="eyebrow-pill" style="align-self:flex-start;"><span class="eyebrow-dot"></span>{html.escape(eyebrow)}</div>
      <h1 class="d-headline">{headline_html}</h1>
      <p class="d-subtitle">{html.escape(subtitle)}</p>
      {f'<div class="t-cards" style="margin-top:30px;">{left_cards_html}</div>' if left_cards_html else ''}
    </aside>

    <main class="d-right">
      <div class="t-floor-glow" style="bottom:36px;"></div>
      {right_stage_html}
    </main>
  </div>
</body>
</html>"""


def d_slide_01_dashboard_web(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s1"]
    t2 = COPY[lang]["s2"]

    left_cards = f"""
    <div class="t-glass" style="padding:16px 20px; display:flex; align-items:center; gap:14px;">
      <div style="width:46px; height:46px; border-radius:13px; background:linear-gradient(135deg,#FB923C,#C2410C); display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("monitor", 23, "#231002", 2.2)}
      </div>
      <div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{dc['card1_k']}</div>
        <div class="display" style="font-size:20px; font-weight:700; color:#F5F4F0; margin-top:2px;">{dc['card1_v']}</div>
        <div style="font-size:13px; color:#93908A; margin-top:1px;">{dc['card1_s']}</div>
      </div>
    </div>
    <div class="t-glass-subtle" style="padding:14px 18px; display:flex; align-items:center; gap:12px;">
      <div style="width:10px; height:10px; border-radius:50%; background:#34D399; box-shadow:0 0 10px #34D399; flex-shrink:0;"></div>
      <span style="font-size:15px; font-weight:600; color:#F5F4F0;">{dc['card2_t']}</span>
    </div>
    """

    top_right = f"""
    <div style="padding:6px 13px; border-radius:99px; background:#1C1917; border:1px solid #2E2823; font-size:13px; font-weight:600; color:#34D399; display:flex; align-items:center; gap:7px;">
      {svg_icon("cloud_ok", 15, "#34D399", 2.1)}<span>{dc['synced']}</span>
    </div>
    <div style="padding:7px 15px; border-radius:99px; background:#FB923C; font-size:13px; font-weight:700; color:#231002;">{dc['new_routine']}</div>
    """

    day_pills = []
    for idx, d in enumerate(dc["days"]):
        if idx in (0, 1, 3):
            bg = "#FB923C" if idx == 3 else "#2A1B11"
            col = "#231002" if idx == 3 else "#FDBA74"
            bd = "border:1.5px solid #FB923C;" if idx < 3 else ""
        else:
            bg, col, bd = "#1E1B18", "#78736C", "border:1px solid #292420;"
        day_pills.append(
            f'<div style="width:36px; height:36px; border-radius:50%; background:{bg}; color:{col}; {bd} display:flex; align-items:center; justify-content:center; font-size:13.5px; font-weight:700;">{d}</div>'
        )

    month_chips_html = []
    for idx, (val, lbl) in enumerate(dc["month_chips"]):
        ico = ("dumbbell", "chart", "trophy")[idx]
        col = "#FDBA74" if idx < 2 else "#FACC15"
        month_chips_html.append(f"""
        <div style="background:#171412; border:1px solid #292420; border-radius:14px; padding:12px 14px; display:flex; align-items:center; gap:10px;">
          {svg_icon(ico, 17, col, 2.0)}
          <div>
            <div class="display tnum" style="font-size:18px; font-weight:700; color:#F5F4F0; line-height:1.05;">{val}</div>
            <div style="font-size:12px; color:#93908A; margin-top:2px;">{lbl}</div>
          </div>
        </div>
        """)

    main_html = f"""
    <div style="padding:20px 26px; display:flex; flex-direction:column; gap:16px; flex:1; min-height:0;">
      <!-- Signature SetCounter Gradient Greeting Hero Banner -->
      <div class="web-hero-banner">
        <div style="position:relative; z-index:2;">
          <div style="font-size:12px; font-weight:650; letter-spacing:0.08em; color:rgba(255,235,220,0.82);">{dc['date']}</div>
          <div class="display" style="font-size:34px; font-weight:700; color:#FFF7F2; margin-top:4px; line-height:1.1;">{dc['greeting']}</div>
          <div style="font-size:14.5px; color:rgba(255,225,210,0.86); margin-top:5px;">{dc['greeting_sub']}</div>
        </div>
        <img src="{icon_chalk}" style="position:absolute; right:26px; top:50%; transform:translateY(-50%) rotate(-28deg); width:112px; height:112px; opacity:0.20; pointer-events:none;" />
      </div>

      <!-- 2-column web dashboard grid -->
      <div style="display:grid; grid-template-columns:1.22fr 0.88fr; gap:16px; flex:1; min-height:0;">
        <div style="display:flex; flex-direction:column; gap:14px;">
          <!-- Scheduled today -->
          <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.28); border-radius:20px; padding:18px 22px; display:flex; flex-direction:column; justify-content:space-between; flex:1;">
            <div>
              <div style="display:flex; align-items:center; justify-content:space-between;">
                <span style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{dc['sched_hdr']}</span>
                <span style="padding:4px 10px; border-radius:99px; background:#351D0E; font-size:11.5px; font-weight:700; color:#FDBA74;">{t2['hero_badge']}</span>
              </div>
              <div class="display" style="font-size:27px; font-weight:700; color:#F5F4F0; margin-top:10px;">{t2['hero_title']}</div>
              <div style="font-size:14px; color:#93908A; margin-top:4px;">{t2['hero_meta']}</div>
              <div style="font-size:13px; color:#6E6A63; margin-top:4px;">{t2['hero_recency']}</div>
            </div>
            <div style="margin-top:14px; height:44px; border-radius:99px; background:#F5F4F0; color:#181412; display:flex; align-items:center; justify-content:center; gap:9px; font-size:15px; font-weight:700;">
              {svg_icon("play", 15, "#181412")}<span>{t2['hero_cta']}</span>
            </div>
          </div>

          <!-- This Month 3 stat chips (SetCounter pattern) -->
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:16px 20px;">
            <div style="display:flex; align-items:center; justify-content:space-between; margin-bottom:12px;">
              <span style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{dc['month_hdr']}</span>
              {svg_icon("chevron_right", 16, "#93908A")}
            </div>
            <div style="display:grid; grid-template-columns:1fr 1fr 1fr; gap:10px;">
              {"".join(month_chips_html)}
            </div>
          </div>
        </div>

        <div style="display:flex; flex-direction:column; gap:14px;">
          <!-- Weekly Streak -->
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:16px 18px;">
            <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#93908A; margin-bottom:12px;">{dc['streak_hdr']}</div>
            <div style="display:flex; justify-content:space-between; gap:6px;">{"".join(day_pills)}</div>
          </div>

          <!-- Active Mesocycle -->
          <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.28); border-radius:20px; padding:16px 18px; flex:1; display:flex; flex-direction:column; justify-content:center;">
            <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{dc['block_hdr']}</div>
            <div class="display" style="font-size:21px; font-weight:700; color:#F5F4F0; margin-top:5px;">{dc['block_val']}</div>
            <div style="display:flex; gap:6px; margin-top:12px;">
              <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:6px; border-radius:99px; background:#FB923C;"></div>
              <div style="flex:1; height:6px; border-radius:99px; background:#FDBA74;"></div>
              <div style="flex:1; height:6px; border-radius:99px; background:#2B2622;"></div>
              <div style="flex:1; height:6px; border-radius:99px; background:#2B2622;"></div>
            </div>
          </div>

          <!-- Last Session -->
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:16px 18px;">
            <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{dc['last_hdr']}</div>
            <div class="tnum" style="font-size:15.5px; font-weight:650; color:#F5F4F0; margin-top:5px;">{dc['last_val']}</div>
          </div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="dashboard",
        lang=lang,
        url_path="/dashboard",
        topbar_right_html=top_right,
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=1)


def d_slide_02_active_workout(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s2"]
    t = COPY[lang]["s1"]
    te = TABLET_EXTRA[lang]
    wt = "82,5" if lang == "es" else "82.5"

    left_cards = f"""
    <div class="t-glass" style="padding:16px 20px; display:flex; align-items:center; gap:14px;">
      <div style="width:46px; height:46px; border-radius:13px; background:linear-gradient(135deg,#FB923C,#C2410C); display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("trophy", 23, "#231002", 2.2)}
      </div>
      <div>
        <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['pr_kicker']}</div>
        <div style="display:flex; align-items:baseline; gap:10px; margin-top:2px;">
          <span class="display tnum" style="font-size:23px; font-weight:700; color:#F5F4F0;">{t['pr_val']}</span>
          <span class="tnum" style="font-size:14px; font-weight:650; color:#34D399;">{t['pr_delta']}</span>
        </div>
      </div>
    </div>
    <div class="t-glass-subtle" style="padding:14px 18px; display:flex; align-items:center; justify-content:space-between; gap:12px;">
      <div style="display:flex; align-items:center; gap:11px;">
        <div style="width:32px; height:32px; border-radius:9px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
          {svg_icon("bell", 17, "#FB923C", 2.2)}
        </div>
        <div>
          <div style="font-size:14px; font-weight:650; color:#F5F4F0;">{t['notif_title']}</div>
          <div style="font-size:13px; color:#93908A;">{t['notif_sub']}</div>
        </div>
      </div>
      <span class="display tnum" style="font-size:21px; font-weight:700; color:#FB923C;">01:45</span>
    </div>
    """

    top_right = f"""
    <span class="tnum" style="font-size:16px; font-weight:700; color:#FDBA74; padding:5px 12px; border-radius:99px; background:#231811;">28:14</span>
    <span style="padding:6px 14px; border-radius:99px; background:#FB923C; color:#231002; font-size:13.5px; font-weight:700;">{dc['finish_web']}</span>
    {svg_icon("more_vert", 18, "#93908A")}
    """

    ex_rows = []
    for idx, (ex_n, sets_lbl, active) in enumerate(te["ex_list"]):
        bg = "#201B17" if active else "transparent"
        border = "border:1px solid rgba(251,146,60,0.42);" if active else "border-bottom:1px solid #221E1A;"
        num_bg = "#FB923C" if active else "#1E1A17"
        num_col = "#231002" if active else "#93908A"
        ex_rows.append(f"""
        <div style="display:flex; align-items:center; gap:11px; padding:12px 14px; border-radius:14px; background:{bg}; {border}">
          <div class="tnum" style="width:28px; height:28px; border-radius:50%; background:{num_bg}; color:{num_col}; display:flex; align-items:center; justify-content:center; font-size:13.5px; font-weight:800; flex-shrink:0;">{idx + 1}</div>
          <div style="min-width:0;">
            <div style="font-size:15px; font-weight:{'700' if active else '600'}; color:{'#F5F4F0' if active else '#D1CFC9'}; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;">{ex_n}</div>
            <div class="tnum" style="font-size:12.5px; color:{'#FDBA74' if active else '#78736C'}; margin-top:2px;">{sets_lbl}</div>
          </div>
        </div>
        """)

    main_html = f"""
    <div style="height:3px; background:#241F1B; width:100%; flex-shrink:0;">
      <div style="height:100%; width:42%; background:linear-gradient(90deg, #FB923C, #FDBA74);"></div>
    </div>
    <div style="flex:1; min-height:0; display:grid; grid-template-columns:310px 1fr;">
      <div style="border-right:1px solid #24201D; padding:18px 14px; display:flex; flex-direction:column; gap:8px;">
        <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#78736C; padding:0 6px 6px 6px;">{te['exercises_hdr']}</div>
        {"".join(ex_rows)}
      </div>
      <div style="padding:26px 32px 24px 32px; display:flex; flex-direction:column; justify-content:space-between;">
        <div style="display:flex; align-items:flex-start; justify-content:space-between; gap:14px;">
          <div>
            <div style="display:flex; align-items:center; gap:9px;">
              <span class="display" style="font-size:32px; font-weight:700; color:#F5F4F0; letter-spacing:-0.02em;">{t['ex_name']}</span>
              {svg_icon("info", 18, "#78736C")}
            </div>
            <div class="tnum" style="font-size:15px; color:#93908A; margin-top:5px;">{t['target']}</div>
          </div>
          <div style="display:flex; align-items:center; gap:8px;">
            <span class="tnum" style="height:36px; padding:0 13px; border-radius:99px; background:#351D0E; border:1px solid rgba(251,146,60,0.28); color:#FDBA74; font-size:14px; font-weight:650; display:flex; align-items:center;">✓ 1</span>
            <span class="tnum" style="height:36px; padding:0 13px; border-radius:99px; background:#351D0E; border:1px solid rgba(251,146,60,0.28); color:#FDBA74; font-size:14px; font-weight:650; display:flex; align-items:center;">✓ 2</span>
            <span class="tnum" style="height:36px; padding:0 16px; border-radius:99px; background:#FB923C; color:#231002; font-size:14px; font-weight:700; display:flex; align-items:center;">{t['set_active']}</span>
            <span class="tnum" style="height:36px; width:36px; border-radius:99px; background:#1E1A17; color:#93908A; font-size:14px; font-weight:600; display:flex; align-items:center; justify-content:center;">4</span>
          </div>
        </div>

        <div style="display:grid; grid-template-columns:1fr 1fr; gap:20px; margin:8px 0;">
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:20px 18px; display:flex; flex-direction:column; align-items:center;">
            <div style="font-size:12px; font-weight:700; letter-spacing:0.12em; color:#78736C;">KG</div>
            <div style="width:100%; display:flex; align-items:center; justify-content:space-between; margin-top:10px;">
              <div style="width:46px; height:46px; border-radius:50%; background:#231F1B; display:flex; align-items:center; justify-content:center; font-size:24px;">−</div>
              <span class="display tnum" style="font-size:52px; font-weight:700; color:#F5F4F0; line-height:1;">{wt}</span>
              <div style="width:46px; height:46px; border-radius:50%; background:#231F1B; display:flex; align-items:center; justify-content:center; font-size:24px;">+</div>
            </div>
          </div>
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:20px 18px; display:flex; flex-direction:column; align-items:center;">
            <div style="font-size:12px; font-weight:700; letter-spacing:0.12em; color:#78736C;">REPS</div>
            <div style="width:100%; display:flex; align-items:center; justify-content:space-between; margin-top:10px;">
              <div style="width:46px; height:46px; border-radius:50%; background:#231F1B; display:flex; align-items:center; justify-content:center; font-size:24px;">−</div>
              <span class="display tnum" style="font-size:52px; font-weight:700; color:#F5F4F0; line-height:1;">6</span>
              <div style="width:46px; height:46px; border-radius:50%; background:#231F1B; display:flex; align-items:center; justify-content:center; font-size:24px;">+</div>
            </div>
          </div>
        </div>

        <div style="text-align:center; font-size:15px; color:#93908A;">
          {t['last_time']} &middot; <span style="color:#FB923C; font-weight:650;">{t['plates']}</span> &middot; {t['rpe_notes']}
        </div>

        <div style="display:grid; grid-template-columns:1fr 1.25fr; gap:16px;">
          <div style="background:#1B1815; border:1px solid #2B2520; border-radius:18px; padding:14px 20px; display:flex; flex-direction:column; justify-content:space-between;">
            <div style="display:flex; align-items:center; justify-content:space-between;">
              <div style="display:flex; align-items:center; gap:8px;">
                {svg_icon("timer", 17, "#FB923C", 2.1)}
                <span style="font-size:15px; font-weight:650; color:#FB923C;">{t['rest']}</span>
              </div>
              <span class="display tnum" style="font-size:27px; font-weight:700; color:#F5F4F0;">01:45</span>
            </div>
            <div style="height:4px; border-radius:99px; background:#2A241E; overflow:hidden; margin-top:8px;">
              <div style="height:100%; width:64%; background:#FB923C; border-radius:99px;"></div>
            </div>
          </div>
          <div style="background:#FB923C; color:#231002; border-radius:99px; display:flex; align-items:center; justify-content:center; gap:10px; font-size:19px; font-weight:700; box-shadow:0 8px 26px rgba(251,146,60,0.34);">
            {svg_icon("check", 21, "#231002", 2.8)}
            <span>{t['cta']}</span>
          </div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="routines",
        lang=lang,
        url_path="/workout/active",
        topbar_right_html=top_right,
        active_workout_dot=True,
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=2)


def d_slide_03_routines_templates(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s3"]
    t3 = COPY[lang]["s3"]

    left_cards = f"""
    <div class="t-glass" style="padding:16px 20px;">
      <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t3['ss_badge']}</div>
      <div style="font-size:18px; font-weight:700; color:#F5F4F0; margin-top:4px;">{dc['card1_t']}</div>
      <div style="font-size:13.5px; color:#93908A; margin-top:4px;">{dc['card1_s']}</div>
    </div>
    """

    top_right = f"""
    <span style="padding:6px 14px; border-radius:99px; background:#FB923C; color:#231002; font-size:13px; font-weight:700;">{DESKTOP_COPY[lang]['s1']['new_routine']}</span>
    {svg_icon("more_vert", 18, "#93908A")}
    """

    bars = []
    for idx, (wk, hp, col) in enumerate(zip(t3["ramp_weeks"], [28, 42, 56, 72, 86, 36], ["#351D0E", "#7C2D12", "#C2410C", "#FB923C", "#FDBA74", "#2B2622"])):
        glow = "box-shadow:0 0 12px rgba(251,146,60,0.4);" if idx == 3 else ""
        bars.append(f"""
        <div style="display:flex; flex-direction:column; align-items:center; gap:3px; width:24px;">
          <div style="width:20px; height:{hp // 2}px; border-radius:4px; background:{col}; {glow}"></div>
          <span class="tnum" style="font-size:10.5px; color:{'#FDBA74' if idx == 3 else '#78736C'}; font-weight:700;">{wk}</span>
        </div>
        """)

    cards_html = []
    for title, badge, meta, active in dc["tpls"]:
        bg = "#201914" if active else "#1B1815"
        bd = "border:1.5px solid rgba(251,146,60,0.55);" if active else "border:1px solid #2A2520;"
        b_bg = "#FB923C" if active else "#2A241E"
        b_col = "#231002" if active else "#D1CFC9"
        cards_html.append(f"""
        <div style="background:{bg}; {bd} border-radius:18px; padding:16px 18px; display:flex; flex-direction:column; justify-content:space-between; gap:10px;">
          <div style="display:flex; align-items:center; justify-content:space-between; gap:8px;">
            <span style="padding:3px 9px; border-radius:99px; background:{b_bg}; color:{b_col}; font-size:11px; font-weight:700;">{badge}</span>
            {svg_icon("chevron_right", 16, "#FB923C" if active else "#78736C")}
          </div>
          <div>
            <div class="display" style="font-size:19px; font-weight:700; color:#F5F4F0;">{title}</div>
            <div style="font-size:13px; color:#93908A; margin-top:4px;">{meta}</div>
          </div>
        </div>
        """)

    main_html = f"""
    <div style="padding:14px 26px 22px 26px; display:flex; flex-direction:column; gap:16px; flex:1; min-height:0;">
      <!-- Mesocycle Header Card -->
      <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.32); border-radius:20px; padding:16px 22px; display:flex; align-items:center; justify-content:space-between; gap:20px;">
        <div>
          <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t3['ramp_title']}</div>
          <div class="display" style="font-size:25px; font-weight:700; color:#F5F4F0; margin-top:3px;">{dc['block_title']}</div>
          <div style="font-size:13.5px; color:#FDBA74; margin-top:4px;">{dc['block_badge']} &middot; {t3['adh_val']}</div>
        </div>
        <div style="display:flex; align-items:flex-end; gap:8px; background:#14110F; border:1px solid #28231E; border-radius:14px; padding:10px 14px;">
          {"".join(bars)}
        </div>
      </div>

      <div style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{dc['tpl_hdr']}</div>

      <div style="display:grid; grid-template-columns:1fr 1fr 1fr; gap:14px; flex:1; min-height:0;">
        {"".join(cards_html)}
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="routines",
        lang=lang,
        url_path="/routines/templates",
        topbar_right_html=top_right,
        breadcrumb=dc["breadcrumb"],
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=3)


def d_slide_04_progress_analytics(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s4"]
    t = COPY[lang]["s4"]

    left_cards = f"""
    <div class="t-glass" style="padding:14px 18px; display:flex; align-items:center; gap:12px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("ruler", 20, "#FB923C", 2.0)}
      </div>
      <div>
        <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{t['bw_kicker']}</div>
        <div class="display tnum" style="font-size:19px; font-weight:700; color:#F5F4F0; margin-top:2px;">{t['bw_val']}</div>
      </div>
    </div>
    """

    top_right = f"""
    <div style="background:#14110F; border:1px solid #2A2520; border-radius:99px; padding:3px; display:flex; gap:4px; font-size:12.5px; font-weight:650;">
      <span style="padding:5px 12px; color:#93908A;">{t['segs'][0]}</span>
      <span style="padding:5px 12px; border-radius:99px; background:#2B241E; color:#F5F4F0;">{t['segs'][1]}</span>
      <span style="padding:5px 12px; color:#93908A;">{t['segs'][2]}</span>
    </div>
    {svg_icon("share", 18, "#93908A")}
    """

    kpi_html = []
    for k, v, col in dc["kpis"]:
        kpi_html.append(f"""
        <div style="background:#1B1815; border:1px solid #2A2520; border-radius:16px; padding:12px 16px;">
          <div style="font-size:11px; font-weight:700; letter-spacing:0.09em; color:#78736C;">{k}</div>
          <div class="display tnum" style="font-size:25px; font-weight:700; color:{col}; margin-top:3px;">{v}</div>
        </div>
        """)

    palette = ["#231E1A", "#4D2810", "#9A3412", "#EA580C", "#FB923C"]
    heat_pattern = [
        [0, 1, 2, 4, 0, 3, 4],
        [3, 4, 0, 3, 1, 4, 2],
        [3, 4, 2, 0, 4, 3, 0],
        [2, 4, 3, 4, 2, 1, 4],
    ]
    heat_rows = []
    for row in heat_pattern:
        cells = "".join(
            f'<div style="width:42px; height:42px; border-radius:9px; background:{palette[lvl]};"></div>'
            for lvl in row
        )
        heat_rows.append(f'<div style="display:flex; gap:9px; justify-content:center;">{cells}</div>')

    m_bars = []
    for m_name, m_sets, pct in t["muscles"]:
        m_bars.append(f"""
        <div style="display:flex; flex-direction:column; gap:4px;">
          <div style="display:flex; justify-content:space-between; font-size:13px;">
            <span style="font-weight:600; color:#F5F4F0;">{m_name}</span>
            <span class="tnum" style="color:#93908A;">{m_sets}</span>
          </div>
          <div style="height:6px; border-radius:99px; background:#2A241E;">
            <div style="width:{pct}%; height:100%; border-radius:99px; background:linear-gradient(90deg, #EA580C, #FDBA74);"></div>
          </div>
        </div>
        """)

    main_html = f"""
    <div style="padding:12px 26px 20px 26px; display:flex; flex-direction:column; gap:14px; flex:1; min-height:0;">
      <div style="display:grid; grid-template-columns:repeat(4, 1fr); gap:12px;">{"".join(kpi_html)}</div>
      <div style="display:grid; grid-template-columns:1fr 1fr; gap:16px; flex:1; min-height:0;">
        <!-- Heatmap Calendar -->
        <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:18px 20px; display:flex; flex-direction:column; justify-content:space-between;">
          <div style="display:flex; justify-content:space-between; align-items:center;">
            <span style="font-size:18px; font-weight:700; color:#F5F4F0;">{t['month']}</span>
            <div style="display:flex; gap:5px;">
              <span style="width:10px;height:10px;border-radius:3px;background:#4D2810;"></span>
              <span style="width:10px;height:10px;border-radius:3px;background:#9A3412;"></span>
              <span style="width:10px;height:10px;border-radius:3px;background:#EA580C;"></span>
              <span style="width:10px;height:10px;border-radius:3px;background:#FB923C;"></span>
            </div>
          </div>
          <div style="display:flex; flex-direction:column; gap:9px; margin:10px 0;">{"".join(heat_rows)}</div>
          <div class="tnum" style="font-size:13px; color:#93908A;">{t['month_sum']}</div>
        </div>

        <!-- Chart + Sub-muscles -->
        <div style="display:flex; flex-direction:column; gap:12px;">
          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:16px 20px;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <div>
                <div style="font-size:11px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{t['chart_kicker']}</div>
                <div class="display tnum" style="font-size:28px; font-weight:700; color:#F5F4F0; margin-top:2px;">{t['chart_val']}</div>
              </div>
              <span class="tnum" style="padding:5px 11px; border-radius:99px; background:#0F2E22; border:1px solid rgba(52,211,153,0.40); font-size:12.5px; font-weight:700; color:#34D399;">{t['chart_badge']}</span>
            </div>
            <svg viewBox="0 0 380 86" style="width:100%; height:82px; margin-top:6px;">
              <defs>
                <linearGradient id="dChartFill" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stop-color="#FB923C" stop-opacity="0.34"/>
                  <stop offset="100%" stop-color="#FB923C" stop-opacity="0"/>
                </linearGradient>
              </defs>
              <path d="M 14 70 L 122 52 L 234 38 L 366 14 L 366 84 L 14 84 Z" fill="url(#dChartFill)"/>
              <path d="M 14 70 L 122 52 L 234 38 L 366 14" stroke="#FB923C" stroke-width="3.2" fill="none" stroke-linecap="round"/>
              <circle cx="122" cy="52" r="4" fill="#FB923C"/>
              <circle cx="234" cy="38" r="4" fill="#FB923C"/>
              <circle cx="366" cy="14" r="5.5" fill="#F5F4F0" stroke="#FB923C" stroke-width="3"/>
            </svg>
            <div style="display:flex; justify-content:space-between; font-size:11.5px; color:#78736C; padding:0 6px;">
              {"".join(f'<span>{m}</span>' for m in t['chart_months'])}
            </div>
          </div>

          <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:15px 20px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#93908A;">{t['muscle_hdr']}</span>
              <span style="padding:3px 9px; border-radius:99px; background:#351D0E; font-size:11.5px; font-weight:700; color:#FDBA74;">{t['det']}</span>
            </div>
            {"".join(m_bars)}
          </div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="history",
        lang=lang,
        url_path="/history",
        topbar_right_html=top_right,
        breadcrumb=dc["breadcrumb"],
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=4)


def d_slide_05_timer_tools(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s5"]
    t = COPY[lang]["s5"]

    left_cards = f"""
    <div class="t-glass" style="padding:15px 19px; display:flex; align-items:center; gap:13px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("timer", 20, "#FB923C", 2.1)}
      </div>
      <div>
        <div style="font-size:15.5px; font-weight:700; color:#F5F4F0;">{dc['card_t']}</div>
        <div style="font-size:13px; color:#93908A; margin-top:2px;">{dc['card_s']}</div>
      </div>
    </div>
    """

    bar_opts = ["20 kg", "15 kg", "10 kg", t["none"]]
    bar_pills = []
    for idx, bo in enumerate(bar_opts):
        st = "border:1.5px solid #FB923C; background:#351D0E; color:#FDBA74;" if idx == 0 else "border:1px solid #2A2520; background:#1B1815; color:#93908A;"
        bar_pills.append(f'<span class="tnum" style="padding:6px 13px; border-radius:99px; font-size:13px; font-weight:650; {st}">{bo}</span>')

    plates_cfg = [
        ("25 kg", "#EF4444", 124, 24),
        ("20 kg", "#3B82F6", 110, 22),
        ("5 kg", "#E5E5E5", 82, 16),
        ("2,5 kg" if lang == "es" else "2.5 kg", "#EF4444", 66, 13),
    ]
    plate_shapes = "".join(
        f'<div style="width:{w}px; height:{h}px; border-radius:6px; background:{c}; box-shadow:inset 0 2px 3px rgba(255,255,255,0.28), 0 4px 10px rgba(0,0,0,0.4);"></div>'
        for _, c, h, w in plates_cfg
    )
    plate_tiles = "".join(
        f'<div style="background:#14110F; border:1px solid #29241F; border-radius:12px; padding:10px;"><div class="tnum" style="font-size:14.5px; font-weight:700; color:#F5F4F0;">1× {lbl}</div><div style="font-size:11px; color:#93908A;">{t["each_side"]}</div></div>'
        for lbl, _, _, _ in plates_cfg
    )
    presets_html = "".join(
        f'<span class="tnum" style="padding:6px 11px; border-radius:99px; background:{"#351D0E" if p == "90s" else "#14110F"}; border:1px solid {"#FB923C" if p == "90s" else "#2A2520"}; font-size:12.5px; font-weight:650; color:{"#FDBA74" if p == "90s" else "#93908A"};">{p}</span>'
        for p in dc["presets"]
    )

    main_html = f"""
    <div style="padding:18px 26px 22px 26px; display:flex; flex-direction:column; gap:16px; flex:1; min-height:0;">
      <!-- 3-Tab Switch matching live SetCounter /timer -->
      <div style="display:flex; align-items:center; justify-content:space-between;">
        <div style="display:inline-flex; background:#1B1815; border:1px solid #2A2520; border-radius:99px; padding:4px; gap:6px;">
          <span style="padding:7px 18px; font-size:14px; font-weight:600; color:#93908A;">{dc['tabs'][0]}</span>
          <span style="padding:7px 18px; font-size:14px; font-weight:600; color:#93908A;">{dc['tabs'][1]}</span>
          <span style="padding:7px 20px; border-radius:99px; background:#FB923C; color:#231002; font-size:14px; font-weight:700;">{dc['tabs'][2]}</span>
        </div>
        <div style="display:flex; gap:8px;">{"".join(bar_pills)}</div>
      </div>

      <div style="display:grid; grid-template-columns:0.95fr 1.15fr; gap:16px; flex:1; min-height:0;">
        <!-- Tabata + Countdown Presets -->
        <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.34); border-radius:22px; padding:22px; display:flex; flex-direction:column; align-items:center; justify-content:space-between;">
          <div style="font-size:12.5px; font-weight:700; letter-spacing:0.10em; color:#FB923C;">{t['tabata_badge']}</div>
          <div style="position:relative; width:200px; height:200px; display:flex; align-items:center; justify-content:center;">
            <svg viewBox="0 0 180 180" style="width:190px; height:190px; transform:rotate(-90deg);">
              <circle cx="90" cy="90" r="76" stroke="#28221D" stroke-width="14" fill="none"/>
              <circle cx="90" cy="90" r="76" stroke="#FB923C" stroke-width="14" fill="none" stroke-linecap="round" stroke-dasharray="477" stroke-dashoffset="110"/>
            </svg>
            <div style="position:absolute; text-align:center;">
              <div class="display tnum" style="font-size:44px; font-weight:700; color:#F5F4F0; line-height:1;">00:18</div>
              <div class="tnum" style="font-size:15px; font-weight:600; color:#FDBA74; margin-top:4px;">6 / 8</div>
            </div>
          </div>
          <div style="font-size:14px; font-weight:650; color:#D1CFC9;">{t['tabata_phase']}</div>
          <div style="display:flex; flex-wrap:wrap; justify-content:center; gap:7px;">{presets_html}</div>
        </div>

        <!-- Plate Calculator Panel -->
        <div style="background:#1B1815; border:1px solid #2A2520; border-radius:22px; padding:22px 24px; display:flex; flex-direction:column; justify-content:space-between;">
          <div style="display:flex; justify-content:space-between; align-items:flex-end;">
            <div>
              <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#78736C;">{t['achieved_hdr']}</div>
              <div class="display tnum" style="font-size:44px; font-weight:700; color:#F5F4F0; line-height:1; margin-top:3px;">{"125,0 kg" if lang == "es" else "125.0 kg"}</div>
            </div>
            <div style="background:#14110F; border:1px solid #2A2520; border-radius:99px; padding:6px 14px; display:flex; align-items:center; gap:12px;">
              <span style="font-size:20px; color:#93908A;">−</span>
              <span class="tnum" style="font-size:14px; font-weight:650; color:#F5F4F0;">{"2,5 kg" if lang == "es" else "2.5 kg"}</span>
              <span style="font-size:20px; color:#93908A;">+</span>
            </div>
          </div>

          <div style="display:flex; align-items:center; justify-content:center; padding:8px 0;">
            <div style="width:52px; height:16px; border-radius:4px 0 0 4px; background:#6E6B66;"></div>
            <div style="width:12px; height:38px; border-radius:3px; background:#8A8680;"></div>
            <div style="display:flex; align-items:center; gap:4px; margin:0 4px;">{plate_shapes}</div>
            <div style="flex:1; height:14px; background:linear-gradient(180deg,#6E6B66,#3E3B37); border-radius:0 4px 4px 0;"></div>
          </div>

          <div style="display:grid; grid-template-columns:repeat(4, 1fr); gap:10px;">{plate_tiles}</div>
          <div style="height:44px; border-radius:99px; background:#F5F4F0; color:#181412; display:flex; align-items:center; justify-content:center; font-size:16px; font-weight:700;">{t['use_cta']}</div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="timer",
        lang=lang,
        url_path="/timer",
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=5)


def d_slide_06_ai_assistant(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s6"]
    t = COPY[lang]["s6"]

    left_cards = f"""
    <div class="t-glass" style="padding:14px 18px; display:flex; align-items:center; gap:12px;">
      <div style="width:38px; height:38px; border-radius:11px; background:#FB923C; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("spark", 20, "#231002", 2.2)}
      </div>
      <span style="font-size:16px; font-weight:650; color:#F5F4F0;">{t['f_tools']}</span>
    </div>
    <div class="t-glass-subtle" style="padding:14px 18px; display:flex; align-items:center; gap:12px;">
      <div style="width:38px; height:38px; border-radius:11px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("lock", 19, "#FB923C", 2.1)}
      </div>
      <span style="font-size:15px; font-weight:600; color:#D1CFC9;">{t['f_byok']}</span>
    </div>
    """

    top_right = f"""
    <span style="padding:6px 13px; border-radius:99px; background:#231E1A; border:1px solid #352D26; font-size:12.5px; font-weight:650; color:#F5F4F0;">{dc['new_chat']}</span>
    <span style="padding:6px 13px; border-radius:99px; background:#1B1815; border:1px solid #2A2520; font-size:12.5px; font-weight:600; color:#93908A;">{dc['chat_hist']}</span>
    """

    ex_cards = "".join(
        f'<div style="background:#14110F; border:1px solid #2A2520; border-radius:14px; padding:12px 14px; display:flex; flex-direction:column; gap:5px;"><span style="font-size:14.5px; font-weight:700; color:#F5F4F0;">{ex_n}</span><span class="tnum" style="font-size:13px; font-weight:650; color:#FB923C;">{meta}</span></div>'
        for ex_n, meta in t["ai_rows"]
    )
    quick_chips = "".join(
        f'<span style="padding:6px 12px; border-radius:99px; background:#1B1815; border:1px solid #2E2823; font-size:12.5px; color:#D1CFC9;">{c}</span>'
        for c in dc["chips"]
    )

    main_html = f"""
    <div style="padding:14px 32px 20px 32px; display:flex; flex-direction:column; gap:14px; flex:1; min-height:0;">
      <div style="display:flex; justify-content:flex-end;">
        <div style="background:#351D0E; border:1px solid rgba(251,146,60,0.40); border-radius:18px 18px 4px 18px; padding:12px 18px; max-width:660px; font-size:15.5px; line-height:1.42; color:#F5F4F0;">
          {t['user_msg']}
        </div>
      </div>

      <div style="display:flex; flex-wrap:wrap; gap:10px;">
        <div style="background:#1B1815; border:1px solid rgba(52,211,153,0.34); border-radius:10px; padding:7px 12px; display:inline-flex; align-items:center; gap:7px; font-size:12.5px; color:#34D399;">
          {svg_icon("check", 13, "#34D399", 2.5)}<span>{t['tool_1']}</span>
        </div>
        <div style="background:#1B1815; border:1px solid rgba(52,211,153,0.34); border-radius:10px; padding:7px 12px; display:inline-flex; align-items:center; gap:7px; font-size:12.5px; color:#34D399;">
          {svg_icon("check", 13, "#34D399", 2.5)}<span>{t['tool_2']}</span>
        </div>
      </div>

      <div style="background:#1B1815; border:1px solid #2A2520; border-radius:20px; padding:18px 22px; display:flex; flex-direction:column; gap:12px;">
        <div style="display:flex; align-items:center; gap:9px;">
          <div style="width:26px; height:26px; border-radius:8px; background:#351D0E; display:flex; align-items:center; justify-content:center;">
            {svg_icon("spark", 14, "#FB923C", 2.1)}
          </div>
          <span style="font-size:14.5px; font-weight:700; color:#FDBA74;">{t['coach_role']}</span>
        </div>
        <p style="font-size:15.5px; line-height:1.45; color:#D1CFC9;">{t['ai_p1']}</p>
        <div style="display:grid; grid-template-columns:1fr 1fr 1fr; gap:12px;">{ex_cards}</div>
      </div>

      <div style="margin-top:auto; display:flex; flex-direction:column; gap:10px;">
        <div style="display:flex; gap:8px;">{quick_chips}</div>
        <div style="background:#14110F; border:1.5px solid #FB923C; border-radius:99px; padding:9px 10px 9px 20px; display:flex; align-items:center; justify-content:space-between; box-shadow:0 0 22px rgba(251,146,60,0.14);">
          <span style="font-size:15px; color:#78736C;">{t['input_ph']}</span>
          <div style="width:38px; height:38px; border-radius:50%; background:#FB923C; display:flex; align-items:center; justify-content:center;">
            {svg_icon("send", 17, "#231002", 2.2)}
          </div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="assistant",
        lang=lang,
        url_path="/assistant",
        topbar_right_html=top_right,
        breadcrumb=dc["breadcrumb"],
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=6)


def d_slide_07_coaching_sync(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s7"]
    t = COPY[lang]["s7"]

    left_cards = f"""
    <div class="t-glass" style="padding:15px 19px; display:flex; align-items:center; gap:13px;">
      <div style="width:42px; height:42px; border-radius:12px; background:#351D0E; display:flex; align-items:center; justify-content:center; flex-shrink:0;">
        {svg_icon("cloud_sync", 21, "#FB923C", 2.1)}
      </div>
      <div>
        <div style="display:flex; align-items:center; gap:7px;">
          <span style="width:8px; height:8px; border-radius:50%; background:#34D399;"></span>
          <span style="font-size:12px; font-weight:700; letter-spacing:0.10em; color:#34D399;">{t['sync_badge']}</span>
        </div>
        <div style="font-size:15px; font-weight:650; color:#F5F4F0; margin-top:2px;">{t['sync_sub']}</div>
      </div>
    </div>
    """

    top_right = f"""
    <span style="padding:5px 12px; border-radius:99px; background:#1B1815; border:1px solid #2E2823; font-size:12.5px; font-weight:650; color:#F5F4F0;">{t['c_nav'][0]}</span>
    <span style="padding:5px 12px; border-radius:99px; background:#1B1815; border:1px solid #2A2520; font-size:12.5px; color:#93908A;">{t['c_nav'][1]}</span>
    <span style="padding:5px 12px; border-radius:99px; background:#351D0E; font-size:12.5px; font-weight:700; color:#FDBA74;">{t['athlete_chip']}</span>
    """

    client_rows = []
    for init, name, meta, active in t["clients"]:
        bg = "#201914" if active else "#1B1815"
        bd = "border:1.5px solid rgba(251,146,60,0.45);" if active else "border:1px solid #2A2520;"
        dot = '<span style="width:8px;height:8px;border-radius:50%;background:#34D399;"></span>' if active else ""
        client_rows.append(f"""
        <div style="background:{bg}; {bd} border-radius:16px; padding:13px 16px; display:flex; align-items:center; gap:12px;">
          <div style="width:40px; height:40px; border-radius:50%; background:#351D0E; color:#FDBA74; display:flex; align-items:center; justify-content:center; font-size:17px; font-weight:700;">{init}</div>
          <div style="flex:1; min-width:0;">
            <div style="display:flex; align-items:center; gap:7px;">
              <span style="font-size:16px; font-weight:700; color:#F5F4F0;">{name}</span>{dot}
            </div>
            <div style="font-size:12.5px; color:#93908A; margin-top:2px;">{meta}</div>
          </div>
          {svg_icon("chevron_right", 17, "#78736C")}
        </div>
        """)

    stat_boxes = "".join(
        f'<div style="background:#14110F; border:1px solid #28231E; border-radius:12px; padding:10px 12px;"><div class="display tnum" style="font-size:19px; font-weight:700; color:#F5F4F0;">{v}</div><div style="font-size:10.5px; color:#78736C; font-weight:700; margin-top:2px;">{lbl}</div></div>'
        for v, lbl in t["report_stats"]
    )

    main_html = f"""
    <div style="padding:14px 26px 22px 26px; display:grid; grid-template-columns:1fr 1fr; gap:18px; flex:1; min-height:0;">
      <div style="display:flex; flex-direction:column; gap:11px;">
        <div class="display" style="font-size:24px; font-weight:700; color:#F5F4F0;">{t['title']}</div>
        {"".join(client_rows)}
      </div>

      <div style="display:flex; flex-direction:column; gap:14px;">
        <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.28); border-radius:18px; padding:16px 18px;">
          <div style="display:flex; justify-content:space-between; align-items:center;">
            <span style="font-size:11.5px; font-weight:700; letter-spacing:0.08em; color:#FB923C;">{t['note_hdr']}</span>
            <span style="font-size:11.5px; color:#78736C;">{t['note_sub']}</span>
          </div>
          <p style="font-size:14.5px; line-height:1.42; color:#D1CFC9; margin-top:8px;">{t['note_body']}</p>
        </div>

        <div style="background:#1B1815; border:1px solid #2A2520; border-radius:18px; padding:18px; flex:1; display:flex; flex-direction:column; justify-content:space-between;">
          <div>
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#FDBA74;">{t['report_tag']}</span>
              {svg_icon("pdf", 18, "#FB923C", 2.0)}
            </div>
            <div class="display" style="font-size:23px; font-weight:700; color:#F5F4F0; margin-top:8px;">{t['report_title']}</div>
          </div>
          <div style="display:grid; grid-template-columns:1fr 1fr 1fr; gap:10px; margin:12px 0;">{stat_boxes}</div>
          <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px;">
            <span style="padding:10px; border-radius:99px; background:#FB923C; color:#231002; font-size:13.5px; font-weight:700; text-align:center;">{dc['export_pdf']}</span>
            <span style="padding:10px; border-radius:99px; background:#231E1A; border:1px solid #383029; color:#F5F4F0; font-size:13.5px; font-weight:650; text-align:center;">{dc['export_png']}</span>
          </div>
        </div>
      </div>
    </div>
    """

    win = desktop_window_html(
        main_html,
        icon_dark,
        icon_chalk,
        active_nav="dashboard",
        lang=lang,
        url_path="/coach",
        topbar_right_html=top_right,
        breadcrumb=dc["breadcrumb"],
    )
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, laptop_mockup_html(win), variant=7)


def d_slide_08_themes_pwa(lang: str, icon_chalk: str, icon_dark: str) -> str:
    dc = DESKTOP_COPY[lang]["s8"]
    t = COPY[lang]["s8"]
    sd = DESKTOP_COPY[lang]["s1"]

    swatches_left = "".join(
        f'<div style="display:flex; flex-direction:column; align-items:center; gap:5px;"><div style="width:36px; height:36px; border-radius:50%; background:{hex_col}; {"box-shadow:0 0 0 3px #14110F, 0 0 0 5px #FB923C;" if act else ""}"></div><span style="font-size:11.5px; font-weight:{"700" if act else "500"}; color:{"#F5F4F0" if act else "#93908A"};">{name}</span></div>'
        for name, hex_col, act in t["palettes"]
    )
    trust_chips = "".join(
        f'<div style="padding:7px 13px; border-radius:99px; background:#1B1815; border:1px solid rgba(251,146,60,0.28); font-size:13px; font-weight:600; color:#F5F4F0;">{tr}</div>'
        for tr in t["trust"]
    )
    left_cards = f"""
    <div class="t-glass" style="padding:16px 20px; display:flex; flex-direction:column; gap:14px;">
      <div style="display:flex; justify-content:space-between; align-items:center;">{swatches_left}</div>
      <div style="display:flex; flex-wrap:wrap; gap:8px;">{trust_chips}</div>
    </div>
    """

    # Light mode background window (SetCounter warm-ivory dashboard)
    light_content = f"""
    <div style="padding:20px 26px; display:flex; flex-direction:column; gap:14px;">
      <div class="web-hero-banner">
        <div style="font-size:12px; font-weight:650; color:rgba(255,235,220,0.85);">{sd['date']}</div>
        <div class="display" style="font-size:32px; font-weight:700; color:#FFF7F2; margin-top:4px;">{dc['light_greet']}</div>
        <div style="font-size:14px; color:rgba(255,225,210,0.9); margin-top:4px;">{dc['light_sub']}</div>
      </div>
      <div style="background:#FFFFFF; border:1px solid #E5DFD5; border-radius:18px; padding:18px 20px;">
        <div style="font-size:12px; font-weight:700; color:#C2410C;">{t['light_badge']}</div>
        <div class="display" style="font-size:24px; font-weight:700; color:#1A1614; margin-top:4px;">{COPY[lang]['s2']['hero_title']}</div>
      </div>
    </div>
    """
    light_win_inner = desktop_window_html(
        light_content,
        icon_dark,
        icon_chalk,
        active_nav="dashboard",
        lang=lang,
        url_path="/dashboard",
        light=True,
    )

    # Dark mode foreground window (/settings -> Apariencia)
    mode_btns = "".join(
        f'<div style="flex:1; padding:11px; border-radius:12px; background:{"#FB923C" if act else "#14110F"}; border:1px solid {"#FB923C" if act else "#2A2520"}; color:{"#231002" if act else "#D1CFC9"}; font-size:14.5px; font-weight:700; text-align:center;">{lbl}</div>'
        for lbl, act in dc["modes"]
    )
    theme_tiles = []
    for name, c1, c2, act in dc["themes"]:
        bd = "border:1.5px solid #FB923C; background:#241B14;" if act else "border:1px solid #2A2520; background:#1B1815;"
        theme_tiles.append(f"""
        <div style="{bd} border-radius:16px; padding:13px 12px; display:flex; flex-direction:column; align-items:center; gap:9px;">
          <div style="width:42px; height:42px; border-radius:50%; background:linear-gradient(135deg, {c1} 50%, {c2} 50%); border:2px solid #F5F4F0;"></div>
          <span style="font-size:12.5px; font-weight:{"700" if act else "600"}; color:{"#FDBA74" if act else "#D1CFC9"}; text-align:center;">{name}</span>
        </div>
        """)

    dark_content = f"""
    <div style="padding:16px 28px 22px 28px; display:flex; flex-direction:column; gap:16px; flex:1;">
      <div style="background:#1B1815; border:1px solid #2A2520; border-radius:18px; padding:16px 20px;">
        <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#93908A; margin-bottom:10px;">{dc['mode_hdr']}</div>
        <div style="display:flex; gap:10px;">{mode_btns}</div>
      </div>

      <div style="background:#1B1815; border:1px solid rgba(251,146,60,0.34); border-radius:18px; padding:16px 20px;">
        <div style="font-size:11.5px; font-weight:700; letter-spacing:0.10em; color:#FDBA74; margin-bottom:12px;">{dc['themes_hdr']}</div>
        <div style="display:grid; grid-template-columns:repeat(5, 1fr); gap:10px;">{"".join(theme_tiles)}</div>
      </div>

      <div style="background:#1B1815; border:1px solid #2A2520; border-radius:16px; padding:14px 20px; display:flex; align-items:center; justify-content:space-between;">
        <span style="font-size:15px; font-weight:600; color:#F5F4F0;">{dc['oled_lbl']}</span>
        <div style="width:48px; height:26px; border-radius:99px; background:#FB923C; padding:3px; display:flex; justify-content:flex-end;">
          <div style="width:20px; height:20px; border-radius:50%; background:#231002;"></div>
        </div>
      </div>

      <div style="background:#1B1815; border:1px solid rgba(52,211,153,0.30); border-radius:16px; padding:14px 20px; display:flex; align-items:center; gap:11px; color:#34D399; font-size:14.5px; font-weight:650;">
        {svg_icon("package", 19, "#34D399", 2.0)}<span>{dc['export_lbl']}</span>
      </div>
    </div>
    """
    dark_win_inner = desktop_window_html(
        dark_content,
        icon_dark,
        icon_chalk,
        active_nav="settings",
        lang=lang,
        url_path="/settings",
        breadcrumb=dc["breadcrumb"],
    )

    right_stage = f"""
    <div style="position:relative; width:100%; height:100%; display:flex; align-items:center; justify-content:center;">
      <div class="desktop-win light" style="position:absolute; right:-54px; top:38px; transform:rotate(4.5deg) scale(0.72); transform-origin:center; opacity:0.95;">
        {light_win_inner}
      </div>
      <div class="desktop-win" style="position:relative; left:-46px; top:34px; transform:rotate(-1.4deg) scale(0.84); transform-origin:center; z-index:25;">
        {dark_win_inner}
      </div>
    </div>
    """
    return wrap_desktop_html(dc["eyebrow"], dc["headline"], dc["sub"], left_cards, right_stage, variant=8)


DESKTOP_SLIDES: list[tuple[str, Callable[[str, str, str], str], int, int]] = [
    ("desktop/01_dashboard_web.png", d_slide_01_dashboard_web, 1920, 1080),
    ("desktop/02_active_workout.png", d_slide_02_active_workout, 1920, 1080),
    ("desktop/03_routines_templates.png", d_slide_03_routines_templates, 1920, 1080),
    ("desktop/04_progress_analytics.png", d_slide_04_progress_analytics, 1920, 1080),
    ("desktop/05_timer_tools.png", d_slide_05_timer_tools, 1920, 1080),
    ("desktop/06_ai_assistant.png", d_slide_06_ai_assistant, 1920, 1080),
    ("desktop/07_coaching_sync.png", d_slide_07_coaching_sync, 1920, 1080),
    ("desktop/08_themes_pwa.png", d_slide_08_themes_pwa, 1920, 1080),
]


WEAR_SIZE = 1080
WEAR_VIEWPORT = 540  # rendered at device_scale_factor=2 -> crisp 1080x1080 RGB PNG

WEAR_THEMES: dict[str, dict[str, str]] = {
    "VIBRANT": {
        "accent": "#FB923C",
        "on_accent": "#1C0C02",
        "accent_tint": "#351D0E",
        "accent_tint_border": "rgba(251,146,60,0.45)",
        "on_accent_tint": "#FDBA74",
        "glow": "rgba(251,146,60,0.16)",
        "arc_track": "rgba(251,146,60,0.20)",
    },
    "COBALT": {
        "accent": "#3B82F6",
        "on_accent": "#FFFFFF",
        "accent_tint": "#162338",
        "accent_tint_border": "rgba(59,130,246,0.50)",
        "on_accent_tint": "#93C5FD",
        "glow": "rgba(59,130,246,0.18)",
        "arc_track": "rgba(59,130,246,0.22)",
    },
    "SUCCESS": {
        "accent": "#34D399",
        "on_accent": "#042318",
        "accent_tint": "#0D2E23",
        "accent_tint_border": "rgba(52,211,153,0.45)",
        "on_accent_tint": "#6EE7B7",
        "glow": "rgba(52,211,153,0.15)",
        "arc_track": "rgba(52,211,153,0.20)",
    },
}


def _wear_svg_icon(name: str, size: int = 24, color: str = "#F5F4F0") -> str:
    icons = {
        "chevron_left": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 18 9 12 15 6"/></svg>',
        "chevron_right": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"/></svg>',
        "check": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="3.0" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>',
        "timer": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><line x1="10" x2="14" y1="2" y2="2"/><line x1="12" x2="15.5" y1="14" y2="10.5"/><circle cx="12" cy="14" r="8"/></svg>',
        "pause": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}"><rect x="6" y="4.5" width="4.4" height="15" rx="2"/><rect x="13.6" y="4.5" width="4.4" height="15" rx="2"/></svg>',
        "stop": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}"><rect x="5.5" y="5.5" width="13" height="13" rx="3"/></svg>',
        "minus": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.8" stroke-linecap="round"><line x1="5" y1="12" x2="19" y2="12"/></svg>',
        "plus": f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.8" stroke-linecap="round"><line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/></svg>',
    }
    return icons[name]


def _wear_curved_time_svg(time_str: str) -> str:
    """Authentic Wear OS Material 3 curved TimeText following the top rim of the 540x540 round display."""
    cx, cy, r = 270.0, 270.0, 241.0
    # Left-to-right clockwise arc across 12 o'clock (from 10:30 to 1:30)
    return (
        f'<svg class="time-svg" viewBox="0 0 540 540" width="540" height="540">'
        f'<defs>'
        f'<path id="wearTimeArc" d="M {cx - r:.1f},{cy:.1f} A {r:.1f},{r:.1f} 0 1,1 {cx + r:.1f},{cy:.1f}" />'
        f'</defs>'
        f'<text fill="#E2E0DA" font-size="29" font-weight="700" letter-spacing="1.2" '
        f'font-family="\'Inter Variable\', \'Inter\', system-ui, sans-serif" '
        f'style="font-variant-numeric: tabular-nums;">'
        f'<textPath href="#wearTimeArc" startOffset="50%" text-anchor="middle">{html.escape(time_str)}</textPath>'
        f'</text>'
        f'</svg>'
    )


def _wear_arc_svg(
    fraction: float,
    color: str,
    track_color: str | None = None,
    stroke_width: float = 8.0,
    glow: bool = True,
) -> str:
    """Open-top 290-degree horseshoe SVG arc centered on a 540x540 Wear OS canvas (matches Compose startAngle=-55, sweep=290)."""
    import math

    cx, cy, r = 270.0, 270.0, 256.0
    circumference = 2.0 * math.pi * r
    arc_len = circumference * (290.0 / 360.0)
    fill_len = arc_len * max(0.0, min(1.0, fraction))
    defs = (
        '<defs><filter id="arcGlow" x="-15%" y="-15%" width="130%" height="130%">'
        '<feGaussianBlur stdDeviation="4.5" result="blur"/>'
        '<feMerge><feMergeNode in="blur"/><feMergeNode in="SourceGraphic"/></feMerge>'
        '</filter></defs>'
    ) if glow else ""
    track_svg = ""
    if track_color:
        track_svg = (
            f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="{track_color}" '
            f'stroke-width="{stroke_width}" stroke-linecap="round" '
            f'stroke-dasharray="{arc_len:.2f} {circumference:.2f}" '
            f'transform="rotate(-55 {cx} {cy})" />'
        )
    fill_svg = ""
    if fraction > 0.0:
        filt = ' filter="url(#arcGlow)"' if glow else ""
        fill_svg = (
            f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="{color}" '
            f'stroke-width="{stroke_width}" stroke-linecap="round" '
            f'stroke-dasharray="{fill_len:.2f} {circumference:.2f}" '
            f'transform="rotate(-55 {cx} {cy})"{filt} />'
        )
    return f'<svg class="arc" viewBox="0 0 540 540" width="540" height="540">{defs}{track_svg}{fill_svg}</svg>'


def _wrap_wear_html(
    time_str: str,
    body_html: str,
    active_dot: int = 0,
    arc_svg: str = "",
    theme_name: str = "VIBRANT",
    show_dots: bool = True,
) -> str:
    t = WEAR_THEMES[theme_name]
    dots_html = ""
    if show_dots:
        dots = "".join(
            f'<span class="dot{" active" if i == active_dot else ""}"></span>'
            for i in range(3)
        )
        dots_html = f'<div class="dots">{dots}</div>'
    return f"""<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<style>
  * {{ box-sizing: border-box; margin: 0; padding: 0; }}
  html, body {{
    width: 540px;
    height: 540px;
    overflow: hidden;
    background: #000000;
    color: #F5F4F0;
    font-family: 'Inter Variable', 'Inter', 'Segoe UI', system-ui, -apple-system, sans-serif;
    -webkit-font-smoothing: antialiased;
  }}
  .watch {{
    position: relative;
    width: 540px;
    height: 540px;
    background:
      radial-gradient(circle at 50% 46%, {t["glow"]} 0%, rgba(0,0,0,0) 68%),
      #000000;
    overflow: hidden;
  }}
  .arc, .time-svg {{
    position: absolute;
    inset: 0;
    pointer-events: none;
  }}
  .dots {{
    position: absolute;
    bottom: 22px;
    left: 0;
    right: 0;
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 11px;
    z-index: 20;
  }}
  .dot {{
    width: 8px;
    height: 8px;
    border-radius: 999px;
    background: #333333;
  }}
  .dot.active {{
    width: 11px;
    height: 11px;
    background: {t["accent"]};
    box-shadow: 0 0 10px {t["accent"]};
  }}
  .tnum {{
    font-variant-numeric: tabular-nums;
    font-feature-settings: "tnum" 1;
  }}
  .display {{
    font-family: 'Space Grotesk', 'Inter Variable', 'Inter', sans-serif;
  }}

  /* Page 1: Active Set */
  .top-header {{
    position: absolute;
    top: 66px;
    left: 78px;
    right: 78px;
    display: flex;
    flex-direction: column;
    align-items: center;
    text-align: center;
  }}
  .counter-row {{
    display: flex;
    align-items: center;
    gap: 10px;
  }}
  .counter-txt {{
    font-size: 22px;
    font-weight: 600;
    color: #A6A39C;
  }}
  .tag-pill {{
    background: {t["accent_tint"]};
    border: 1px solid {t["accent_tint_border"]};
    color: {t["on_accent_tint"]};
    font-size: 17px;
    font-weight: 700;
    padding: 3px 12px;
    border-radius: 12px;
    letter-spacing: 0.5px;
  }}
  .ex-title {{
    margin-top: 6px;
    font-size: 31px;
    line-height: 35px;
    font-weight: 700;
    letter-spacing: -0.02em;
    color: #F5F4F0;
  }}
  .equator {{
    position: absolute;
    top: 51%;
    left: 34px;
    right: 34px;
    transform: translateY(-50%);
    display: flex;
    align-items: center;
    justify-content: space-between;
  }}
  .nav-circle {{
    width: 74px;
    height: 74px;
    border-radius: 999px;
    background: #252525;
    border: 1.8px solid #3A3936;
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.08);
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
  }}
  .center-metrics {{
    flex: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
    text-align: center;
    padding: 0 10px;
  }}
  .weight-big {{
    font-family: 'Space Grotesk', 'Inter Variable', sans-serif;
    font-size: 52px;
    line-height: 54px;
    font-weight: 800;
    letter-spacing: -0.03em;
    color: #F5F4F0;
  }}
  .mode-badge {{
    margin-top: 8px;
    background: {t["accent_tint"]};
    border: 1px solid {t["accent_tint_border"]};
    color: {t["on_accent_tint"]};
    font-size: 18px;
    font-weight: 700;
    padding: 4px 14px;
    border-radius: 12px;
    letter-spacing: 0.6px;
  }}
  .sub-meta {{
    margin-top: 9px;
    font-size: 23px;
    font-weight: 500;
    color: #A6A39C;
  }}
  .bottom-row {{
    position: absolute;
    bottom: 56px;
    left: 0;
    right: 0;
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 14px;
  }}
  .cta-pill {{
    min-width: 214px;
    height: 78px;
    padding: 0 26px;
    border-radius: 999px;
    background: {t["accent"]};
    color: {t["on_accent"]};
    box-shadow: 0 8px 24px rgba(0,0,0,0.45), inset 0 1px 0 rgba(255,255,255,0.22);
    font-size: 26px;
    font-weight: 800;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 9px;
  }}
  .timer-circle {{
    width: 78px;
    height: 78px;
    border-radius: 999px;
    background: #252525;
    border: 1.8px solid #3A3936;
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.08);
    display: flex;
    align-items: center;
    justify-content: center;
  }}

  /* Page 1: Rest & Overtime */
  .rest-status {{
    position: absolute;
    top: 66px;
    left: 84px;
    right: 84px;
    text-align: center;
    font-size: 22px;
    font-weight: 800;
    letter-spacing: 2.2px;
    text-transform: uppercase;
  }}
  .rest-equator {{
    position: absolute;
    top: 47%;
    left: 34px;
    right: 34px;
    transform: translateY(-50%);
    height: 92px;
  }}
  .step-pill {{
    position: absolute;
    top: 50%;
    transform: translateY(-50%);
    width: 84px;
    height: 68px;
    border-radius: 999px;
    background: #252525;
    border: 1.8px solid #3A3936;
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.08);
    color: #F5F4F0;
    font-size: 22px;
    font-weight: 700;
    display: flex;
    align-items: center;
    justify-content: center;
  }}
  .step-pill.left {{ left: 0; }}
  .step-pill.right {{ right: 0; }}
  .step-pill.muted {{
    background: #1A1A1A;
    border-color: rgba(51,51,51,0.55);
    color: rgba(166,163,156,0.40);
    box-shadow: none;
  }}
  .clock-center {{
    position: absolute;
    top: 50%;
    left: 50%;
    transform: translate(-50%, -50%);
    font-family: 'Space Grotesk', 'Inter Variable', sans-serif;
    font-size: 74px;
    font-weight: 800;
    letter-spacing: -0.03em;
    color: #F5F4F0;
    white-space: nowrap;
  }}
  .clock-center.overtime {{
    font-size: 66px;
    color: #34D399;
    text-shadow: 0 0 28px rgba(52,211,153,0.28);
  }}
  .rest-bottom {{
    position: absolute;
    bottom: 50px;
    left: 0;
    right: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 14px;
  }}
  .upnext-chip {{
    max-width: 410px;
    background: #1A1A1A;
    border: 1.8px solid #333333;
    border-radius: 26px;
    padding: 8px 20px;
    font-size: 21px;
    line-height: 26px;
    font-weight: 500;
    color: #C7C4BC;
    text-align: center;
  }}
  .round-btns {{
    display: flex;
    align-items: center;
    gap: 30px;
  }}
  .round-btn {{
    width: 86px;
    height: 86px;
    border-radius: 999px;
    display: flex;
    align-items: center;
    justify-content: center;
  }}
  .round-btn.accent {{
    background: {t["accent"]};
    box-shadow: 0 8px 24px rgba(0,0,0,0.45), inset 0 1px 0 rgba(255,255,255,0.22);
  }}
  .round-btn.dark {{
    background: #252525;
    border: 1.8px solid #3A3936;
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.08);
  }}
  .round-btn.success {{
    width: 90px;
    height: 90px;
    background: #34D399;
    box-shadow: 0 8px 26px rgba(52,211,153,0.32), inset 0 1px 0 rgba(255,255,255,0.28);
  }}

  /* Page 2: Quick Adjust */
  .adjust-wrap {{
    position: absolute;
    top: 66px;
    bottom: 54px;
    left: 56px;
    right: 56px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: space-between;
  }}
  .adjust-title {{
    font-size: 24px;
    font-weight: 600;
    color: #A6A39C;
  }}
  .steppers {{
    width: 100%;
    display: flex;
    flex-direction: column;
    gap: 14px;
  }}
  .stepper-card {{
    width: 100%;
    background: #1A1A1A;
    border: 2px solid #333333;
    border-radius: 36px;
    padding: 13px 18px;
    display: flex;
    align-items: center;
    justify-content: space-between;
  }}
  .stepper-card.selected {{
    border-color: {t["accent"]};
    background: linear-gradient(180deg, rgba(251,146,60,0.08) 0%, #1A1A1A 100%);
    box-shadow: 0 0 22px rgba(251,146,60,0.14);
  }}
  .mini-circle {{
    width: 60px;
    height: 60px;
    border-radius: 999px;
    background: #252525;
    border: 1.5px solid #3A3936;
    display: flex;
    align-items: center;
    justify-content: center;
  }}
  .stepper-val-col {{
    display: flex;
    flex-direction: column;
    align-items: center;
  }}
  .stepper-hdr {{
    font-size: 18px;
    font-weight: 700;
    color: #A6A39C;
    letter-spacing: 0.9px;
  }}
  .stepper-val {{
    font-family: 'Space Grotesk', 'Inter Variable', sans-serif;
    font-size: 33px;
    line-height: 38px;
    font-weight: 800;
    color: #F5F4F0;
  }}
  .cta-wide {{
    min-width: 260px;
    height: 74px;
    padding: 0 28px;
    border-radius: 999px;
    background: {t["accent"]};
    color: {t["on_accent"]};
    box-shadow: 0 8px 24px rgba(0,0,0,0.45), inset 0 1px 0 rgba(255,255,255,0.22);
    font-size: 25px;
    font-weight: 800;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 9px;
  }}

  /* Page 3: Routine Outline */
  .outline-wrap {{
    position: absolute;
    top: 66px;
    bottom: 48px;
    left: 52px;
    right: 52px;
    display: flex;
    flex-direction: column;
    align-items: center;
  }}
  .outline-title {{
    font-size: 22px;
    font-weight: 600;
    color: #A6A39C;
    margin-bottom: 14px;
  }}
  .outline-list {{
    width: 100%;
    display: flex;
    flex-direction: column;
    gap: 11px;
  }}
  .outline-row {{
    width: 100%;
    background: #1A1A1A;
    border: 1.8px solid #333333;
    border-radius: 26px;
    padding: 15px 20px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }}
  .outline-row.focused {{
    background: {t["accent_tint"]};
    border-color: {t["accent"]};
    box-shadow: 0 0 20px rgba(251,146,60,0.15);
  }}
  .outline-name {{
    font-size: 23px;
    font-weight: 600;
    color: #F5F4F0;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }}
  .outline-row.focused .outline-name {{
    color: {t["on_accent_tint"]};
    font-weight: 700;
  }}
  .outline-count {{
    font-size: 21px;
    font-weight: 700;
    color: #A6A39C;
    flex-shrink: 0;
    display: inline-flex;
    align-items: center;
    gap: 6px;
  }}
  .outline-count.done {{
    color: #34D399;
  }}
  .outline-row.faded {{
    opacity: 0.58;
    width: 88%;
    align-self: center;
  }}
  .outline-row.edge-top {{
    width: 92%;
    align-self: center;
  }}

  /* Workout Complete */
  .done-wrap {{
    position: absolute;
    inset: 0;
    padding: 64px 58px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    text-align: center;
  }}
  .done-badge {{
    width: 112px;
    height: 112px;
    border-radius: 999px;
    background: #0D2E23;
    border: 2.5px solid rgba(52,211,153,0.45);
    box-shadow: 0 0 38px rgba(52,211,153,0.28);
    display: flex;
    align-items: center;
    justify-content: center;
    margin-bottom: 22px;
  }}
  .done-title {{
    font-family: 'Space Grotesk', 'Inter Variable', sans-serif;
    font-size: 40px;
    font-weight: 800;
    letter-spacing: -0.02em;
    color: #F5F4F0;
  }}
  .done-sub {{
    margin-top: 10px;
    font-size: 23px;
    line-height: 30px;
    font-weight: 500;
    color: #A6A39C;
  }}
  .done-pill {{
    margin-top: 20px;
    background: #0D2E23;
    border: 1.5px solid rgba(52,211,153,0.38);
    color: #6EE7B7;
    font-size: 21px;
    font-weight: 700;
    padding: 8px 20px;
    border-radius: 999px;
  }}
</style>
</head>
<body>
  <div class="watch">
    {arc_svg}
    {_wear_curved_time_svg(time_str)}
    {body_html}
    {dots_html}
  </div>
</body>
</html>"""


def w_slide_01_active_set(lang: str) -> str:
    is_es = lang == "es"
    counter = "Ej. 1/6" if is_es else "Ex. 1/6"
    title = "Press banca inclinado" if is_es else "Incline Bench Press"
    mode = "TOTAL"
    sub = "8–10 reps · Serie 3/4" if is_es else "8–10 reps · Set 3/4"
    cta = "Serie 3" if is_es else "Set 3"
    body = f"""
    <div class="top-header">
      <div class="counter-row">
        <span class="counter-txt tnum">{counter}</span>
      </div>
      <div class="ex-title">{title}</div>
    </div>
    <div class="equator">
      <div class="nav-circle" style="opacity:0.42;">{_wear_svg_icon("chevron_left", 36, "#A6A39C")}</div>
      <div class="center-metrics">
        <div class="weight-big tnum">80 kg</div>
        <div class="mode-badge">{mode}</div>
        <div class="sub-meta tnum">{sub}</div>
      </div>
      <div class="nav-circle">{_wear_svg_icon("chevron_right", 36, "#F5F4F0")}</div>
    </div>
    <div class="bottom-row">
      <div class="cta-pill">{_wear_svg_icon("check", 28, "#1C0C02")}<span>{cta}</span></div>
      <div class="timer-circle">{_wear_svg_icon("timer", 34, "#F5F4F0")}</div>
    </div>
    """
    return _wrap_wear_html(
        time_str="17:40",
        body_html=body,
        active_dot=0,
        arc_svg=_wear_arc_svg(0.42, "rgba(251,146,60,0.88)", "rgba(51,51,51,0.55)", stroke_width=6.5),
        theme_name="VIBRANT",
    )


def w_slide_02_rest_timer(lang: str) -> str:
    is_es = lang == "es"
    label = "DESCANSO" if is_es else "REST"
    upnext = "Próx.: 80 kg · 8–10 reps · Serie 4/4" if is_es else "Next: 80 kg · 8–10 reps · Set 4/4"
    body = f"""
    <div class="rest-status" style="color:#FDBA74;">{label}</div>
    <div class="rest-equator">
      <div class="step-pill left tnum">-15s</div>
      <div class="clock-center tnum">01:25</div>
      <div class="step-pill right tnum">+15s</div>
    </div>
    <div class="rest-bottom">
      <div class="upnext-chip tnum">{upnext}</div>
      <div class="round-btns">
        <div class="round-btn accent">{_wear_svg_icon("pause", 38, "#1C0C02")}</div>
        <div class="round-btn dark">{_wear_svg_icon("stop", 34, "#F5F4F0")}</div>
      </div>
    </div>
    """
    return _wrap_wear_html(
        time_str="17:41",
        body_html=body,
        active_dot=0,
        arc_svg=_wear_arc_svg(0.72, "#FB923C", "rgba(251,146,60,0.20)", stroke_width=8.5),
        theme_name="VIBRANT",
    )


def w_slide_03_rest_overtime(lang: str) -> str:
    is_es = lang == "es"
    label = "¡LISTO!" if is_es else "READY!"
    upnext = "Próx.: Remo en polea · 10–12 reps · Serie 1/4" if is_es else "Next: Cable Row · 10–12 reps · Set 1/4"
    body = f"""
    <div class="rest-status" style="color:#34D399;">{label}</div>
    <div class="rest-equator">
      <div class="step-pill left muted tnum">-15s</div>
      <div class="clock-center overtime tnum">-00:08</div>
      <div class="step-pill right tnum">+15s</div>
    </div>
    <div class="rest-bottom">
      <div class="upnext-chip tnum">{upnext}</div>
      <div class="round-btns">
        <div class="round-btn success">{_wear_svg_icon("check", 42, "#042318")}</div>
      </div>
    </div>
    """
    return _wrap_wear_html(
        time_str="17:43",
        body_html=body,
        active_dot=0,
        arc_svg=_wear_arc_svg(1.0, "#34D399", None, stroke_width=8.5),
        theme_name="SUCCESS",
    )


def w_slide_04_quick_adjust(lang: str) -> str:
    is_es = lang == "es"
    title = "Ajustar serie" if is_es else "Adjust set"
    weight_hdr = "PESO" if is_es else "WEIGHT"
    reps_hdr = "REPS"
    cta = "Serie 3" if is_es else "Set 3"
    body = f"""
    <div class="adjust-wrap">
      <div class="adjust-title">{title}</div>
      <div class="steppers">
        <div class="stepper-card selected">
          <div class="mini-circle">{_wear_svg_icon("minus", 28, "#F5F4F0")}</div>
          <div class="stepper-val-col">
            <div class="stepper-hdr">{weight_hdr}</div>
            <div class="stepper-val tnum">82.5 kg</div>
          </div>
          <div class="mini-circle">{_wear_svg_icon("plus", 28, "#F5F4F0")}</div>
        </div>
        <div class="stepper-card">
          <div class="mini-circle">{_wear_svg_icon("minus", 28, "#F5F4F0")}</div>
          <div class="stepper-val-col">
            <div class="stepper-hdr">{reps_hdr}</div>
            <div class="stepper-val tnum">10</div>
          </div>
          <div class="mini-circle">{_wear_svg_icon("plus", 28, "#F5F4F0")}</div>
        </div>
      </div>
      <div class="cta-wide">{_wear_svg_icon("check", 26, "#1C0C02")}<span>{cta}</span></div>
    </div>
    """
    return _wrap_wear_html(time_str="17:44", body_html=body, active_dot=1, arc_svg="", theme_name="VIBRANT")


def w_slide_05_workout_outline(lang: str) -> str:
    is_es = lang == "es"
    routine = "Torso Fuerza A" if is_es else "Upper Strength A"
    items = (
        [
            ("Press banca inclinado", "4/4", True, False, False),
            ("Remo en polea", "2/4", False, True, False),
            ("Press militar mancuernas", "0/3", False, False, False),
            ("Elevaciones laterales", "0/3", False, False, True),
        ]
        if is_es
        else [
            ("Incline Bench Press", "4/4", True, False, False),
            ("Cable Row", "2/4", False, True, False),
            ("Dumbbell Overhead Press", "0/3", False, False, False),
            ("Lateral Raises", "0/3", False, False, True),
        ]
    )
    rows = []
    for idx, (name, count, is_done, is_focused, is_faded) in enumerate(items):
        cls = "outline-row"
        if idx == 0:
            cls += " edge-top"
        if is_focused:
            cls += " focused"
        if is_faded:
            cls += " faded"
        count_html = (
            f'<span class="outline-count done tnum">{_wear_svg_icon("check", 20, "#34D399")}{count}</span>'
            if is_done
            else f'<span class="outline-count tnum">{count}</span>'
        )
        rows.append(f'<div class="{cls}"><span class="outline-name">{html.escape(name)}</span>{count_html}</div>')
    body = f"""
    <div class="outline-wrap">
      <div class="outline-title">{html.escape(routine)}</div>
      <div class="outline-list">
        {"".join(rows)}
      </div>
    </div>
    """
    return _wrap_wear_html(time_str="17:52", body_html=body, active_dot=2, arc_svg="", theme_name="VIBRANT")


def w_slide_06_unilateral_cobalt(lang: str) -> str:
    is_es = lang == "es"
    counter = "Ej. 2/6" if is_es else "Ex. 2/6"
    unilat = "UNILAT. · 2º" if is_es else "UNILAT. · 2nd"
    title = "Remo en polea" if is_es else "Cable Row"
    mode = "POR LADO" if is_es else "PER SIDE"
    sub = "10–12 reps · Serie 2/4" if is_es else "10–12 reps · Set 2/4"
    cta = "2º lado" if is_es else "2nd side"
    body = f"""
    <div class="top-header">
      <div class="counter-row">
        <span class="counter-txt tnum">{counter}</span>
        <span class="tag-pill">{unilat}</span>
      </div>
      <div class="ex-title">{title}</div>
    </div>
    <div class="equator">
      <div class="nav-circle">{_wear_svg_icon("chevron_left", 36, "#F5F4F0")}</div>
      <div class="center-metrics">
        <div class="weight-big tnum">22.5 kg</div>
        <div class="mode-badge">{mode}</div>
        <div class="sub-meta tnum">{sub}</div>
      </div>
      <div class="nav-circle">{_wear_svg_icon("chevron_right", 36, "#F5F4F0")}</div>
    </div>
    <div class="bottom-row">
      <div class="cta-pill">{_wear_svg_icon("check", 28, "#FFFFFF")}<span>{cta}</span></div>
      <div class="timer-circle">{_wear_svg_icon("timer", 34, "#F5F4F0")}</div>
    </div>
    """
    return _wrap_wear_html(
        time_str="17:56",
        body_html=body,
        active_dot=0,
        arc_svg=_wear_arc_svg(0.58, "#3B82F6", "rgba(59,130,246,0.22)", stroke_width=6.5),
        theme_name="COBALT",
    )


def w_slide_07_workout_complete(lang: str) -> str:
    is_es = lang == "es"
    title = "¡Completada!" if is_es else "Complete!"
    sub = "Finaliza en el móvil" if is_es else "Finish on your phone"
    pill = "20/20 series" if is_es else "20/20 sets"
    body = f"""
    <div class="done-wrap">
      <div class="done-badge">{_wear_svg_icon("check", 56, "#34D399")}</div>
      <div class="done-title">{title}</div>
      <div class="done-sub">{sub}</div>
      <div class="done-pill tnum">{pill}</div>
    </div>
    """
    return _wrap_wear_html(
        time_str="18:24",
        body_html=body,
        active_dot=0,
        arc_svg=_wear_arc_svg(1.0, "#34D399", None, stroke_width=7.5),
        theme_name="SUCCESS",
    )


WEAR_SLIDES: list[tuple[str, Callable[[str], str], int, int]] = [
    ("wear/01_active_set.png", w_slide_01_active_set, WEAR_SIZE, WEAR_SIZE),
    ("wear/02_rest_timer.png", w_slide_02_rest_timer, WEAR_SIZE, WEAR_SIZE),
    ("wear/03_rest_overtime.png", w_slide_03_rest_overtime, WEAR_SIZE, WEAR_SIZE),
    ("wear/04_quick_adjust.png", w_slide_04_quick_adjust, WEAR_SIZE, WEAR_SIZE),
    ("wear/05_workout_outline.png", w_slide_05_workout_outline, WEAR_SIZE, WEAR_SIZE),
    ("wear/06_unilateral_cobalt.png", w_slide_06_unilateral_cobalt, WEAR_SIZE, WEAR_SIZE),
    ("wear/07_workout_complete.png", w_slide_07_workout_complete, WEAR_SIZE, WEAR_SIZE),
]


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate Routine Manager Play Store & Web Desktop graphics")
    parser.add_argument(
        "--only",
        choices=["all", "phone", "tablet", "desktop", "wear"],
        default="all",
        help="Subset of assets to generate (default: all)",
    )
    args = parser.parse_args()

    icon_chalk = build_icon_data_uri((245, 244, 240))
    icon_dark = build_icon_data_uri((18, 18, 18))
    generated: list[tuple[Path, int, int]] = []
    chrome_path = resolve_chrome_path()

    with sync_playwright() as pw:
        launch_kwargs: dict[str, object] = {
            "args": ["--no-sandbox", "--disable-dev-shm-usage", "--font-render-hinting=none"],
        }
        if chrome_path is not None:
            launch_kwargs["executable_path"] = chrome_path
        browser = pw.chromium.launch(**launch_kwargs)
        try:
            pages = {
                (1080, 1920): browser.new_page(viewport={"width": 1080, "height": 1920}, device_scale_factor=1),
                (1024, 500): browser.new_page(viewport={"width": 1024, "height": 500}, device_scale_factor=1),
                (1920, 1080): browser.new_page(viewport={"width": 1920, "height": 1080}, device_scale_factor=1),
                (WEAR_SIZE, WEAR_SIZE): browser.new_page(
                    viewport={"width": WEAR_VIEWPORT, "height": WEAR_VIEWPORT},
                    device_scale_factor=2,
                ),
            }
            for lang in ("es", "en"):
                lang_dir = OUT_ROOT / lang
                lang_dir.mkdir(parents=True, exist_ok=True)
                tasks: list[tuple[str, str, int, int]] = []

                if args.only in ("all", "phone"):
                    for filename, builder, width, height in SLIDES:
                        tasks.append((filename, builder(lang, icon_chalk), width, height))

                if args.only in ("all", "tablet"):
                    (lang_dir / "tablet").mkdir(parents=True, exist_ok=True)
                    for filename, builder, width, height in TABLET_SLIDES:
                        tasks.append((filename, builder(lang, icon_chalk), width, height))

                if args.only in ("all", "desktop"):
                    (lang_dir / "desktop").mkdir(parents=True, exist_ok=True)
                    for filename, builder, width, height in DESKTOP_SLIDES:
                        tasks.append((filename, builder(lang, icon_chalk, icon_dark), width, height))

                if args.only in ("all", "wear"):
                    (lang_dir / "wear").mkdir(parents=True, exist_ok=True)
                    for filename, builder, width, height in WEAR_SLIDES:
                        tasks.append((filename, builder(lang), width, height))

                for filename, html_doc, width, height in tasks:
                    page = pages[(width, height)]
                    page.set_content(html_doc, wait_until="load")
                    page.evaluate("() => document.fonts.ready")
                    raw_png = page.screenshot(type="png")

                    out_path = lang_dir / filename
                    img = Image.open(io.BytesIO(raw_png)).convert("RGB")
                    img.save(out_path, format="PNG", compress_level=6)
                    generated.append((out_path, width, height))
                    print(f"Generated {out_path.relative_to(ROOT)} ({img.size[0]}x{img.size[1]}, {img.mode}, {out_path.stat().st_size // 1024} KB)", flush=True)
        finally:
            browser.close()

    # Programmatic verification gate
    for path, exp_w, exp_h in generated:
        assert path.exists() and path.stat().st_size > 0, f"Missing/empty: {path}"
        assert path.stat().st_size < 8 * 1024 * 1024, f"Exceeds 8MB Play Store limit: {path}"
        with Image.open(path) as im:
            assert im.size == (exp_w, exp_h), f"Bad dimensions on {path}: {im.size} != {(exp_w, exp_h)}"
            assert im.mode == "RGB", f"Expected strict 24-bit RGB without alpha on {path}, got {im.mode}"

    print(f"\nVerified {len(generated)} Play Store RGB PNG assets successfully.", flush=True)


if __name__ == "__main__":
    main()
