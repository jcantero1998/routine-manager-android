package com.forge.workout.di

import android.content.Context
import androidx.room.withTransaction
import com.forge.workout.BuildConfig
import com.forge.workout.data.ai.AiAssistantController
import com.forge.workout.data.ai.AiChatClient
import com.forge.workout.data.ai.AiConfigStorage
import com.forge.workout.data.ai.AiConversationStorage
import com.forge.workout.data.ai.EncryptedAiConfigStorage
import com.forge.workout.data.ai.ExerciseAiAutofillService
import com.forge.workout.data.ai.FileAiConversationStorage
import com.forge.workout.data.ai.FileLocalBackupSnapshotStore
import com.forge.workout.data.ai.LocalBackupSnapshotStore
import com.forge.workout.data.ai.OkHttpGeminiClient
import com.forge.workout.data.ai.tools.AiToolDeps
import com.forge.workout.data.ai.tools.AiToolsRegistry
import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.EncryptedAuthTokenStorage
import com.forge.workout.data.auth.OkHttpSupabaseAuthApi
import com.forge.workout.data.auth.SharedPrefsSyncMetadataStorage
import com.forge.workout.data.auth.SupabaseAuthApi
import com.forge.workout.data.auth.SyncMetadataStorage
import com.forge.workout.data.backup.ForgeBackupManager
import com.forge.workout.data.backup.MaintenanceScheduler
import com.forge.workout.data.coaching.AppModeManager
import com.forge.workout.data.coaching.AppModeStorage
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.coaching.CoachingApi
import com.forge.workout.data.coaching.CoachingRealtimeClient
import com.forge.workout.data.coaching.SharedPrefsAppModeStorage
import com.forge.workout.data.coaching.SupabaseCoachingApi
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.preferences.DataStoreSettingsRepository
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.AssetExerciseCatalogRepository
import com.forge.workout.data.repository.ExerciseCatalogRepository
import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.ImageStorageManager
import com.forge.workout.data.repository.MesocycleRepository
import com.forge.workout.data.repository.MetricsRepository
import com.forge.workout.data.repository.RoomExerciseRepository
import com.forge.workout.data.repository.RoomMesocycleRepository
import com.forge.workout.data.repository.RoomMetricsRepository
import com.forge.workout.data.repository.RoomRoutineRepository
import com.forge.workout.data.repository.RoomWorkoutRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.data.sync.DefaultSyncMutationHook
import com.forge.workout.data.sync.InitialSyncSeeder
import com.forge.workout.data.sync.LocalSyncWiper
import com.forge.workout.data.sync.NetworkMonitor
import com.forge.workout.data.sync.RoomSyncApplierBackend
import com.forge.workout.data.sync.RoomSyncCursorStorage
import com.forge.workout.data.sync.RoomSyncOutboxBackend
import com.forge.workout.data.sync.SupabaseRealtimeClient
import com.forge.workout.data.sync.SupabaseSyncTransport
import com.forge.workout.data.sync.SyncApplier
import com.forge.workout.data.sync.SyncBootstrap
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.data.sync.SyncOrchestrator
import com.forge.workout.data.sync.SyncOutboxStore
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.data.sync.SyncTransport
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.timer.StandaloneTimersController
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.domain.util.StarterCatalog
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.AutoWorkoutRunner
import com.forge.workout.domain.workout.RestTimerCompletionClaimer
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import com.forge.workout.domain.workout.WorkoutModalityRunnerController
import com.forge.workout.service.ActiveWorkoutActionController
import com.forge.workout.service.ActiveWorkoutNotificationCoordinator
import com.forge.workout.service.AlertPlayer
import com.forge.workout.service.AndroidModalityNotificationBridge
import com.forge.workout.service.AndroidRestServiceBridge
import com.forge.workout.service.RestTimerForegroundService
import com.forge.workout.service.VoiceCuePlayer
import com.forge.workout.service.WearWorkoutCommandProcessor
import com.forge.workout.service.WearWorkoutSyncBridge
import com.forge.workout.ui.i18n.ForgeLocale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var currentLanguage: AppLanguage = AppLanguage.SYSTEM
        private set

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var allowBackgroundVibration: Boolean = false
        private set

    fun localizedContext(language: AppLanguage = currentLanguage): Context =
        ForgeLocale.localizedContext(appContext, language)

    val database: ForgeDatabase by lazy { ForgeDatabase.create(appContext) }

    /** Lightweight COUNT(*)-backed emptiness check for first-run onboarding gating. */
    val isLibraryEmptyFlow: Flow<Boolean> by lazy {
        combine(
            database.exerciseDao().observeCount(),
            database.routineDao().observeCount(),
            database.workoutDao().observeCompletedCount(),
        ) { exCount, rtCount, sessCount ->
            exCount == 0 && rtCount == 0 && sessCount == 0
        }.distinctUntilChanged()
    }
    val imageStorageManager: ImageStorageManager by lazy { ImageStorageManager(appContext) }

    private val exerciseLocaleSyncMutex = Mutex()
    private val exerciseLocalePrefs by lazy {
        appContext.getSharedPreferences("forge_exercise_locale_prefs", Context.MODE_PRIVATE)
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext).also { repo ->
            repo.settingsFlow
                .onEach {
                    currentLanguage = it.language
                    allowBackgroundVibration = it.vibrateInBackground
                    val isSpanish = ForgeLocale.isSpanish(it.language)
                    val targetCode = if (isSpanish) "es" else "en"
                    if (exerciseLocalePrefs.getString(KEY_LAST_LOCALIZED_EXERCISE_LANG, null) != targetCode) {
                        appScope.launch(Dispatchers.IO) {
                            localizeLibraryExercisesForLanguage(isSpanish = isSpanish)
                        }
                    }
                }
                .launchIn(appScope)
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val authTokenStorage: EncryptedAuthTokenStorage by lazy {
        EncryptedAuthTokenStorage(appContext)
    }

    val syncMetadataStorage: SyncMetadataStorage by lazy {
        SharedPrefsSyncMetadataStorage(appContext)
    }

    val supabaseAuthApi: SupabaseAuthApi by lazy {
        OkHttpSupabaseAuthApi(
            httpClient = okHttpClient,
            rawBaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
    }

    val authManager: AuthManager by lazy {
        AuthManager(
            api = supabaseAuthApi,
            storage = authTokenStorage,
            scope = appScope,
        )
    }

    private val defaultCoachingApi: CoachingApi by lazy {
        SupabaseCoachingApi(
            httpClient = okHttpClient,
            rawBaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            authManager = authManager,
        )
    }

    @Volatile
    private var coachingApiOverride: CoachingApi? = null

    val coachingApi: CoachingApi
        get() = coachingApiOverride ?: defaultCoachingApi

    fun setCoachingApiForTest(api: CoachingApi?) {
        coachingApiOverride = api
    }

    val appModeStorage: AppModeStorage by lazy {
        SharedPrefsAppModeStorage(appContext)
    }

    val appModeManager: AppModeManager by lazy {
        AppModeManager(
            currentUser = authManager.currentUser,
            observeIsTrainer = { uid ->
                database.userProfileDao().observeById(uid).map { it?.isTrainer == true }
            },
            storage = appModeStorage,
            scope = appScope,
        )
    }

    val syncCursorStorage: RoomSyncCursorStorage by lazy {
        RoomSyncCursorStorage(database)
    }

    val syncOutboxBackend: RoomSyncOutboxBackend by lazy {
        RoomSyncOutboxBackend(database)
    }

    val syncOutboxStore: SyncOutboxStore by lazy {
        SyncOutboxStore(syncOutboxBackend)
    }

    val syncApplierBackend: RoomSyncApplierBackend by lazy {
        RoomSyncApplierBackend(database)
    }

    val syncApplier: SyncApplier by lazy {
        SyncApplier(
            backend = syncApplierBackend,
            imageImporter = { dataUrl -> imageStorageManager.importFromBase64DataUrl(dataUrl).getOrNull() },
        )
    }

    val syncTransport: SyncTransport by lazy {
        SupabaseSyncTransport(
            httpClient = okHttpClient,
            rawBaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            authManager = authManager,
        )
    }

    val syncOrchestrator: SyncOrchestrator by lazy {
        SyncOrchestrator(
            outbox = syncOutboxStore,
            cursors = syncCursorStorage,
            transport = syncTransport,
            applier = syncApplier,
            scope = appScope,
        )
    }

    val syncMutationHook: SyncMutationHook by lazy {
        DefaultSyncMutationHook(
            db = database,
            outboxStore = syncOutboxStore,
            shouldCaptureOutbox = {
                authManager.currentUser.value != null || syncMetadataStorage.getLastSyncedUserId() != null
            },
            notifyChange = { syncOrchestrator.notifyLocalChange() },
            imageStorageManager = imageStorageManager,
        )
    }

    val realtimeClient: SupabaseRealtimeClient by lazy {
        SupabaseRealtimeClient(
            httpClient = okHttpClient,
            rawBaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            authManager = authManager,
            applier = syncApplier,
            applierBackend = syncApplierBackend,
            pullExercisesFirst = { syncOrchestrator.pullTable(SyncTable.EXERCISES) },
            pullTableFallback = { table -> syncOrchestrator.pullTable(table) },
            scope = appScope,
        )
    }

    val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(appContext)
    }

    val localSyncWiper: LocalSyncWiper by lazy {
        LocalSyncWiper(
            restTimerController = restTimerController,
            metadataStorage = syncMetadataStorage,
            orchestrator = syncOrchestrator,
            realtimeClient = realtimeClient,
            networkMonitor = networkMonitor,
            clearLocalDatabase = { backupManager.resetAllLocalData() },
            clearAuxiliaryUserData = {
                imageStorageManager.deleteAllImages()
                localBackupSnapshotStore.clearAll()
                aiAssistantController.clearAll()
                aiConfigStorage.clearApiKey()
                runCatching { java.io.File(appContext.cacheDir, "exports").deleteRecursively() }
                appModeStorage.setAppView(AppView.CLIENT)
                wearWorkoutSyncBridge.clearSnapshot()
            },
        )
    }

    val initialSyncSeeder: InitialSyncSeeder by lazy {
        InitialSyncSeeder(
            db = database,
            outboxStore = syncOutboxStore,
            metadataStorage = syncMetadataStorage,
            imageStorageManager = imageStorageManager,
        )
    }

    val syncBootstrap: SyncBootstrap by lazy {
        SyncBootstrap(
            authManager = authManager,
            metadataStorage = syncMetadataStorage,
            wiper = localSyncWiper,
            seeder = initialSyncSeeder,
            orchestrator = syncOrchestrator,
            realtimeClient = realtimeClient,
            networkMonitor = networkMonitor,
            scope = appScope,
            coachingRealtimeClient = coachingRealtimeClient,
        )
    }

    val exerciseCatalogRepository: ExerciseCatalogRepository by lazy {
        AssetExerciseCatalogRepository(appContext)
    }

    val exerciseRepository: ExerciseRepository by lazy {
        RoomExerciseRepository(
            db = database,
            exerciseDao = database.exerciseDao(),
            routineDao = database.routineDao(),
            workoutDao = database.workoutDao(),
            imageStorageManager = imageStorageManager,
            syncHook = syncMutationHook,
        )
    }

    val mesocycleRepository: MesocycleRepository by lazy {
        RoomMesocycleRepository(
            mesocycleDao = database.mesocycleDao(),
            syncHook = syncMutationHook,
        )
    }

    val routineRepository: RoutineRepository by lazy {
        RoomRoutineRepository(
            db = database,
            routineDao = database.routineDao(),
            mesocycleDao = database.mesocycleDao(),
            syncHook = syncMutationHook,
        )
    }

    val workoutRepository: WorkoutRepository by lazy {
        RoomWorkoutRepository(
            db = database,
            workoutDao = database.workoutDao(),
            syncHook = syncMutationHook,
        )
    }

    val metricsRepository: MetricsRepository by lazy {
        RoomMetricsRepository(
            metricsDao = database.metricsDao(),
            syncHook = syncMutationHook,
        )
    }

    val alertPlayer: AlertPlayer by lazy {
        AlertPlayer(
            context = appContext,
            isAppInForeground = { isAppInForeground },
            allowBackgroundVibration = { allowBackgroundVibration },
        )
    }
    val voiceCuePlayer: VoiceCuePlayer by lazy { VoiceCuePlayer(appContext) }

    val standaloneTimersController: StandaloneTimersController by lazy {
        StandaloneTimersController(
            settingsRepo = settingsRepository,
            alertPlayer = alertPlayer,
            voiceCuePlayer = voiceCuePlayer,
            scope = appScope,
        )
    }

    val activeWorkoutFocusStore: ActiveWorkoutFocusStore by lazy {
        ActiveWorkoutFocusStore()
    }

    val restTimerCompletionClaimer: RestTimerCompletionClaimer by lazy {
        RestTimerCompletionClaimer(settingsRepository)
    }

    val restTimerController: RestTimerController by lazy {
        RestTimerController(
            settingsRepo = settingsRepository,
            bridge = AndroidRestServiceBridge(
                context = appContext,
                settingsRepo = settingsRepository,
                alertPlayer = alertPlayer,
                completionClaimer = restTimerCompletionClaimer,
                hasActiveWorkoutNotification = {
                    val settings = settingsRepository.getSettings()
                    settings.showActiveWorkoutNotification &&
                        RestTimerForegroundService.hasNotificationPermission(appContext) &&
                        workoutRepository.getActiveSession() != null
                },
                isAppInForeground = { isAppInForeground },
                scope = appScope,
            ),
        )
    }

    val activeWorkoutNotificationCoordinator: ActiveWorkoutNotificationCoordinator by lazy {
        ActiveWorkoutNotificationCoordinator(
            context = appContext,
            workoutRepository = workoutRepository,
            restTimerController = restTimerController,
            settingsRepository = settingsRepository,
            focusStore = activeWorkoutFocusStore,
            isAppInForeground = { isAppInForeground },
            scope = appScope,
        )
    }

    val wearWorkoutSyncBridge: WearWorkoutSyncBridge by lazy {
        WearWorkoutSyncBridge(
            context = appContext,
            workoutRepository = workoutRepository,
            restTimerController = restTimerController,
            settingsRepository = settingsRepository,
            focusStore = activeWorkoutFocusStore,
            scope = appScope,
        )
    }

    val activeWorkoutActionController: ActiveWorkoutActionController by lazy {
        ActiveWorkoutActionController(
            context = appContext,
            workoutRepository = workoutRepository,
            workoutEngine = workoutEngine,
            settingsRepository = settingsRepository,
            activeWorkoutFocusStore = activeWorkoutFocusStore,
            restTimerController = restTimerController,
            alertPlayer = alertPlayer,
        )
    }

    val wearWorkoutCommandProcessor: WearWorkoutCommandProcessor by lazy {
        WearWorkoutCommandProcessor(
            actionController = activeWorkoutActionController,
            scope = appScope,
            onRequestSync = { wearWorkoutSyncBridge.pushCurrentSnapshotNow() },
            onMutated = {
                activeWorkoutNotificationCoordinator.requestSync()
                wearWorkoutSyncBridge.pushCurrentSnapshotNow()
            },
        )
    }

    val workoutEngine: WorkoutEngine by lazy {
        WorkoutEngine(
            workoutRepo = workoutRepository,
            routineRepo = routineRepository,
            exerciseRepo = exerciseRepository,
            settingsRepo = settingsRepository,
        )
    }

    val autoWorkoutRunner: AutoWorkoutRunner by lazy {
        AutoWorkoutRunner(
            workoutRepo = workoutRepository,
            workoutEngine = workoutEngine,
            restTimerController = restTimerController,
            settingsRepo = settingsRepository,
            alertPlayer = alertPlayer,
            voiceCuePlayer = voiceCuePlayer,
            scope = appScope,
        )
    }

    val modalityRunnerController: WorkoutModalityRunnerController by lazy {
        WorkoutModalityRunnerController(
            workoutRepo = workoutRepository,
            workoutEngine = workoutEngine,
            restTimerController = restTimerController,
            settingsRepo = settingsRepository,
            alertPlayer = alertPlayer,
            voiceCuePlayer = voiceCuePlayer,
            notificationBridge = AndroidModalityNotificationBridge(appContext),
            formatBlockOrSetLabel = { isTimedBlock, pos, lang ->
                val lctx = localizedContext(lang)
                if (isTimedBlock) {
                    lctx.getString(com.forge.workout.R.string.workout_block_pill_desc, pos)
                } else {
                    lctx.getString(com.forge.workout.R.string.workout_set_completed_label, pos)
                }
            },
            scope = appScope,
        )
    }

    val backupManager: ForgeBackupManager by lazy {
        ForgeBackupManager(
            db = database,
            settingsRepo = settingsRepository,
            imageStorageManager = imageStorageManager,
        )
    }

    val aiConfigStorage: AiConfigStorage by lazy {
        EncryptedAiConfigStorage(appContext)
    }

    val aiConversationStorage: AiConversationStorage by lazy {
        FileAiConversationStorage(appContext)
    }

    val localBackupSnapshotStore: LocalBackupSnapshotStore by lazy {
        FileLocalBackupSnapshotStore(appContext)
    }

    val maintenanceScheduler: MaintenanceScheduler by lazy {
        MaintenanceScheduler(
            settingsRepo = settingsRepository,
            backupManager = backupManager,
            backupSnapshots = localBackupSnapshotStore,
            exerciseRepo = exerciseRepository,
            pruneOrphanImages = { referenced -> imageStorageManager.pruneOrphans(referenced) },
            scope = appScope,
        )
    }

    val coachingRealtimeClient: CoachingRealtimeClient by lazy {
        CoachingRealtimeClient(
            httpClient = okHttpClient,
            rawBaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            authManager = authManager,
            scope = appScope,
        )
    }

    private val aiOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .build()
    }

    private val defaultAiChatClient: AiChatClient by lazy {
        OkHttpGeminiClient(
            httpClient = aiOkHttpClient,
            rawHostedBaseUrl = BuildConfig.AI_CHAT_BASE_URL,
            hostedAccessTokenProvider = { forceRefresh ->
                authManager.getValidAccessToken(forceRefresh = forceRefresh)
            },
        )
    }

    @Volatile
    private var aiChatClientOverride: AiChatClient? = null

    fun setAiChatClientForTest(client: AiChatClient?) {
        aiChatClientOverride = client
    }

    val aiToolDeps: AiToolDeps by lazy {
        AiToolDeps(
            exerciseRepo = exerciseRepository,
            routineRepo = routineRepository,
            workoutRepo = workoutRepository,
            workoutEngine = workoutEngine,
            restTimerController = restTimerController,
            metricsRepo = metricsRepository,
            timersController = standaloneTimersController,
            settingsRepo = settingsRepository,
            backupManager = backupManager,
            backupSnapshots = localBackupSnapshotStore,
            onNavigate = { target -> aiAssistantController.emitNavigation(target) },
            onClearConversations = { aiAssistantController.clearAll() },
            getLanguage = { currentLanguage },
            isSpanishLanguage = { ForgeLocale.isSpanish(currentLanguage) },
            resetAllLocalData = { backupManager.resetAllLocalData() },
        )
    }

    val aiToolsRegistry: AiToolsRegistry by lazy {
        AiToolsRegistry(aiToolDeps)
    }

    val aiAssistantController: AiAssistantController by lazy {
        AiAssistantController(
            chatClientProvider = { aiChatClientOverride ?: defaultAiChatClient },
            configStorage = aiConfigStorage,
            conversationStorage = aiConversationStorage,
            toolsRegistry = aiToolsRegistry,
            deps = aiToolDeps,
            scope = appScope,
        )
    }

    val exerciseAiAutofillService: ExerciseAiAutofillService by lazy {
        ExerciseAiAutofillService(
            clientProvider = { aiChatClientOverride ?: defaultAiChatClient },
            configStorage = aiConfigStorage,
        )
    }

    suspend fun loadStarterCatalog(includeSampleRoutines: Boolean = true) {
        val isSpanish = ForgeLocale.isSpanish(currentLanguage)
        val bundle = StarterCatalog.createStarterBundle(isSpanish = isSpanish)
        val catalog = exerciseCatalogRepository.getAll()
        var addedExercises: List<Exercise> = emptyList()
        var addedRoutines: List<RoutineWithExercises> = emptyList()
        database.withTransaction {
            val existingExercises = database.exerciseDao().getAll()
            val existingById = existingExercises.associateBy { it.id }
            val existingByNormName = mutableMapOf<String, com.forge.workout.data.local.ExerciseEntity>()
            existingExercises.forEach { entity ->
                ExerciseNameLocalizer.equivalentNormalizedNames(entity.name, catalog).forEach { eqNorm ->
                    existingByNormName.putIfAbsent(eqNorm, entity)
                }
            }

            val missingExercises = bundle.exercises.filter { starter ->
                starter.id !in existingById &&
                    ExerciseNameLocalizer.equivalentNormalizedNames(starter.name, catalog)
                        .none { it in existingByNormName }
            }
            if (missingExercises.isNotEmpty()) {
                database.exerciseDao().upsertAll(missingExercises.map { it.toEntity() })
                addedExercises = missingExercises
            }

            if (includeSampleRoutines) {
                val starterExIdToFinalId = bundle.exercises.associate { starter ->
                    val resolvedId = when {
                        starter.id in existingById -> starter.id
                        else -> ExerciseNameLocalizer.equivalentNormalizedNames(starter.name, catalog)
                            .firstNotNullOfOrNull { existingByNormName[it]?.id }
                            ?: starter.id
                    }
                    starter.id to resolvedId
                }

                val existingRoutines = database.routineDao().getAllRoutines()
                val existingRtIds = existingRoutines.mapTo(mutableSetOf()) { it.id }
                val existingRtNames = existingRoutines.mapTo(mutableSetOf()) {
                    UnitConverter.normalizeSearch(it.name)
                }
                val missingRoutines = bundle.routines.filter { rt ->
                    rt.id !in existingRtIds && UnitConverter.normalizeSearch(rt.name) !in existingRtNames
                }
                if (missingRoutines.isNotEmpty()) {
                    val missingRtIds = missingRoutines.mapTo(mutableSetOf()) { it.id }
                    val missingRx = bundle.routineExercises
                        .filter { it.routineId in missingRtIds }
                        .map { rx -> rx.copy(exerciseId = starterExIdToFinalId[rx.exerciseId] ?: rx.exerciseId) }
                    database.routineDao().upsertRoutines(missingRoutines.map { it.toEntity() })
                    if (missingRx.isNotEmpty()) {
                        database.routineDao().upsertRoutineExercises(missingRx.map { it.toEntity() })
                    }
                    addedRoutines = missingRoutines.mapNotNull { rt ->
                        database.routineDao().getWithExercises(rt.id)?.toDomain()
                    }
                }
            }
        }
        if (addedExercises.isNotEmpty()) {
            syncMutationHook.onExercisesUpserted(addedExercises)
        }
        if (addedRoutines.isNotEmpty()) {
            syncMutationHook.onRoutinesUpserted(addedRoutines)
        }
        settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
    }

    suspend fun localizeLibraryExercisesForLanguage(
        isSpanish: Boolean,
        force: Boolean = false,
    ): Int = exerciseLocaleSyncMutex.withLock {
        val targetCode = if (isSpanish) "es" else "en"
        if (!force && exerciseLocalePrefs.getString(KEY_LAST_LOCALIZED_EXERCISE_LANG, null) == targetCode) {
            return@withLock 0
        }

        val catalog = exerciseCatalogRepository.getAll()
        val all = exerciseRepository.getAll()
        val occupiedNames = all.mapTo(mutableSetOf()) { UnitConverter.normalizeSearch(it.name) }
        val now = System.currentTimeMillis()
        val toUpdate = mutableListOf<Exercise>()

        for (ex in all) {
            val localized = ExerciseNameLocalizer.localizeExercise(ex, isSpanish, catalog) ?: continue
            val oldNorm = UnitConverter.normalizeSearch(ex.name)
            val newNorm = UnitConverter.normalizeSearch(localized.name)
            if (newNorm != oldNorm && newNorm in occupiedNames) {
                // Keep existing custom/duplicate intact rather than colliding with another entry.
                if (localized.notes != ex.notes) {
                    toUpdate += ex.copy(notes = localized.notes, updatedAt = now)
                }
                continue
            }
            occupiedNames.remove(oldNorm)
            occupiedNames.add(newNorm)
            toUpdate += localized.copy(updatedAt = now)
        }

        if (toUpdate.isNotEmpty()) {
            exerciseRepository.upsertAll(toUpdate)
        }
        exerciseLocalePrefs.edit().putString(KEY_LAST_LOCALIZED_EXERCISE_LANG, targetCode).apply()
        toUpdate.size
    }

    suspend fun importCatalogTemplates(
        templates: List<ExerciseCatalogTemplate>,
        isSpanish: Boolean,
    ): List<Exercise> {
        if (templates.isEmpty()) return emptyList()
        val catalog = exerciseCatalogRepository.getAll()
        val existingByNormName = mutableMapOf<String, Exercise>()
        exerciseRepository.getAll().forEach { ex ->
            ExerciseNameLocalizer.equivalentNormalizedNames(ex.name, catalog).forEach { eqNorm ->
                existingByNormName.putIfAbsent(eqNorm, ex)
            }
        }
        val now = System.currentTimeMillis()
        val resolved = ArrayList<Exercise>(templates.size)
        val toInsert = ArrayList<Exercise>()
        val queuedNormNames = HashSet<String>()

        for (template in templates) {
            val normEs = UnitConverter.normalizeSearch(template.nameEs)
            val normEn = UnitConverter.normalizeSearch(template.nameEn)
            val existing = existingByNormName[normEs]
                ?: existingByNormName[normEn]
                ?: ExerciseNameLocalizer.equivalentNormalizedNames(template.nameEn, catalog)
                    .firstNotNullOfOrNull { existingByNormName[it] }
            if (existing != null) {
                resolved += existing
                continue
            }
            val targetNorm = if (isSpanish) normEs else normEn
            if (!queuedNormNames.add(targetNorm)) {
                toInsert.firstOrNull { UnitConverter.normalizeSearch(it.name) == targetNorm }?.let {
                    resolved += it
                }
                continue
            }
            val created = template.toExercise(isSpanish = isSpanish, now = now)
            toInsert += created
            resolved += created
        }

        if (toInsert.isNotEmpty()) {
            exerciseRepository.upsertAll(toInsert)
        }
        return resolved
    }

    private companion object {
        const val KEY_LAST_LOCALIZED_EXERCISE_LANG = "last_localized_exercise_lang"
    }
}
