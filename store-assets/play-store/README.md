# Play Store Visual Assets — Routine Manager

Generación y subida automatizada bajo demanda de las capturas y el gráfico de funciones para la ficha **`com.routinemanager.app`** en Google Play Console, siguiendo la estética **Warm Monolith Oscuro (`#0E0E0E`) + Naranja Vibrante (`#FB923C`)**.

Los PNG generados (`store-assets/play-store/**/*.png`) **no se guardan en Git** (están ignorados en `.gitignore`) para mantener el repositorio ligero; se generan en el momento cuando ejecutas el workflow o el script local.

## Contenido generado (`es/` y `en/`)

### Teléfono y gráfico de funciones (`es/` y `en/`)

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

### Tablets de 7" y 10" (`es/tablet/` y `en/tablet/`)

Se generan 8 vistas panorámicas adaptadas a tablet (interfaz maestro-detalle, paneles multi-columna y barra de estado tablet) usadas para **`sevenInchScreenshots`** y **`tenInchScreenshots`**:

| Archivo | Resolución | Formato | Contenido |
|---|---|---|---|
| `tablet/01_active_workout.png` | `1920 × 1080` | PNG 24-bit RGB | Entrenamiento activo a pantalla dividida con lista de ejercicios y récord e1RM |
| `tablet/02_smart_home.png` | `1920 × 1080` | PNG 24-bit RGB | Inicio maestro-detalle con calendario semanal y vista previa de sesión |
| `tablet/03_mesocycles.png` | `1920 × 1080` | PNG 24-bit RGB | Planificador semanal de mesociclos, sobrecarga RIR/RPE y editor lateral |
| `tablet/04_progress_analytics.png` | `1920 × 1080` | PNG 24-bit RGB | Analítica dual: mapa muscular + gráfica e1RM y métricas de volumen |
| `tablet/05_gym_tools.png` | `1920 × 1080` | PNG 24-bit RGB | Calculadora visual de discos olímpicos y Tabata/TTS lado a lado |
| `tablet/06_ai_assistant.png` | `1920 × 1080` | PNG 24-bit RGB | Chat completo con IA de entrenamiento + herramientas y propuesta estructurada |
| `tablet/07_coaching_sync.png` | `1920 × 1080` | PNG 24-bit RGB | Portal entrenador-atleta en 2 paneles con adherencia e informe exportable |
| `tablet/08_themes_offline.png` | `1920 × 1080` | PNG 24-bit RGB | Comparativa de temas oscuro/claro, 5 paletas, modo 100% offline y backups |

### Ordenador / Versión Web (`es/desktop/` y `en/desktop/`)

