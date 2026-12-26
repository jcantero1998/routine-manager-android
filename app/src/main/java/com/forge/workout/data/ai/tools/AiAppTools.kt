package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolParamSchema
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.timer.CountdownPhase
import com.forge.workout.domain.timer.StopwatchPhase
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val VALID_THEMES = listOf("light", "dark", "system")
private val VALID_UNITS = listOf("kg", "lb")
private val VALID_LANGS = listOf("es", "en")
private val NAVIGATION_TARGETS = listOf(
    "dashboard",
    "routines",
    "exercises",
    "history",
    "metrics",
    "timer",
    "settings",
)

fun appTools(deps: AiToolDeps): List<ToolDefinition> = listOf(
    toolStartStopwatch(deps),
    toolPauseStopwatch(deps),
    toolResetStopwatch(deps),
    toolStopwatchLap(deps),
    toolStartCountdown(deps),
    toolPauseCountdown(deps),
    toolResetCountdown(deps),
    toolUpdateSettings(deps),
    toolResetSettings(deps),
    toolLogBodyweight(deps),
    toolDeleteBodyweightEntry(deps),
    toolApplyTemplate(deps),
    toolCreateBackup(deps),
    toolRestoreBackup(deps),
    toolDeleteBackup(deps),
    toolNavigate(deps),
    toolClearAllData(deps),
)

// -- Stopwatch & Countdown ----------------------------------------------------

private fun toolStartStopwatch(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "start_stopwatch",
    description = "Inicia o reanuda el cronometro ascendente independiente.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val current = deps.timersController.uiState.value.stopwatch
        if (current.phase == StopwatchPhase.PAUSED) {
            deps.timersController.resumeStopwatch()
        } else if (current.phase == StopwatchPhase.IDLE) {
            deps.timersController.startStopwatch()
        }
        val next = deps.timersController.uiState.value.stopwatch
        okResult(
            buildJsonObject {
                put("state", next.phase.name.lowercase())
                put("elapsedSeconds", next.elapsedMs / 1000L)
            },
        )
    },
)

private fun toolPauseStopwatch(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "pause_stopwatch",
    description = "Pausa el cronometro ascendente.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        deps.timersController.pauseStopwatch()
        val next = deps.timersController.uiState.value.stopwatch
        okResult(
            buildJsonObject {
                put("state", next.phase.name.lowercase())
                put("elapsedSeconds", next.elapsedMs / 1000L)
            },
        )
    },
)

private fun toolResetStopwatch(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "reset_stopwatch",
    description = "Resetea el cronometro ascendente a cero.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        deps.timersController.resetStopwatch()
        okResult(buildJsonObject { put("reset", true) })
    },
)

private fun toolStopwatchLap(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "stopwatch_lap",
    description = "Registra una vuelta (lap) si el cronometro esta corriendo.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val current = deps.timersController.uiState.value.stopwatch
        if (current.phase != StopwatchPhase.RUNNING) {
            return@ToolDefinition errResult("Stopwatch is not running.")
        }
        deps.timersController.lapStopwatch()
        val next = deps.timersController.uiState.value.stopwatch
        okResult(buildJsonObject { put("lapCount", next.laps.size) })
    },
)

private fun toolStartCountdown(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "start_countdown",
    description = "Arranca el cronometro descendente (countdown) por una duracion opcional en segundos.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "duration_seconds" to ToolParamSchema.IntParam("Duracion total en segundos."),
        ),
    ),
    execute = { args ->
        val dur = args.int("duration_seconds")?.takeIf { it > 0 }?.coerceIn(1, 36_000)
        val cur = deps.timersController.uiState.value.countdown
        if (dur == null && cur.phase == CountdownPhase.PAUSED) {
            deps.timersController.resumeCountdown()
        } else {
            if (dur != null) {
                if (cur.phase != CountdownPhase.IDLE && cur.phase != CountdownPhase.FINISHED) {
                    deps.timersController.resetCountdown()
                }
                deps.timersController.setCountdownDuration(dur)
            }
            deps.timersController.startCountdown()
        }
        val next = deps.timersController.uiState.value.countdown
        okResult(
            buildJsonObject {
                put("state", next.phase.name.lowercase())
                put("durationSeconds", next.configuredSeconds)
                put("remainingSeconds", (next.remainingMs + 999L) / 1000L)
            },
        )
    },
)

private fun toolPauseCountdown(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "pause_countdown",
    description = "Pausa el cronometro descendente.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        deps.timersController.pauseCountdown()
        val next = deps.timersController.uiState.value.countdown
        okResult(
            buildJsonObject {
                put("state", next.phase.name.lowercase())
                put("remainingSeconds", (next.remainingMs + 999L) / 1000L)
            },
        )
    },
)

private fun toolResetCountdown(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "reset_countdown",
    description = "Resetea el cronometro descendente.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        deps.timersController.resetCountdown()
        val next = deps.timersController.uiState.value.countdown
        okResult(buildJsonObject { put("reset", true); put("durationSeconds", next.configuredSeconds) })
    },
)

