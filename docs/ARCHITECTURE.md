# Arquitectura — Routine Manager (Android & Wear OS)

Documento técnico de referencia sobre la estructura actual del proyecto multi-módulo (`:app`, `:wear`, `:wear-protocol`), su grafo de dependencias, la persistencia en Room v7, la ejecución en segundo plano, el widget interactivo y la estrategia de pruebas.

---

## 1. Visión general de capas

La aplicación sigue una arquitectura limpia offline-first en 4 capas principales sin frameworks de inyección de dependencias externos:

1. **DI (`di/`)**: `AppContainer` instancia perezosamente (`lazy`) la base de datos, repositorios, motores de dominio, clientes HTTP/WebSocket, almacenamiento cifrado y controladores compartidos. `ForgeApplication` conserva la instancia única de `AppContainer`, inicializa `activeWorkoutNotificationCoordinator.start()`, `wearWorkoutSyncBridge.start()`, `syncBootstrap.start()`, `maintenanceScheduler.scheduleOnBoot()` y registra `ActivityLifecycleCallbacks` para rastrear `isAppInForeground` y refrescar el widget.
2. **Domain (`domain/`)**: lógica de negocio en Kotlin puro, independiente de Compose y de SQLite en la medida de lo posible.
3. **Data (`data/`)**: persistencia local (Room v7 + DataStore + archivos internos), cifrado Keystore (`data/security/`), backups/importación, migración TWA heredada, autenticación Supabase, sincronización offline-first, portal de coaching y cliente Gemini AI.
4. **Service, Widget, Wear & UI (`service/`, `widget/`, `ui/`, `:wear`, `:wear-protocol`)**: servicio en primer plano y alarmas para el entrenamiento activo y el descanso, receptor no exportado de acciones del widget, puente/procesador Wear OS y pantallas Jetpack Compose Material 3 (**Warm Monolith** / **Wear Compose M3**).

---

## 2. Mapa de paquetes (`app/src/main/java/com/forge/workout/`)

