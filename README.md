# Routine Manager (Android)

[![Android CI](https://github.com/jcantero1998/routine-manager-android/actions/workflows/ci.yml/badge.svg)](https://github.com/jcantero1998/routine-manager-android/actions/workflows/ci.yml)

Aplicación nativa Android offline-first para gestión de entrenamiento de fuerza, construida con **Kotlin**, **Jetpack Compose** y **Material 3** siguiendo el sistema de diseño **Warm Monolith**.

- **Application ID (Play Store)**: `com.routinemanager.app` *(debug: `com.routinemanager.app.debug`; namespace Kotlin teléfono: `com.forge.workout`, reloj: `com.forge.workout.wear`)*
- **Nombre visible**: Routine Manager *(debug: `Routine Manager Dev`)*
- **Módulos**: `:app` (`minSdk = 26`), `:wear` (`minSdk = 30`), `:wear-protocol` (Kotlin JVM puro)
- **SDK**: `targetSdk = 36` · `compileSdk = 37` (minor `2`) · JVM `17`
- **Almacenamiento local**: Room SQLite (`ForgeDatabase`, `version = 7`, `exportSchema = true`) + Jetpack DataStore + almacenamiento interno de imágenes
- **Backend compartido (opcional / multi-dispositivo)**: Supabase (Auth, PostgREST, Realtime) y proxy Gemini en Netlify

---

## Funcionalidades principales

- **Biblioteca de ejercicios (`Exercises`)**: 14 tipos de ejercicio (`ExerciseKind`, incluyendo modalidades como `ASSISTED_REPS`, `TABATA`, `EMOM`, `AMRAP`, `ISOMETRIC_HOLD`, `REST_PAUSE` y `TEMPO`), 26 grupos musculares (14 principales + 12 sub-músculos), equipamiento, seguimiento unilateral (incluyendo registro independiente por lado derecho/izquierdo), ejercicios alternativos, notas, fotos locales, catálogo de ejercicios integrado y autocompletado con IA.
- **Rutinas, supersets y prescripciones (`Routines`)**: prescripción independiente por rutina y por serie, días programados, grupos/splits, reordenación, duplicación, plantillas predefinidas, generador inteligente de rutinas, bloques de entrenamiento (**Mesocycles**) con progresión semanal y enlaces `#share=` compatibles con la PWA SetCounter.
- **Entrenamiento activo, widget y Wear OS**: entrada numérica enfocada, tipos de serie (`WARMUP`, `WORKING`, `DROPSET`, `FAILURE`), RPE/RIR, calculadora de discos (`kg` / `lb`), intercambio transaccional de ejercicios en vivo, modo manos libres con TTS, recuperación tras cierre/crash, notificación persistente interactiva en pantalla de bloqueo (`RestTimerForegroundService` + `RestTimerAlarmReceiver`), **widget interactivo de pantalla de inicio** (`ActiveWorkoutWidgetProvider` + `ActiveWorkoutWidgetActionReceiver`) y **app compañera Wear OS** (`:wear` + `:wear-protocol`).
- **Historial, métricas y progreso (`Progress`)**: búsqueda, calendario de consistencia, comparación entre dos sesiones, registro manual de sesiones pasadas, récords personales (e1RM Epley, peso, reps, tiempo, distancia), gráficos de evolución, peso corporal y 10 medidas corporales.
- **Timers independientes**: cronómetro, cuenta atrás y Tabata persistidos entre reinicios.
- **Sincronización multi-dispositivo y Portal de Coaching (Supabase)**: autenticación email/contraseña y Google OAuth PKCE vía Chrome Custom Tabs, outbox offline coalescente con tombstones y LWW sobre 8 tablas JSONB compatibles con la PWA, suscripciones Realtime, invitaciones por enlace profundo, controles granulares de privacidad (`ShareScope`) y notas privadas de entrenador.
- **Asistente IA con Gemini**: modo proxy alojado (sin configurar clave) o clave propia (*BYOK*) cifrada con Android Keystore, con 55 herramientas locales y persistencia de conversaciones.
- **Backups, exportaciones e i18n**: copias completas `forge_backup` (Merge / Replace), importador de backups `.json` de la PWA SetCounter, exportaciones `.csv`, `.txt` e `.ics`, copias automáticas periódicas y soporte bilingüe completo **Español / Inglés**.

---

## Requisitos del entorno

- **Android Studio** (con SDK Platform 37.2 y Build-Tools instalados) o Android SDK CLI.
- **JDK 17+** (para compilación local se recomienda el JBR incluido en Android Studio; los workflows de GitHub Actions usan Temurin JDK 21; `compileOptions` / `jvmTarget` apuntan a bytecode Java 17).
- **Gradle**: incluido vía wrapper (`./gradlew` / `.\gradlew.bat`, Gradle `9.9.3`, AGP `9.5.3`, Kotlin `2.5.0`; versiones canónicas en `gradle/libs.versions.toml`).

---

## Inicio rápido

1. **Clona o abre el repositorio** (`C:\routine-manager-android`):

   ```powershell
   git clone https://github.com/jcantero1998/routine-manager-android.git
   cd routine-manager-android
   ```

2. **Configura `local.properties`** copiando la plantilla incluida:

   ```powershell
   Copy-Item local.properties.example local.properties
   ```

   Edita `sdk.dir` apuntando a tu Android SDK local (Android Studio lo rellena automáticamente al abrir el proyecto). Los valores de `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` y `AI_CHAT_BASE_URL` son opcionales: si se omiten, se usan los endpoints compartidos de producción por defecto.

3. **Abre en Android Studio** o ejecuta Gradle desde PowerShell:

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

   .\gradlew.bat testDebugUnitTest --console=plain
   .\gradlew.bat assembleDebug --console=plain
   ```

   En macOS / Linux:

   ```bash
   ./gradlew testDebugUnitTest --console=plain
   ./gradlew assembleDebug --console=plain
   ```

---

## Comandos habituales de Gradle

| Comando | Descripción |
|---|---|
| `.\gradlew.bat verifyAll` | Ejecuta tests unitarios, Android Lint y builds debug en `:wear-protocol`, `:wear` y `:app`. |
| `.\gradlew.bat testAll` | Ejecuta todas las suites unitarias JVM (37 en `:app`, 3 en `:wear`, 1 en `:wear-protocol`). |
| `.\gradlew.bat :app:assembleDebug :wear:assembleDebug` | Compila los APKs de debug de teléfono y reloj. |
| `.\gradlew.bat :app:installDebug` | Instala el build de debug (`com.routinemanager.app.debug`) en el emulador o dispositivo conectado. |
| `.\gradlew.bat connectedDebugAndroidTest` | Ejecuta los 9 suites instrumentados (`app/src/androidTest/`, requiere emulador/dispositivo). |
| `.\gradlew.bat :app:assembleRelease :wear:assembleRelease` | Compila APKs de release con R8/ProGuard y `lintVitalRelease`. |
| `.\gradlew.bat :app:bundleRelease :wear:bundleRelease` | Genera los Android App Bundles (`.aab`) de teléfono y Wear OS. |
| `.\gradlew.bat :app:lintDebug :wear:lintDebug` | Ejecuta Android Lint sobre ambos módulos Android. |

---

## Estructura del repositorio

```text
routine-manager-android/
├── .github/workflows/       # Pipelines CI (verifyAll), Release (AAB/APK teléfono + Wear) y gráficos Play Store
├── app/
│   ├── schemas/             # Esquemas JSON exportados de Room (v1 a v7)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/forge/workout/
│   │   │   │   ├── di/      # AppContainer (inyección manual de dependencias)
│   │   │   │   ├── domain/  # Modelos puros y motores (workout, stats, mesocycle, timer, export, share, templates)
│   │   │   │   ├── data/    # Room, DataStore, security, repositorios, backups, auth, sync, coaching, ai
│   │   │   │   ├── service/ # ActiveWorkoutActionController, RestTimerForegroundService, AlarmReceiver, Wear bridge/processor
│   │   │   │   ├── widget/  # ActiveWorkoutWidgetProvider (exportado) + ActiveWorkoutWidgetActionReceiver (no exportado)
│   │   │   │   └── ui/      # Tema Warm Monolith (VIBRANT por defecto), componentes, navegación y pantallas Compose
│   │   │   └── res/         # Recursos, drawables, XML de backup/FileProvider, strings EN/ES
│   │   ├── test/            # Tests unitarios JVM (37 archivos *Test.kt)
│   │   └── androidTest/     # Tests instrumentados Compose, QA y migraciones Room (9 archivos *Test.kt)
│   ├── build.gradle.kts     # Configuración de módulo, BuildConfig y firma opcional de release
│   └── proguard-rules.pro   # Reglas R8 para Kotlinx Serialization, Room y OkHttp
├── wear/                    # App compañera Wear OS (minSdk = 30, UI Compose M3 modular, 3 suites *Test.kt)
├── wear-protocol/           # Módulo Kotlin JVM puro con DTOs de protocolo compartido (1 suite *Test.kt)
├── scripts/                 # play-publish.mjs, play-upload-graphics.mjs, generate-play-store-assets.py
├── store-assets/            # Gráficos generados para Google Play (ES/EN, móvil, tablet, Wear)
├── docs/                    # Documentación técnica viva y documentos históricos de referencia
├── gradle/                  # Version catalog (libs.versions.toml) y wrapper
├── AGENTS.md                # Guía principal para agentes de IA y contribuidores
├── local.properties.example # Plantilla de configuración local y firma
└── README.md
```

---

## Configuración de backend compartido y firma

- La app apunta por defecto al proyecto compartido de Supabase y al proxy Gemini alojado en Netlify, definidos en `app/build.gradle.kts` y sobreescribibles vía `local.properties` o variables de entorno (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `AI_CHAT_BASE_URL`). Consulta todos los detalles en [docs/BACKEND_INTEGRATION.md](./docs/BACKEND_INTEGRATION.md).
- Para compilar builds firmados localmente o en GitHub Actions, consulta [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md).

---

## Índice de documentación

| Documento | Estado | Contenido |
|---|---|---|
| [AGENTS.md](./AGENTS.md) | **Fuente principal** | Arquitectura, fuentes de verdad, matriz de impacto, seguridad y comandos de verificación |
| [docs/ARCHITECTURE.md](./docs/ARCHITECTURE.md) | Viva | Mapa de paquetes (`:app`, `:wear`, `:wear-protocol`), DI manual, migraciones Room v1–v7, servicios, widget y testing |
| [docs/BACKEND_INTEGRATION.md](./docs/BACKEND_INTEGRATION.md) | Viva | Contrato con Supabase (Auth PKCE, 8 tablas de sync, Realtime, Coaching), proxy Gemini y deep links |
| [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md) | Viva | Keystore, firma local/CI (teléfono y Wear OS), R8/ProGuard, gráficos de tienda y `assetlinks.json` |
| [docs/TESTING_GUIDE.md](./docs/TESTING_GUIDE.md) | Viva | Guía manual de pruebas en emulador/dispositivo (`.debug`) y comandos de verificación |
| [docs/DESIGN_SYSTEM.md](./docs/DESIGN_SYSTEM.md) | Viva | Sistema visual **Warm Monolith**, tipografía tabular, paleta `VIBRANT` por defecto y tokens OLED de Wear |
| [docs/UX_REDESIGN.md](./docs/UX_REDESIGN.md) | Viva | Decisiones UX de Home, rutinas y entrenamiento activo |
| [docs/FEATURE_PARITY_MATRIX.md](./docs/FEATURE_PARITY_MATRIX.md) | Histórica | Instantánea QA de paridad frente a la PWA SetCounter (no normativa) |
| [docs/DOMAIN_MODEL.md](./docs/DOMAIN_MODEL.md) | Histórica | Referencia inicial de esquema Room v1–v5 (consultar `ForgeDatabase.kt` y `schemas/7.json`) |
| [docs/PRODUCT_SPEC.md](./docs/PRODUCT_SPEC.md) | Histórica | Análisis funcional inicial de producto (no normativa) |
| [docs/USER_FLOWS.md](./docs/USER_FLOWS.md) | Histórica | Arquitectura de información y flujos iniciales v1 (no normativa) |
| [docs/IMPLEMENTATION_PLAN.md](./docs/IMPLEMENTATION_PLAN.md) | Histórica | Plan histórico por fases v1 (no normativa) |

---

## CI y Releases

- **CI**: cada `push` y `pull_request` sobre `main` ejecuta `verifyAll` (tests unitarios JVM, `lintDebug` y `assembleDebug` en `:wear-protocol`, `:wear` y `:app`) en [GitHub Actions](https://github.com/jcantero1998/routine-manager-android/actions).
- **Releases**: los tags `v*` o ejecuciones manuales (`workflow_dispatch`) ejecutan `testAll`, generan `.aab`, `.apk` y `mapping.txt` para teléfono y Wear OS vía [`.github/workflows/release.yml`](./.github/workflows/release.yml) y publican en Google Play (`<track>` y `wear:<track>`) mediante [`scripts/play-publish.mjs`](./scripts/play-publish.mjs).
- **Gráficos Play Store**: [`.github/workflows/play-store-graphics.yml`](./.github/workflows/play-store-graphics.yml) usa [`scripts/generate-play-store-assets.py`](./scripts/generate-play-store-assets.py) y [`scripts/play-upload-graphics.mjs`](./scripts/play-upload-graphics.mjs). Para detalles de firma y claves, consulta [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md).
