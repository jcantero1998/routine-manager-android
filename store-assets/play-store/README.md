# Play Store Visual Assets — Routine Manager

Generación y subida automatizada bajo demanda de las capturas y el gráfico de funciones para la ficha **`com.routinemanager.app`** en Google Play Console, siguiendo la estética **Warm Monolith Oscuro (`#0E0E0E`) + Naranja Vibrante (`#FB923C`)**.

Los PNG generados (`store-assets/play-store/*/*.png`) **no se guardan en Git** (están ignorados en `.gitignore`) para mantener el repositorio ligero; se generan en el momento cuando ejecutas el workflow o el script local.

## Contenido generado (`es/` y `en/`)

| Archivo | Resolución | Formato | Contenido |
|---|---|---|---|
| `01_active_workout.png` | `1080 × 1920` | PNG 24-bit RGB | Modo Enfoque, récord e1RM en directo y descanso en 2.º plano |
| `02_smart_home.png` | `1080 × 1920` | PNG 24-bit RGB | Tira semanal, rutina del día y accesos rápidos a IA y timers |
| `03_mesocycles.png` | `1080 × 1920` | PNG 24-bit RGB | Mesociclos multi-semana, sobrecarga, descargas, superseries y L/R |
| `04_progress_analytics.png` | `1080 × 1920` | PNG 24-bit RGB | Mapa de calor, foco por sub-músculo, gráfica 1RM y medidas |
| `05_gym_tools.png` | `1080 × 1920` | PNG 24-bit RGB | Calculadora olímpica de discos, Tabata y modo manos libres TTS |
| `06_ai_assistant.png` | `1080 × 1920` | PNG 24-bit RGB | Asistente IA con Gemini y 55 herramientas locales (proxy o BYOK) |
| `07_coaching_sync.png` | `1080 × 1920` | PNG 24-bit RGB | Portal entrenador-atleta, sync en tiempo real e informes PDF/PNG |
| `08_themes_offline.png` | `1080 × 1920` | PNG 24-bit RGB | Modo oscuro/claro, 5 paletas de acento, 100% offline y exportación |
| `feature_graphic.png` | `1024 × 500` | PNG 24-bit RGB | Gráfico de funciones para Google Play Store |

## Subida automática bajo demanda (GitHub Actions)

El workflow [`.github/workflows/play-store-graphics.yml`](../../.github/workflows/play-store-graphics.yml) se ejecuta **únicamente de forma manual** (`workflow_dispatch`):

1. Ve a **GitHub → Actions → Play Store Graphics → Run workflow**.
2. Opciones disponibles:
   - `languages`: `auto` (detecta tus idiomas configurados en Play Console, ej. `es-ES`, `en-US`) o lista separada por comas.
   - `include_feature_graphic`: reemplaza el gráfico de funciones (`1024×500`).
   - `include_screenshots`: borra las capturas anteriores y sube las 8 nuevas (`1080×1920`).
   - `upload_to_play`: sube los gráficos directamente usando el secret `PLAY_SERVICE_ACCOUNT_JSON`.
   - `dry_run`: valida contra la Play API sin publicar cambios.

También puedes lanzarlo por CLI:

```bash
gh workflow run play-store-graphics.yml --ref main
```

Además, cada ejecución adjunta las 18 imágenes generadas como artefacto descargable (`play-store-graphics`) durante 14 días.

## Generación local (opcional)

Requiere Python 3 (`pillow`, `playwright`), Chromium/Chrome y las fuentes `Inter Variable` + `Space Grotesk`:

```bash
python3 scripts/generate-play-store-assets.py
```

Para subir manualmente desde local usando tu Service Account:

```bash
node scripts/play-upload-graphics.mjs \
  --package com.routinemanager.app \
  --assets-dir store-assets/play-store \
  --languages auto
```