// -- Settings -----------------------------------------------------------------

private fun toolUpdateSettings(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "update_settings",
    description = "Actualiza configuracion (tema, idioma, unidades, descansos). La API key nunca se modifica por aqui.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "theme" to ToolParamSchema.Str("Modo de tema.", VALID_THEMES),
            "weight_unit" to ToolParamSchema.Str("Unidad de peso (kg/lb).", VALID_UNITS),
            "lang" to ToolParamSchema.Str("Idioma de la app.", VALID_LANGS),
            "first_day_of_week" to ToolParamSchema.IntParam("0=domingo, 1=lunes."),
            "default_rest_seconds" to ToolParamSchema.IntParam("Descanso por defecto (10-600)."),
            "pre_warning_seconds" to ToolParamSchema.IntParam("Aviso previo (0-30)."),
            "auto_rest_timer" to ToolParamSchema.Bool("Descanso automatico al completar serie."),
            "haptics_enabled" to ToolParamSchema.Bool("Vibraciones activas."),
            "default_barbell_kg" to ToolParamSchema.Num("Peso barra por defecto kg."),
        ),
    ),
    execute = { args ->
        val updated = mutableListOf<String>()
        deps.settingsRepo.updateSettings { current ->
            var next = current
            when (args.str("theme")) {
                "light" -> { next = next.copy(themeMode = ThemeMode.LIGHT); updated += "theme" }
                "dark" -> { next = next.copy(themeMode = ThemeMode.DARK); updated += "theme" }
                "system" -> { next = next.copy(themeMode = ThemeMode.SYSTEM); updated += "theme" }
            }
            when (args.str("weight_unit")) {
                "kg" -> { next = next.copy(weightUnit = WeightUnit.KG); updated += "weightUnit" }
                "lb" -> { next = next.copy(weightUnit = WeightUnit.LB); updated += "weightUnit" }
            }
            when (args.str("lang")) {
                "es" -> { next = next.copy(language = AppLanguage.ES); updated += "lang" }
                "en" -> { next = next.copy(language = AppLanguage.EN); updated += "lang" }
            }
            args.int("first_day_of_week")?.let { fdow ->
                if (fdow == 0 || fdow == 1) {
                    next = next.copy(firstDayOfWeek = if (fdow == 0) 7 else 1)
                    updated += "firstDayOfWeek"
                }
            }
            args.int("default_rest_seconds")?.let { rest ->
                next = next.copy(defaultRestSeconds = rest.coerceIn(10, 600))
                updated += "defaultRestSeconds"
            }
            args.int("pre_warning_seconds")?.let { pre ->
                next = next.copy(preWarningSeconds = pre.coerceIn(0, 30))
                updated += "preWarningSeconds"
            }
            args.bool("auto_rest_timer")?.let {
                next = next.copy(autoRestTimer = it)
                updated += "autoRestTimer"
            }
            args.bool("haptics_enabled")?.let {
                next = next.copy(vibrationEnabled = it)
                updated += "hapticsEnabled"
            }
            args.dbl("default_barbell_kg")?.takeIf { it > 0.0 }?.let {
                next = next.copy(defaultBarbellKg = it)
                updated += "defaultBarbellKg"
            }
            next
        }
        if (updated.isEmpty()) {
            return@ToolDefinition errResult("Provide at least one valid field to update.")
        }
        okResult(buildJsonObject { put("updatedFields", JsonArray(updated.map { JsonPrimitive(it) })) })
    },
)

private fun toolResetSettings(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "reset_settings",
    description = "Restablece la configuracion a valores por defecto. Destructivo: requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("confirm" to ToolParamSchema.Bool("Debe ser true.")),
        required = listOf("confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "reset_settings")?.let { return@ToolDefinition it }
        deps.settingsRepo.replaceSettings(AppSettings())
        okResult(buildJsonObject { put("reset", true) })
    },
)

// -- Bodyweight ---------------------------------------------------------------

private fun toolLogBodyweight(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "log_bodyweight",
    description = "Registra un pesaje corporal en kg.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "weight_kg" to ToolParamSchema.Num("Peso en kg."),
            "taken_at_iso" to ToolParamSchema.Str("Fecha ISO 8601 (opcional)."),
        ),
        required = listOf("weight_kg"),
    ),
    execute = { args ->
        val weight = args.dbl("weight_kg")
        if (weight == null || !weight.isFinite() || weight !in 0.1..500.0) {
            return@ToolDefinition errResult("weight_kg must be between 0.1 and 500.0.")
        }
        val takenAt = args.str("taken_at_iso")?.let { raw ->
            runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
        } ?: System.currentTimeMillis()
        val entry = BodyweightEntry(
            id = UUID.randomUUID().toString(),
            takenAt = takenAt,
            weightKg = weight,
            createdAt = takenAt,
            updatedAt = takenAt,
        )
        deps.metricsRepo.upsertBodyweight(entry)
        okResult(
            buildJsonObject {
                put("id", entry.id)
                put("weightKg", entry.weightKg)
                put("takenAt", Instant.ofEpochMilli(entry.takenAt).toString())
            },
        )
    },
)