| Paquete | Responsabilidad |
|---|---|
| `di/` | `AppContainer` — grafo completo de dependencias de la aplicación. |
| `domain/model/` | Modelos inmutables de dominio (`Exercise`, `Routine`, `WorkoutSession`, `BodyweightEntry`, `BodyMeasurementEntry`, `Mesocycle`, `AppSettings`, `SupersetLayout`). |
| `domain/workout/` | `WorkoutEngine`, `WorkoutModalityRunnerController`, `RestTimerController`, `RestTimerCompletionClaimer`, `ActiveWorkoutFocusStore`, `AutoWorkoutRunner`, `IdleSessionPolicy`, `LockScreenWorkoutNotificationFormatter`, `WearWorkoutSnapshotMapper`. |
| `domain/stats/` | `StatsEngine` — e1RM (Epley), normalización por `WeightCountMode` / barra / peso corporal, cálculo de PRs, rachas, foco muscular y mapas de calor. |
| `domain/mesocycle/` | `MesocycleEngine` — planificación semanal, descargas (*deloads*), progresión automática y adherencia. |
| `domain/templates/` | `BuiltInTemplates`, `RoutineGeneratorEngine` — programas base y generador inteligente de 6 pasos. |
| `domain/timer/` | `StandaloneTimersController` — cronómetro, cuenta atrás y Tabata con persistencia de estado. |
| `domain/share/` | `RoutineShareCodec`, `WorkoutShareReport` — enlaces `#share=` compatibles con la PWA y exportación visual/PDF de resúmenes. |
| `domain/export/` | `ForgeExporters` — exportación a CSV, reporte TXT y calendario `.ics`. |
| `domain/util/` | `UnitConverter`, `PlateCalculator`, `StarterCatalog`, `Formatters`. |
| `data/local/` | `ForgeDatabase`, `Entities.kt`, `ForgeDaos.kt`, `SyncEntities.kt`, `SyncDaos.kt`, `Converters.kt`. |
| `data/preferences/` | `SettingsDataStore` / `DataStoreSettingsRepository` — preferencias de usuario y estado persistido de timers activos. |
| `data/security/` | `KeystoreAesGcmCipher` — cifrado AES-256-GCM reutilizable con Android Keystore (sesiones Auth, verificador PKCE y clave Gemini BYOK). |
| `data/repository/` | Implementaciones Room (`RoomExerciseRepository`, `RoomRoutineRepository`, `RoomWorkoutRepository`, `RoomMetricsRepository`, `RoomMesocycleRepository`), `AssetExerciseCatalogRepository` e `ImageStorageManager`. |
| `data/backup/` | `ForgeBackupManager` (export/restore `schemaVersion = 2`, Merge & Replace), `SetCounterBackupImporter` (backups `.json` PWA), `LegacyMigrationHelper` y `MaintenanceScheduler` (copias automáticas y GC de fotos huérfanas). |
| `data/auth/` | `AuthManager`, `OkHttpSupabaseAuthApi`, `EncryptedAuthTokenStorage`, `PkceUtils`, `SharedPrefsSyncMetadataStorage`. |
| `data/sync/` | `SyncOrchestrator` (`stopAndAwait`), `SyncBootstrap`, `SyncApplier`, `PwaSyncCodec`, `SupabaseSyncTransport` (paginación tie-breaker por `id`), `SupabaseRealtimeClient`, `RoomSyncOutboxBackend`, `RoomSyncCursorStorage`, `InitialSyncSeeder`, `LocalSyncWiper`, `NetworkMonitor`. |
| `data/coaching/` | `AppModeManager`, `SupabaseCoachingApi`, `CoachingRealtimeClient`, `CoachingModels` (`ShareScope`, invitaciones, notas). |
| `data/ai/` y `data/ai/tools/` | `AiAssistantController`, `ExerciseAiAutofillService`, `OkHttpGeminiClient`, `EncryptedAiConfigStorage`, `FileAiConversationStorage`, `AiToolsRegistry` y herramientas locales (`AiReadTools`, `AiRoutineTools`, `AiExerciseTools`, `AiWorkoutTools`, `AiAppTools`). |
| `service/` | `ActiveWorkoutActionController` (único `Mutex` para notificación, widget y Wear), `RestTimerForegroundService` (+ `runRestCountdownWatch`), `RestTimerAlarmReceiver`, `ActiveWorkoutNotificationCoordinator`, `LockScreenNotificationUiSupport`, `ModalityTimerNotificationHelper`, `AndroidRestServiceBridge`, `AlertPlayer`, `ToneSynthesizer`, `VoiceCuePlayer`, `WearWorkoutSyncBridge`, `WearWorkoutCommandProcessor`, `WearWorkoutCommandListenerService`. |
| `widget/` | `ActiveWorkoutWidgetProvider` (exportado solo para `APPWIDGET_UPDATE`) y `ActiveWorkoutWidgetActionReceiver` (no exportado, ejecuta acciones interactivas en `appScope`). |
| `ui/theme/` | Paleta **Warm Monolith** (`Color.kt`, `Theme.kt`, `Type.kt`, `ThemeColor` con `VIBRANT` por defecto y 5 acentos). |
| `ui/components/` | Primitivas reutilizables (`ForgeSurface`, `ForgeHeroCard`, steppers, diálogos, `OledDimOverlay`, mini-bar). |
| `ui/navigation/` | `ForgeNavHost`, rutas, Deep Links y barra inferior de 4 pestañas. |
| `ui/*` | Pantallas y ViewModels por funcionalidad: `today`, `exercises`, `routines`, `workout`, `history`, `progress`, `timers`, `mesocycles`, `assistant`, `account`, `coaching`, `onboarding`, `help`, `settings`, `i18n`. |
| `:wear-protocol` | Módulo Kotlin JVM puro con DTOs `@Serializable` (`WearWorkoutSnapshot`, `WearCommand`, `WearProtocolPaths`, `WearProtocolCodec`). |
| `:wear` | App compañera Wear OS (`WearWorkoutRepository`, `WearClockAnchor`, `WearDataListenerService`, `WearRestAlertScheduler`, `WearRestAlertReceiver`, `WearOngoingActivityHelper`, `WearAlertPlayer`, `WearHaptics`, `WearLocalization` y UI modular en `wear/ui/`). |

---

## 3. Evolución del esquema Room (`ForgeDatabase` v1 → v7)

`ForgeDatabase` (`version = 7`, `exportSchema = true`) guarda los esquemas exportados en `app/schemas/com.forge.workout.data.local.ForgeDatabase/`:

