# Routine Manager (Android)

[![Android CI](https://github.com/jcantero1998/routine-manager-android/actions/workflows/ci.yml/badge.svg)](https://github.com/jcantero1998/routine-manager-android/actions/workflows/ci.yml)

Aplicación nativa Android offline-first para gestión de entrenamiento de fuerza, construida con **Kotlin**, **Jetpack Compose** y **Material 3** siguiendo el sistema de diseño **Warm Monolith**.

- **Application ID (Play Store)**: `com.routinemanager.app` *(namespace Kotlin interno: `com.forge.workout`)*
- **Nombre visible**: Routine Manager
- **SDK**: `minSdk = 26` (Android 8.0) · `targetSdk = 36` · `compileSdk = 36`
- **Almacenamiento local**: Room SQLite (`ForgeDatabase`, `version = 5`, `exportSchema = true`) + Jetpack DataStore + almacenamiento interno de imágenes
- **Backend compartido (opcional / multi-dispositivo)**: Supabase (Auth, PostgREST, Realtime) y proxy Gemini en Netlify

---

## Funcionalidades principales

- **Biblioteca de ejercicios (`Exercises`)**: 7 tipos de ejercicio (`WEIGHT_REPS`, `WEIGHT_TIME`, `WEIGHT_REPS_TIME_DISTANCE`, `TIME`, `DISTANCE`, `BODYWEIGHT_REPS`, `BODYWEIGHT_TIME`), grupos musculares, equipamiento, seguimiento unilateral (incluyendo registro independiente por lado derecho/izquierdo en Room v5), ejercicios alternativos, notas, fotos locales y catálogo inicial (*Starter Pack*).
- **Rutinas, supersets y prescripciones (`Routines`)**: prescripción independiente por rutina y por serie, días programados, grupos/splits, reordenación, duplicación, plantillas predefinidas, generador inteligente de rutinas, bloques de entrenamiento (**Mesocycles**) con progresión semanal y enlaces `#share=` compatibles con la PWA SetCounter.
- **Entrenamiento activo y temporizador de descanso**: entrada numérica enfocada, tipos de serie (`WARMUP`, `WORKING`, `DROPSET`, `FAILURE`), RPE/RIR, calculadora de discos (`kg` / `lb`), intercambio transaccional de ejercicios en vivo, modo manos libres con TTS, recuperación tras cierre/crash y `RestTimerForegroundService` + `RestTimerAlarmReceiver` con alertas con pantalla bloqueada.
- **Historial, métricas y progreso (`Progress`)**: búsqueda, calendario de consistencia, comparación entre dos sesiones, registro manual de sesiones pasadas, récords personales (e1RM Epley, peso, reps, tiempo, distancia), gráficos de evolución, peso corporal y 10 medidas corporales.
- **Timers independientes**: cronómetro, cuenta atrás y Tabata persistidos entre reinicios.
- **Sincronización multi-dispositivo y Portal de Coaching (Supabase)**: autenticación email/contraseña y Google OAuth PKCE vía Chrome Custom Tabs, outbox offline coalescente con tombstones y LWW sobre 8 tablas JSONB compatibles con la PWA, suscripciones Realtime, invitaciones por enlace profundo, controles granulares de privacidad (`ShareScope`) y notas privadas de entrenador.
- **Asistente IA con Gemini**: modo proxy alojado (sin configurar clave) o clave propia (*BYOK*) cifrada con Android Keystore, con 55 herramientas locales y persistencia de conversaciones.
- **Backups, exportaciones e i18n**: copias completas `forge_backup` (Merge / Replace), importador de backups `.json` de la PWA SetCounter, exportaciones `.csv`, `.txt` e `.ics`, copias automáticas periódicas y soporte bilingüe completo **Español / Inglés**.

---

## Requisitos del entorno

- **Android Studio** (con SDK Platform 36 y Build-Tools instalados) o Android SDK CLI.
- **JDK 17+** (para compilación local se recomienda el JBR incluido en Android Studio; los workflows de GitHub Actions usan Temurin JDK 21; `compileOptions` / `jvmTarget` apuntan a bytecode Java 17).
- **Gradle**: incluido vía wrapper (`./gradlew` / `.\gradlew.bat`, Gradle `9.9.2`, AGP `9.5.3`, Kotlin `2.2.10`).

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
| `.\gradlew.bat testDebugUnitTest` | Ejecuta las 30 suites de tests unitarios JVM (`app/src/test/`). |
| `.\gradlew.bat assembleDebug` | Compila el APK de debug en `app/build/outputs/apk/debug/app-debug.apk`. |
| `.\gradlew.bat installDebug` | Instala el build de debug en el emulador o dispositivo conectado por ADB. |
| `.\gradlew.bat connectedDebugAndroidTest` | Ejecuta los 9 suites instrumentados (`app/src/androidTest/`, requiere emulador/dispositivo). |
| `.\gradlew.bat assembleRelease` | Compila el APK de release con R8/ProGuard (firmado si hay keystore configurada, sin firmar en caso contrario). |
| `.\gradlew.bat bundleRelease` | Genera el Android App Bundle (`.aab`) de release. |
| `.\gradlew.bat lintDebug` | Ejecuta Android Lint sobre el código de debug. |

---

## Estructura del repositorio

```text
routine-manager-android/
├── .github/workflows/       # Pipelines CI (tests + debug APK) y Release (AAB/APK)
├── app/
│   ├── schemas/             # Esquemas JSON exportados de Room (v1 a v5)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/forge/workout/
│   │   │   │   ├── di/      # AppContainer (inyección manual de dependencias)
│   │   │   │   ├── domain/  # Modelos puros, motores (workout, stats, mesocycle, timer, export, share, templates)
│   │   │   │   ├── data/    # Room, DataStore, repositorios, backups, auth, sync, coaching, ai
│   │   │   │   ├── service/ # RestTimerForegroundService, AlarmReceiver, AlertPlayer, VoiceCuePlayer
│   │   │   │   └── ui/      # Tema Warm Monolith, componentes, navegación y pantallas Compose
│   │   │   └── res/         # Recursos, drawables, XML de backup/FileProvider, strings EN/ES
│   │   ├── test/            # Tests unitarios JVM (30 archivos *Test.kt)
│   │   └── androidTest/     # Tests instrumentados Compose, QA y migraciones Room (9 archivos *Test.kt)
│   ├── build.gradle.kts     # Configuración de módulo, BuildConfig y firma opcional de release
│   └── proguard-rules.pro   # Reglas R8 para Kotlinx Serialization, Room y OkHttp
├── docs/                    # Documentación de arquitectura, backend, diseño, QA y release
├── gradle/                  # Version catalog (libs.versions.toml) y wrapper
├── AGENTS.md                # Convenciones y reglas para agentes/contribuidores en este repo
├── local.properties.example # Plantilla de configuración local y firma
└── README.md
```

---

## Configuración de backend compartido y firma

- La app apunta por defecto al proyecto compartido de Supabase y al proxy Gemini alojado en Netlify, definidos en `app/build.gradle.kts` y sobreescribibles vía `local.properties` o variables de entorno (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `AI_CHAT_BASE_URL`). Consulta todos los detalles en [docs/BACKEND_INTEGRATION.md](./docs/BACKEND_INTEGRATION.md).
- Para compilar builds firmados localmente o en GitHub Actions, consulta [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md).

---

## Índice de documentación

| Documento | Contenido |
|---|---|
| [AGENTS.md](./AGENTS.md) | Reglas de arquitectura, persistencia Room, seguridad, UI y verificación |
| [docs/ARCHITECTURE.md](./docs/ARCHITECTURE.md) | Mapa de paquetes, DI manual, migraciones Room v1–v5, servicios en segundo plano y testing |
| [docs/BACKEND_INTEGRATION.md](./docs/BACKEND_INTEGRATION.md) | Contrato con Supabase (Auth PKCE, 8 tablas de sync, Realtime, Coaching) y proxy Gemini |
| [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md) | Generación de keystore, firma local/CI, R8/ProGuard y `assetlinks.json` |
| [docs/TESTING_GUIDE.md](./docs/TESTING_GUIDE.md) | Guía manual de pruebas en emulador/dispositivo y comandos de verificación |
| [docs/DESIGN_SYSTEM.md](./docs/DESIGN_SYSTEM.md) | Sistema visual **Warm Monolith**, tipografía tabular, colores y tokens |
| [docs/UX_REDESIGN.md](./docs/UX_REDESIGN.md) | Decisiones UX de Home, rutinas y entrenamiento activo |
| [docs/FEATURE_PARITY_MATRIX.md](./docs/FEATURE_PARITY_MATRIX.md) | Matriz de paridad funcional frente a la PWA SetCounter |
| [docs/DOMAIN_MODEL.md](./docs/DOMAIN_MODEL.md) | Modelo de dominio, especificaciones de entidades y formato de backups |
| [docs/PRODUCT_SPEC.md](./docs/PRODUCT_SPEC.md) | Análisis funcional inicial de producto |
| [docs/USER_FLOWS.md](./docs/USER_FLOWS.md) | Arquitectura de información y flujos de usuario (referencia inicial) |
| [docs/IMPLEMENTATION_PLAN.md](./docs/IMPLEMENTATION_PLAN.md) | Plan histórico por fases (referencia inicial) |

---

## CI y Releases

- **CI**: cada `push` y `pull_request` sobre `main` ejecuta tests unitarios JVM, `lintDebug` y `assembleDebug` en [GitHub Actions](https://github.com/jcantero1998/routine-manager-android/actions).
- **Releases**: los tags `v*` o ejecuciones manuales (`workflow_dispatch`) generan `.aab`, `.apk` y `mapping.txt` vía [`.github/workflows/release.yml`](./.github/workflows/release.yml), y permiten subir el AAB firmado a Google Play mediante [`scripts/play-publish.mjs`](./scripts/play-publish.mjs). Para configurar la firma automática y las claves, consulta [docs/RELEASE_AND_SIGNING.md](./docs/RELEASE_AND_SIGNING.md).