private fun toolDeleteBodyweightEntry(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "delete_bodyweight_entry",
    description = "Borra una entrada de peso corporal por id. Destructivo: requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "entry_id" to ToolParamSchema.Str(),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("entry_id", "confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "delete_bodyweight_entry")?.let { return@ToolDefinition it }
        val id = args.str("entry_id")?.trim().orEmpty()
        val exists = deps.metricsRepo.observeBodyweight().first().any { it.id == id }
        if (!exists) return@ToolDefinition errResult("Bodyweight entry not found.")
        deps.metricsRepo.deleteBodyweight(id)
        okResult(buildJsonObject { put("deletedId", id) })
    },
)

// -- Templates ----------------------------------------------------------------

private fun toolApplyTemplate(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "apply_template",
    description = "Aplica una plantilla de rutinas por su id (usa list_templates primero).",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("template_id" to ToolParamSchema.Str("Id de la plantilla.")),
        required = listOf("template_id"),
    ),
    execute = { args ->
        val id = args.str("template_id")?.trim().orEmpty()
        val program = RoutineTemplates.ALL_PROGRAMS.firstOrNull { it.id == id }
            ?: return@ToolDefinition errResult("Template \"$id\" not found. Use list_templates.")
        val createdIds = RoutineTemplates.applyProgram(
            program = program,
            exerciseRepo = deps.exerciseRepo,
            routineRepo = deps.routineRepo,
        )
        okResult(
            buildJsonObject {
                put("templateId", program.id)
                put("templateName", program.name)
                put("createdRoutineCount", createdIds.size)
                put("createdRoutineNames", JsonArray(program.routines.map { JsonPrimitive(it.name) }))
            },
        )
    },
)

// -- Backups ------------------------------------------------------------------

private fun toolCreateBackup(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "create_backup",
    description = "Crea una copia de seguridad local instantanea.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val jsonText = deps.backupManager.exportJson()
        val entry = deps.backupSnapshots.create(jsonText)
        okResult(
            buildJsonObject {
                put("key", entry.key)
                put("createdAt", Instant.ofEpochMilli(entry.createdAt).toString())
            },
        )
    },
)

private fun toolRestoreBackup(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "restore_backup",
    description = "Restaura la app desde una copia de seguridad local sobrescribiendo datos actuales. Requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "key" to ToolParamSchema.Str("Clave de la copia (usa list_backups)."),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("key", "confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "restore_backup")?.let { return@ToolDefinition it }
        val key = args.str("key")?.trim().orEmpty()
        if (key.isEmpty()) return@ToolDefinition errResult("key is required.")
        val raw = deps.backupSnapshots.read(key)
            ?: return@ToolDefinition errResult("Backup \"$key\" not found.")
        val payload = deps.backupManager.parseBackup(raw).getOrElse {
            return@ToolDefinition errResult("Backup \"$key\" is invalid.")
        }
        val res = deps.backupManager.restoreBackup(payload, ImportMode.REPLACE_ALL)
        okResult(
            buildJsonObject {
                put("restoredKey", key)
                put("exercisesAdded", res.exercisesAdded)
                put("routinesAdded", res.routinesAdded)
                put("sessionsAdded", res.sessionsAdded)
            },
        )
    },
)

private fun toolDeleteBackup(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "delete_backup",
    description = "Elimina una copia de seguridad local por key. Requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "key" to ToolParamSchema.Str(),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("key", "confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "delete_backup")?.let { return@ToolDefinition it }
        val key = args.str("key")?.trim().orEmpty()
        if (key.isEmpty()) return@ToolDefinition errResult("key is required.")
        deps.backupSnapshots.delete(key)
        okResult(buildJsonObject { put("deletedKey", key) })
    },
)

// -- Navigation & Clear All ---------------------------------------------------

private fun toolNavigate(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "navigate",
    description = "Navega a otra seccion de la app cuando el usuario lo pide explicitamente.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("target" to ToolParamSchema.Str("Destino.", NAVIGATION_TARGETS)),
        required = listOf("target"),
    ),
    execute = { args ->
        val target = args.str("target")
        if (target == null || target !in NAVIGATION_TARGETS) {
            return@ToolDefinition errResult("target must be one of: ${NAVIGATION_TARGETS.joinToString(", ")}.")
        }
        deps.onNavigate(target)
        okResult(buildJsonObject { put("navigatedTo", "/$target") })
    },
)

private fun toolClearAllData(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "clear_all_data",
    description = "Borra TODOS los datos locales de la app (rutinas, ejercicios, sesiones, ajustes, chats). Ultra destructivo: pide doble confirmacion antes de pasar confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("confirm" to ToolParamSchema.Bool("Debe ser true.")),
        required = listOf("confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "clear_all_data")?.let { return@ToolDefinition it }
        deps.resetAllLocalData()
        deps.onClearConversations()
        deps.onNavigate("dashboard")
        okResult(buildJsonObject { put("cleared", true) })
    },
)