| Versión | Migración | Cambios principales |
|---|---|---|
| **v1** | Base | `exercises`, `routines`, `routine_exercises`, `workout_sessions`, `session_entries`, `logged_sets`, `bodyweight_entries`, `body_measurement_entries`. |
| **v2** | `MIGRATION_1_2` | Añade tabla `mesocycles`, columna `routines.automatic`, y columnas `mesocycleId`, `mesoWeekIndex`, `mesoDay` (con índice) en `workout_sessions`. |
| **v3** | `MIGRATION_2_3` | Añade tablas de sincronización e identidad: `sync_outbox`, `sync_tombstones`, `sync_cursors`, `user_profiles`. |
| **v4** | `MIGRATION_3_4` | Añade columna `supersetGroup` en `routine_exercises` y `session_entries`. |
| **v5** | `MIGRATION_4_5` | Añade columnas `rightWeightKg` y `rightReps` en `logged_sets` para registro unilateral independiente por lado. |
| **v6** | `MIGRATION_5_6` | Añade columnas `tabataWorkSeconds`, `tabataRestSeconds` y `tabataRounds` en `routine_exercises` y `session_entries`. |
| **v7** | `MIGRATION_6_7` | Añade `modalityConfig` en `exercises`, `routine_exercises` y `session_entries`, más `kindOverride` en `routine_exercises`; migra filas Tabata existentes a `TABATA` + JSON `modalityConfig`. |

---

## 4. Temporizador de descanso, notificación activa y ejecución en segundo plano

1. **Estado persistido**: el estado activo del temporizador de descanso (`ActiveRestTimerState`) se guarda en DataStore, de forma que la app conoce el instante exacto de finalización aunque el proceso muera.
2. **Servicio en primer plano**: `RestTimerForegroundService` (`foregroundServiceType="specialUse"`, subtipo `active_workout_and_rest_timer`) hospeda tanto la notificación interactiva persistente de entrenamiento activo como el temporizador de descanso en curso.
3. **Acciones unificadas y seguras**: notificación, widget (`ActiveWorkoutWidgetActionReceiver`, `exported="false"`) y reloj (`WearWorkoutCommandProcessor` sobre `appScope`) comparten `ActiveWorkoutActionController` con un único `Mutex`.
4. **Alarma exacta**: `RestTimerAlarmReceiver` programa una alarma exacta (`SCHEDULE_EXACT_ALARM`) y coordina con `RestTimerCompletionClaimer` para disparar `AlertPlayer` / vibración / notificación exactamente una vez incluso en Doze o con pantalla apagada.
5. **Cierre limpio y TTS**: `VoiceCuePlayer` anuncia series y cambios en el modo manos libres respetando el idioma activo (`ForgeLocale`).

---

## 5. Estrategia de pruebas

- **Tests unitarios JVM (`testAll` — 41 suites totales)**:
  - `:app` (`app/src/test/`, **37 suites**): motores de dominio, `StatsEngine`, `PwaSyncCodecTest`, `SyncEngineTest`, `ActiveWorkoutActionControllerTest`, `WearWorkoutCommandProcessorTest`, `WearWorkoutSnapshotMapperTest`, APIs Auth/Coaching/Gemini con `MockWebServer`, importadores/exportadores, `LocalizationTest` (incluye paridad de claves XML EN/ES en `:app` y `:wear`).
  - `:wear` (`wear/src/test/`, **3 suites**): `WearFormattersTest`, `WearClockAnchorTest`, `WearStringsTest`.
  - `:wear-protocol` (`wear-protocol/src/test/`, **1 suite**): `WearProtocolCodecTest`.
- **Android Lint & Release**: `verifyAll` ejecuta `testAll`, `:wear:lintDebug`, `:app:lintDebug`, `:wear:assembleDebug` y `:app:assembleDebug`.
- **Tests instrumentados Android (`app/src/androidTest/`, 9 suites)**: validan migraciones reales de Room (`DatabaseMigrationTest`), escenarios completos E2E/QA en Room + Compose (`ForgeAcceptanceScenariosTest`, `ForgeRealWorldQaTest`), flujos de cuenta/asistente/coaching/localización y capturas visuales (`VisualAuditCaptureTest`).
