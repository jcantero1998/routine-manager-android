package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolParamSchema
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.util.UnitConverter
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun readTools(deps: AiToolDeps): List<ToolDefinition> = listOf(
    toolListRoutines(deps),
    toolGetRoutine(deps),
    toolListExercises(deps),
    toolFindExerciseByName(deps),
    toolGetRecentSessions(deps),
    toolGetExerciseHistory(deps),
    toolGetActiveWorkout(deps),
    toolGetTimersState(deps),
    toolGetSettings(deps),
    toolGetBodyweightHistory(deps),
    toolListTemplates(),
    toolListBackups(deps),
    toolEstimate1Rm(),
)

private fun toolListRoutines(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "list_routines",
    description = "Lista las rutinas del usuario con id, nombre, dias programados (0=domingo, 6=sabado) y numero de ejercicios.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "include_archived" to ToolParamSchema.Bool("Si es true incluye rutinas archivadas. Por defecto false."),
        ),
    ),
    execute = { args ->
        val includeArchived = args.bool("include_archived") == true
        val all = deps.routineRepo.getAllWithExercises()
            .filter { includeArchived || !it.routine.isArchived }
            .sortedBy { it.routine.sortOrder }
        val limited = all.take(MAX_LIST_ITEMS)
        okResult(
            buildJsonObject {
                put("count", limited.size)
                put("total", all.size)
                put(
                    "routines",
                    buildJsonArray {
                        limited.forEach { rwe ->
                            add(
                                buildJsonObject {
                                    put("id", rwe.routine.id)
                                    put("name", rwe.routine.name)
                                    put(
                                        "scheduledDays",
                                        buildJsonArray {
                                            rwe.routine.scheduledDays.forEach { d -> add(JsonPrimitive(isoDayToPwa(d))) }
                                        },
                                    )
                                    put("exerciseCount", rwe.items.size)
                                    put("archived", rwe.routine.isArchived)
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolGetRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_routine",
    description = "Devuelve los detalles completos de una rutina y sus ejercicios en orden.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str("Id de la rutina."),
            "routine_name" to ToolParamSchema.Str("Nombre de la rutina (alternativo)."),
        ),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found. Use list_routines first.")
        okResult(
            buildJsonObject {
                put("id", rwe.routine.id)
                put("name", rwe.routine.name)
                put(
                    "scheduledDays",
                    buildJsonArray {
                        rwe.routine.scheduledDays.forEach { d -> add(JsonPrimitive(isoDayToPwa(d))) }
                    },
                )
                put("archived", rwe.routine.isArchived)
                put(
                    "exercises",
                    buildJsonArray {
                        rwe.items.sortedBy { it.prescription.position }.forEachIndexed { idx, detail ->
                            add(
                                buildJsonObject {
                                    put("position", idx)
                                    put("id", detail.exercise.id)
                                    put("name", detail.exercise.name)
                                    put("kind", detail.exercise.kind.toWire())
                                    put("archived", detail.exercise.isArchived)
                                    put("targetSets", detail.prescription.targetSets)
                                    detail.prescription.targetReps?.let { put("targetReps", it) }
                                    detail.prescription.targetWeightKg?.let { put("targetWeightKg", it) }
                                    detail.prescription.restSeconds?.let { put("restSeconds", it) }
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolListExercises(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "list_exercises",
    description = "Lista los ejercicios del catalogo con filtros opcionales por grupo muscular, equipamiento o texto.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "muscle_group" to ToolParamSchema.Str("Grupo muscular a filtrar.", WIRE_MUSCLE_GROUPS),
            "equipment" to ToolParamSchema.Str("Equipamiento a filtrar.", WIRE_EQUIPMENT),
            "search" to ToolParamSchema.Str("Texto a buscar en el nombre."),
            "include_archived" to ToolParamSchema.Bool("Si es true incluye archivados."),
        ),
    ),
    execute = { args ->
        val includeArchived = args.bool("include_archived") == true
        val muscle = parseMuscleGroup(args.str("muscle_group"))
        val equip = parseEquipment(args.str("equipment"))
        val searchNorm = UnitConverter.normalizeSearch(args.str("search").orEmpty())
        val base = deps.exerciseRepo.getAll().filter { includeArchived || !it.isArchived }
        val filtered = base.filter { ex ->
            (muscle == null || muscle in ex.muscleGroups) &&
                (equip == null || equip in ex.equipment) &&
                (searchNorm.isEmpty() || UnitConverter.normalizeSearch(ex.name).contains(searchNorm))
        }
        val limited = filtered.take(MAX_LIST_ITEMS)
        okResult(
            buildJsonObject {
                put("count", limited.size)
                put("total", filtered.size)
                put(
                    "exercises",
                    buildJsonArray {
                        limited.forEach { ex ->
                            add(
                                buildJsonObject {
                                    put("id", ex.id)
                                    put("name", ex.name)
                                    put("kind", ex.kind.toWire())
                                    put("muscleGroups", buildJsonArray { ex.muscleGroups.forEach { add(JsonPrimitive(it.toWire())) } })
                                    put("equipment", buildJsonArray { ex.equipment.forEach { add(JsonPrimitive(it.toWire())) } })
                                    ex.defaultSets?.let { put("targetSets", it) }
                                    ex.defaultReps?.let { put("targetReps", it) }
                                    ex.defaultWeightKg?.let { put("targetWeightKg", it) }
                                    put("archived", ex.isArchived)
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolFindExerciseByName(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "find_exercise_by_name",
    description = "Busca un ejercicio por nombre y devuelve sus datos completos y objetivos.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("name" to ToolParamSchema.Str("Nombre del ejercicio a buscar.")),
        required = listOf("name"),
    ),
    execute = { args ->
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return@ToolDefinition errResult("name is required.")
        val ex = findExerciseByName(name, deps.exerciseRepo.getAll())
            ?: return@ToolDefinition errResult("Exercise \"$name\" not found.")
        okResult(
            buildJsonObject {
                put("id", ex.id)
                put("name", ex.name)
                put("kind", ex.kind.toWire())
                put("muscleGroups", buildJsonArray { ex.muscleGroups.forEach { add(JsonPrimitive(it.toWire())) } })
                put("equipment", buildJsonArray { ex.equipment.forEach { add(JsonPrimitive(it.toWire())) } })
                put("unilateral", ex.unilateral)
                ex.defaultSets?.let { put("targetSets", it) }
                ex.defaultReps?.let { put("targetReps", it) }
                ex.defaultWeightKg?.let { put("targetWeightKg", it) }
                ex.defaultTimeSeconds?.let { put("targetTimeSeconds", it) }
                ex.defaultDistanceMeters?.let { put("targetDistanceMeters", it) }
                ex.defaultRestSeconds?.let { put("restSeconds", it) }
                ex.defaultRir?.let { put("targetRir", it) }
                put("weightCountMode", ex.weightCountMode.name.lowercase())
                put("weightIncludesBar", ex.weightIncludesBar)
                ex.customBarWeightKg?.let { put("barWeightKg", it) }
                put("notes", ex.notes)
                put("archived", ex.isArchived)
            },
        )
    },
)

private fun toolGetRecentSessions(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_recent_sessions",
    description = "Devuelve las sesiones de entrenamiento recientes con rutina, fecha, duracion, ejercicios y series completadas.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("limit" to ToolParamSchema.IntParam("Maximo de sesiones a devolver (1-20). Por defecto 5.")),
    ),
    execute = { args ->
        val limit = (args.int("limit") ?: 5).coerceIn(1, 20)
        val sessions = deps.workoutRepo.getCompletedSessions().sortedByDescending { it.session.startedAt }.take(limit)
        okResult(
            buildJsonObject {
                put("count", sessions.size)
                put(
                    "sessions",
                    buildJsonArray {
                        sessions.forEach { details ->
                            val s = details.session
                            val durationMin = s.endedAt?.let {
                                ((it - s.startedAt) / 60_000L).toInt().coerceAtLeast(0)
                            }
                            add(
                                buildJsonObject {
                                    put("id", s.id)
                                    put("startedAt", Instant.ofEpochMilli(s.startedAt).toString())
                                    if (s.routineNameSnapshot.isNotBlank()) put("routineName", s.routineNameSnapshot)
                                    if (durationMin != null) put("durationMinutes", durationMin)
                                    put(
                                        "exercises",
                                        buildJsonArray {
                                            details.entries.forEach { add(JsonPrimitive(it.entry.exerciseNameSnapshot)) }
                                        },
                                    )
                                    put("completedSets", details.totalCompletedSets)
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolGetExerciseHistory(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_exercise_history",
    description = "Devuelve los ultimos sets registrados de un ejercicio en sesiones recientes.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "exercise_name" to ToolParamSchema.Str("Nombre del ejercicio."),
            "limit" to ToolParamSchema.IntParam("Numero maximo de sets (1-30). Por defecto 15."),
        ),
        required = listOf("exercise_name"),
    ),
    execute = { args ->
        val name = args.str("exercise_name")?.trim().orEmpty()
        if (name.isEmpty()) return@ToolDefinition errResult("exercise_name is required.")
        val exercise = findExerciseByName(name, deps.exerciseRepo.getAll())
            ?: return@ToolDefinition errResult("Exercise \"$name\" not found.")
        val limit = (args.int("limit") ?: 15).coerceIn(1, 30)
        val sorted = deps.workoutRepo.getCompletedSessions().sortedByDescending { it.session.startedAt }
        val collected = buildJsonArray {
            var count = 0
            outer@ for (details in sorted) {
                for (entry in details.entries) {
                    if (entry.entry.exerciseId != exercise.id) continue
                    for (set in entry.sets) {
                        val comp = set.completedAt ?: continue
                        add(
                            buildJsonObject {
                                put("sessionId", details.session.id)
                                put("when", Instant.ofEpochMilli(comp).toString())
                                set.weightKg?.let { put("weightKg", it) }
                                set.reps?.let { put("reps", it) }
                                set.timeSeconds?.let { put("timeSeconds", it) }
                                set.distanceMeters?.let { put("distanceMeters", it) }
                                set.rpe?.let { put("rpe", it) }
                                set.rir?.let { put("rir", it) }
                                put("kind", set.setType.toWire())
                            },
                        )
                        count += 1
                        if (count >= limit) break@outer
                    }
                }
            }
        }
        okResult(
            buildJsonObject {
                put("exerciseName", exercise.name)
                put("exerciseKind", exercise.kind.toWire())
                put("count", collected.size)
                put("sets", collected)
            },
        )
    },
)

private fun toolGetActiveWorkout(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_active_workout",
    description = "Devuelve el estado del entrenamiento en curso si lo hay, o active=false si no hay sesion activa.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val active = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition okResult(buildJsonObject { put("active", false) })
        val rest = deps.settingsRepo.getRestTimerState()
        okResult(
            buildJsonObject {
                put("active", true)
                put("sessionId", active.session.id)
                if (active.session.routineNameSnapshot.isNotBlank()) {
                    put("routineName", active.session.routineNameSnapshot)
                }
                put("startedAt", Instant.ofEpochMilli(active.session.startedAt).toString())
                put(
                    "entries",
                    buildJsonArray {
                        active.entries.forEachIndexed { idx, bundle ->
                            add(
                                buildJsonObject {
                                    put("index", idx)
                                    put("exerciseId", bundle.entry.exerciseId)
                                    put("exerciseName", bundle.entry.exerciseNameSnapshot)
                                    put("completedSets", bundle.sets.count { it.isCompleted })
                                    put("totalSets", bundle.sets.size)
                                },
                            )
                        }
                    },
                )
                if (rest.isActive) {
                    put(
                        "rest",
                        buildJsonObject {
                            put("startedAt", Instant.ofEpochMilli(rest.startedAtEpochMs).toString())
                            put("targetEndsAt", Instant.ofEpochMilli(rest.targetEndsAtEpochMs).toString())
                            put("paused", rest.isPaused)
                        },
                    )
                } else {
                    put("rest", JsonNull)
                }
            },
        )
    },
)

private fun toolGetTimersState(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_timers_state",
    description = "Devuelve el estado actual de los cronometros independientes (stopwatch y countdown).",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val st = deps.timersController.uiState.value
        okResult(
            buildJsonObject {
                put(
                    "stopwatch",
                    buildJsonObject {
                        put("state", st.stopwatch.phase.name.lowercase())
                        put("elapsedSeconds", st.stopwatch.elapsedMs / 1000L)
                        put("lapCount", st.stopwatch.laps.size)
                    },
                )
                put(
                    "countdown",
                    buildJsonObject {
                        put("state", st.countdown.phase.name.lowercase())
                        put("durationSeconds", st.countdown.configuredSeconds)
                        put("remainingSeconds", (st.countdown.remainingMs + 999L) / 1000L)
                    },
                )
            },
        )
    },
)

private fun toolGetSettings(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_settings",
    description = "Devuelve la configuracion actual del usuario (tema, idioma, unidades, descansos). NO incluye ninguna clave API.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val s = deps.settingsRepo.getSettings()
        okResult(
            buildJsonObject {
                put("theme", s.themeMode.name.lowercase())
                put("lang", when (s.language) {
                    AppLanguage.EN -> "en"
                    AppLanguage.ES -> "es"
                    AppLanguage.SYSTEM -> "system"
                })
                put("weightUnit", s.weightUnit.symbol)
                put("firstDayOfWeek", if (s.firstDayOfWeek == 7) "sunday" else "monday")
                put("defaultRestSeconds", s.defaultRestSeconds)
                put("autoRestTimer", s.autoRestTimer)
                put("preWarningSeconds", s.preWarningSeconds)
                put("defaultBarbellKg", s.defaultBarbellKg)
                put("availablePlatesKg", JsonArray(s.availablePlatesKg.map { JsonPrimitive(it) }))
                put("timerPresetsSeconds", JsonArray(s.timerPresetsSeconds.map { JsonPrimitive(it) }))
                put("hapticsEnabled", s.vibrationEnabled)
            },
        )
    },
)

private fun toolGetBodyweightHistory(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "get_bodyweight_history",
    description = "Devuelve el historial de pesajes corporales del usuario (mas reciente primero).",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("limit" to ToolParamSchema.IntParam("Maximo de entradas (1-50). Por defecto 10.")),
    ),
    execute = { args ->
        val limit = (args.int("limit") ?: 10).coerceIn(1, 50)
        val list = deps.metricsRepo.observeBodyweight().first().sortedByDescending { it.takenAt }.take(limit)
        okResult(
            buildJsonObject {
                put("count", list.size)
                put(
                    "entries",
                    buildJsonArray {
                        list.forEach { entry ->
                            add(
                                buildJsonObject {
                                    put("id", entry.id)
                                    put("weightKg", entry.weightKg)
                                    put("takenAt", Instant.ofEpochMilli(entry.takenAt).toString())
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolListTemplates(): ToolDefinition = ToolDefinition(
    name = "list_templates",
    description = "Lista las plantillas de rutinas predefinidas que se pueden aplicar con apply_template.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val list = RoutineTemplates.ALL_PROGRAMS
        okResult(
            buildJsonObject {
                put("count", list.size)
                put(
                    "templates",
                    buildJsonArray {
                        list.forEach { t ->
                            add(
                                buildJsonObject {
                                    put("id", t.id)
                                    put("name", t.name)
                                    put("description", t.description)
                                    put("routineCount", t.routines.size)
                                    put("exerciseCount", t.routines.sumOf { it.exercises.size })
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolListBackups(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "list_backups",
    description = "Lista las copias de seguridad locales disponibles con su clave y fecha.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val list = deps.backupSnapshots.list()
        okResult(
            buildJsonObject {
                put("count", list.size)
                put(
                    "backups",
                    buildJsonArray {
                        list.forEach { b ->
                            add(
                                buildJsonObject {
                                    put("key", b.key)
                                    put("createdAt", Instant.ofEpochMilli(b.createdAt).toString())
                                },
                            )
                        }
                    },
                )
            },
        )
    },
)

private fun toolEstimate1Rm(): ToolDefinition = ToolDefinition(
    name = "estimate_1rm",
    description = "Calcula el 1RM estimado usando las formulas Epley y Brzycki a partir de peso y repeticiones.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "weight_kg" to ToolParamSchema.Num("Peso levantado en kg."),
            "reps" to ToolParamSchema.IntParam("Repeticiones completadas (1-30)."),
        ),
        required = listOf("weight_kg", "reps"),
    ),
    execute = { args ->
        val weight = args.dbl("weight_kg")
        val reps = args.int("reps")
        if (weight == null || weight <= 0.0) {
            return@ToolDefinition errResult("weight_kg must be a positive number.")
        }
        if (reps == null || reps !in 1..30) {
            return@ToolDefinition errResult("reps must be an integer between 1 and 30.")
        }
        val epley = weight * (1.0 + reps / 30.0)
        val brzycki = if (37 - reps > 0) (weight * 36.0) / (37 - reps) else null
        val average = if (brzycki != null) (epley + brzycki) / 2.0 else epley
        okResult(
            buildJsonObject {
                put("inputWeightKg", weight)
                put("inputReps", reps)
                put("epleyKg", round1(epley))
                if (brzycki != null) put("brzyckiKg", round1(brzycki)) else put("brzyckiKg", JsonNull)
                put("averageKg", round1(average))
                put(
                    "note",
                    if (reps > 10) {
                        "Las formulas son menos fiables con mas de 10 reps; toma el resultado como orientativo."
                    } else {
                        "Estimacion fiable dentro del rango 1-10 reps."
                    },
                )
            },
        )
    },
)
