package com.forge.workout.data.backup

import com.forge.workout.data.ai.LocalBackupSnapshotStore
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.ExerciseRepository
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MaintenanceOutcome(
    val backupCreatedKey: String? = null,
    val prunedBackupsCount: Int = 0,
    val orphanPhotosRemoved: Int = 0,
)

class MaintenanceScheduler(
    private val settingsRepo: SettingsRepository,
    private val backupManager: ForgeBackupGateway,
    private val backupSnapshots: LocalBackupSnapshotStore,
    private val exerciseRepo: ExerciseRepository,
    private val pruneOrphanImages: suspend (Set<String>) -> Int,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    @Volatile
    private var pausedForTest = false

    private val running = AtomicBoolean(false)

    private val _lastOutcome = MutableStateFlow<MaintenanceOutcome?>(null)
    val lastOutcome: StateFlow<MaintenanceOutcome?> = _lastOutcome.asStateFlow()

    fun setPausedForTest(paused: Boolean) {
        pausedForTest = paused
    }

    fun scheduleOnBoot() {
        if (pausedForTest) return
        scope.launch {
            runCatching { runIfNeeded() }
        }
    }

    suspend fun runBackupNow(): String {
        val payload = backupManager.exportJson()
        val entry = backupSnapshots.create(payload)
        settingsRepo.setLastAutoBackupAt(nowMs())
        val keepCopies = settingsRepo.getSettings().autoBackupKeepCopies.coerceAtLeast(1)
        val existing = backupSnapshots.list()
        if (existing.size > keepCopies) {
            existing.drop(keepCopies).forEach { old ->
                backupSnapshots.delete(old.key)
            }
        }
        return entry.key
    }

    suspend fun runIfNeeded(): MaintenanceOutcome {
        if (pausedForTest) return MaintenanceOutcome()
        if (!running.compareAndSet(false, true)) return MaintenanceOutcome()
        try {
            val now = nowMs()
            val settings = settingsRepo.getSettings()
            var createdKey: String? = null
            var prunedBackups = 0
            var orphanRemoved = 0

            if (settings.autoBackupEnabled) {
                val intervalMs = settings.autoBackupIntervalDays.coerceAtLeast(1) * DAY_MS
                val lastBackup = settingsRepo.getLastAutoBackupAt()
                if (lastBackup == null || now - lastBackup >= intervalMs) {
                    val payload = backupManager.exportJson()
                    val entry = backupSnapshots.create(payload)
                    settingsRepo.setLastAutoBackupAt(now)
                    createdKey = entry.key

                    val keepCopies = settings.autoBackupKeepCopies.coerceAtLeast(1)
                    val existing = backupSnapshots.list()
                    if (existing.size > keepCopies) {
                        existing.drop(keepCopies).forEach { old ->
                            if (backupSnapshots.delete(old.key)) {
                                prunedBackups += 1
                            }
                        }
                    }
                }
            }

            if (settings.gcAutoEnabled) {
                val gcIntervalMs = settings.gcIntervalDays.coerceAtLeast(1) * DAY_MS
                val lastGc = settingsRepo.getLastGcAt()
                if (lastGc == null || now - lastGc >= gcIntervalMs) {
                    val referenced = exerciseRepo.getAll()
                        .flatMap { it.imagePaths }
                        .toSet()
                    orphanRemoved = pruneOrphanImages(referenced)
                    settingsRepo.setLastGcAt(now)
                }
            }

            return MaintenanceOutcome(
                backupCreatedKey = createdKey,
                prunedBackupsCount = prunedBackups,
                orphanPhotosRemoved = orphanRemoved,
            ).also { _lastOutcome.value = it }
        } finally {
            running.set(false)
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