Se generan 8 vistas panorámicas de escritorio fieles a la versión web PWA ([`gym-setcounter.netlify.app`](https://gym-setcounter.netlify.app/)), aptas tanto para la sección **Chromebook / Ordenador** de Google Play Console (arrastrando desde el ZIP descargado, ya que la Play Publisher API v3 no expone endpoint para Chromebook/Desktop) como para el `manifest.webmanifest` y README de la web:

| Archivo | Resolución | Formato | Contenido |
|---|---|---|---|
| `desktop/01_dashboard_web.png` | `1920 × 1080` | PNG 24-bit RGB | Inicio web (`/dashboard`) con banner degradado Vibrant, rutina del día y resumen mensual |
| `desktop/02_active_workout.png` | `1920 × 1080` | PNG 24-bit RGB | Entreno activo (`/workout/active`) con barra lateral de ejercicios, KG/REPS y descanso |
| `desktop/03_routines_templates.png` | `1920 × 1080` | PNG 24-bit RGB | Plantillas de inicio (`/routines/templates`) y progresión de mesociclo semana a semana |
| `desktop/04_progress_analytics.png` | `1920 × 1080` | PNG 24-bit RGB | Analítica `/history` a pantalla completa: KPIs, mapa de calor, 1RM y foco sub-muscular |
| `desktop/05_timer_tools.png` | `1920 × 1080` | PNG 24-bit RGB | Pestañas Cronómetro/Cuenta atrás/Tabata y calculadora olímpica de discos lado a lado |
| `desktop/06_ai_assistant.png` | `1920 × 1080` | PNG 24-bit RGB | Asistente IA web (`/assistant`) con Gemini, 55 herramientas locales y propuestas en vivo |
| `desktop/07_coaching_sync.png` | `1920 × 1080` | PNG 24-bit RGB | Portal entrenador-atleta (`/coach`) con sync Web ↔ Android e informes PDF/PNG |
| `desktop/08_themes_pwa.png` | `1920 × 1080` | PNG 24-bit RGB | Comparativa modo Oscuro/Claro, 5 paletas web (`Vibrant Fitness`), OLED y backup JSON/CSV/ICS |

### Wear OS (`es/wear/` y `en/wear/`)

Se generan 7 vistas HiDPI (`1080 × 1080`, relación 1:1, fondo negro puro `#000000`, PNG 24-bit sin canal alfa) fieles a la app real de Wear OS (`WearWorkoutScreen.kt` + `WearTheme.kt`), cumpliendo estrictamente las políticas de Google Play para Wear OS (**solo interfaz real**, sin marcos de reloj ni textos promocionales añadidos; Google Play aplica automáticamente la máscara circular):

| Archivo | Resolución | Formato | Contenido |
|---|---|---|---|
| `wear/01_active_set.png` | `1080 × 1080` | PNG 24-bit RGB | Serie activa (Press banca inclinado), arco de progreso de sesión y descanso manual |
| `wear/02_rest_timer.png` | `1080 × 1080` | PNG 24-bit RGB | Temporizador de descanso con arco luminoso, `-15s/+15s`, próxima serie y pausa/stop |
| `wear/03_rest_overtime.png` | `1080 × 1080` | PNG 24-bit RGB | Descanso completado en esmeralda (`#34D399`), tiempo extra y siguiente ejercicio |
| `wear/04_quick_adjust.png` | `1080 × 1080` | PNG 24-bit RGB | Ajuste rápido de peso y repeticiones con foco de corona giratoria |
| `wear/05_workout_outline.png` | `1080 × 1080` | PNG 24-bit RGB | Lista de ejercicios de la rutina con progreso (`✓ 4/4`) y ejercicio activo resaltado |
| `wear/06_unilateral_cobalt.png` | `1080 × 1080` | PNG 24-bit RGB | Seguimiento unilateral por lado (`2º lado`) con paleta sincronizada Cobalt (`#3B82F6`) |
| `wear/07_workout_complete.png` | `1080 × 1080` | PNG 24-bit RGB | Pantalla de sesión completada (`20/20 series`) en esmeralda |

## Subida automática bajo demanda (GitHub Actions)

El workflow [`.github/workflows/play-store-graphics.yml`](../../.github/workflows/play-store-graphics.yml) se ejecuta **únicamente de forma manual** (`workflow_dispatch`):

1. Ve a **GitHub → Actions → Play Store Graphics → Run workflow**.
2. Opciones disponibles:
   - `languages`: `auto` (detecta tus idiomas configurados en Play Console, ej. `es-ES`, `en-US`) o lista separada por comas.
   - `include_feature_graphic`: reemplaza el gráfico de funciones (`1024×500`).
   - `include_screenshots`: borra las capturas anteriores de teléfono y sube las 8 nuevas (`1080×1920`).
   - `include_tablet_7`: borra las capturas anteriores de tablet 7" (`sevenInchScreenshots`) y sube las 8 panorámicas (`1920×1080`).
   - `include_tablet_10`: borra las capturas anteriores de tablet 10" (`tenInchScreenshots`) y sube las 8 panorámicas (`1920×1080`).
   - `upload_to_play`: sube los gráficos directamente usando el secret `PLAY_SERVICE_ACCOUNT_JSON`.
   - `dry_run`: valida contra la Play API sin publicar cambios.

También puedes lanzarlo por CLI:

```bash
gh workflow run play-store-graphics.yml --ref main
```

Además, cada ejecución adjunta las 50 imágenes generadas (18 móvil/función + 16 tablet + 16 ordenador/web) como artefacto descargable (`play-store-graphics`) durante 14 días.

## Generación local (opcional)

Requiere Python 3 (`pillow`, `playwright`), Chromium/Chrome y las fuentes `Inter Variable` + `Space Grotesk`:

```bash
python3 scripts/generate-play-store-assets.py              # genera los 50 PNG
python3 scripts/generate-play-store-assets.py --only desktop
```

Para subir manualmente desde local usando tu Service Account:

```bash
node scripts/play-upload-graphics.mjs \
  --package com.routinemanager.app \
  --assets-dir store-assets/play-store \
  --languages auto
```

## Títulos ASO de la ficha (vs. nombre corto del icono)

- **Nombre en el icono (móvil y Wear OS)**: se mantiene corto en `"Routine Manager"` (`@string/app_name` y `@string/wear_app_name` en `AndroidManifest.xml`).
- **Título en Play Store (máx. 30 caracteres con palabra clave)**: definido en [`store-assets/play-store/listing.json`](listing.json):
  - `es`: `Routine Manager: Rutinas Gym` (28/30)
  - `en`: `Routine Manager: Gym Workout` (28/30)

El workflow [`.github/workflows/play-store-listing.yml`](../../.github/workflows/play-store-listing.yml) y [`scripts/play-update-listing.mjs`](../../scripts/play-update-listing.mjs) actualizan el título mediante `PATCH` en la Android Publisher API v3 **preservando intactas** las descripciones corta/larga y el vídeo ya existentes en Play Console:

```bash
gh workflow run play-store-listing.yml --ref main -f languages=auto -f dry_run=true
gh workflow run play-store-listing.yml --ref main -f languages=auto -f dry_run=false
```

En local:

```bash
node scripts/play-update-listing.mjs \
  --package com.routinemanager.app \
  --config store-assets/play-store/listing.json \
  --languages auto \
  --dry-run
```
