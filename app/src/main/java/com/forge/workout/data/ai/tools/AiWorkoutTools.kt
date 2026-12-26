package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolParamSchema
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun workoutTools(deps: AiToolDeps): List<ToolDefinition> = listOf(
    toolStartWorkout(deps),
    toolFinishWorkout(deps),
    toolDiscardWorkout(deps),
    toolAddExerciseToWorkout(deps),
    toolLogSet(deps),
    toolStartRest(deps),
    toolPauseRest(deps),
    toolResumeRest(deps),
    toolSkipRest(deps),
    toolUpdateSessionNotes(deps),
    toolDeleteSession(deps),
)

private fun toolStartWorkout(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "start_workout",
    description = "Inicia un entrenamiento desde una rutina opcional o sesion vacia.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str("Nombre de la rutina (opcional)."),
        ),
    ),
    execute = { args ->
        if (deps.workoutRepo.getActiveSession() != null) {
            return@ToolDefinition errResult("There is already an active workout. Finish or discard it first.")
        }
        val hasHint = args.hasKey("routine_id") || args.hasKey("routine_name")
        val started = if (hasHint) {
            val rwe = resolveRoutine(args, deps.routineRepo)
                ?: return@ToolDefinition errResult("Routine not found.")
            deps.workoutEngine.startFromRoutine(rwe.routine.id)
        } else {
            deps.workoutEngine.startFreeWorkout()
        }
        if (started == null) {
            return@ToolDefinition errResult("Could not start workout.")
        }
        deps.onNavigate("workout_active")
        okResult(
            buildJsonObject {
                put("sessionId", started.session.id)
                if (started.session.routineId != null) put("routineId", started.session.routineId) else put("routineId", JsonNull)
                put("entryCount", started.entries.size)
            },
        )
    },
)

private fun toolFinishWorkout(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "finish_workout",
    description = "Finaliza el entrenamiento en curso y lo guarda en el historial.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        val active = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition errResult("No active workout to finish.")
        deps.restTimerController.skip()
        val finalized = deps.workoutEngine.finishWorkout(active.session.id)
            ?: return@ToolDefinition errResult("Could not finish workout.")
        val durMin = ((finalized.session.netDurationMs()) / 60_000L).toInt().coerceAtLeast(0)
        okResult(
            buildJsonObject {
                put("sessionId", finalized.session.id)
                put("durationMinutes", durMin)
                put("entryCount", finalized.entries.size)
                put("completedSets", finalized.totalCompletedSets)
            },
        )
    },
)

private fun toolDiscardWorkout(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "discard_workout",
    description = "Descarta el entrenamiento en curso sin guardarlo. Requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("confirm" to ToolParamSchema.Bool("Debe ser true.")),
        required = listOf("confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "discard_workout")?.let { return@ToolDefinition it }
        val active = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition errResult("No active workout to discard.")
        deps.restTimerController.skip()
        deps.workoutEngine.discardWorkout(active.session.id)
        okResult(buildJsonObject { put("discarded", true) })
    },
)

private fun toolAddExerciseToWorkout(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "add_exercise_to_workout",
    description = "Añade un ejercicio al entrenamiento en curso.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "exercise_id" to ToolParamSchema.Str(),
            "exercise_name" to ToolParamSchema.Str(),
        ),
    ),
    execute = { args ->
        val active = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition errResult("No active workout. Start one first with start_workout.")
        val ex = resolveExercise(args, deps.exerciseRepo)
            ?: return@ToolDefinition errResult("Exercise not found.")
        val pos = deps.workoutEngine.addExerciseToSession(active.session.id, ex.id)
            ?: return@ToolDefinition errResult("Could not add exercise.")
        okResult(
            buildJsonObject {
                put("added", true)
                put("exerciseId", ex.id)
                put("exerciseName", ex.name)
                put("entryIndex", pos)
            },
        )
    },
)

private fun toolLogSet(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "log_set",
    description = "Añade un set a un ejercicio del entrenamiento activo (añadiendo el ejercicio si falta) y opcionalmente lo completa.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "exercise_name" to ToolParamSchema.Str("Nombre del ejercicio."),
            "exercise_id" to ToolParamSchema.Str("Id alternativo."),
            "weight_kg" to ToolParamSchema.Num("Peso en kg."),
            "reps" to ToolParamSchema.IntParam("Repeticiones."),
            "time_seconds" to ToolParamSchema.IntParam("Tiempo en segundos."),
            "distance_meters" to ToolParamSchema.Num("Distancia en metros."),
            "rpe" to ToolParamSchema.Num("RPE 1-10."),
            "rir" to ToolParamSchema.IntParam("RIR 0-10."),
            "kind" to ToolParamSchema.Str("Tipo de set.", WIRE_SET_KINDS),
            "side" to ToolParamSchema.Str("Lado unilateral.", WIRE_SIDES),
            "complete" to ToolParamSchema.Bool("Si true marca la serie completada."),
        ),
    ),
    execute = { args ->
        var session = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition errResult("No active workout. Start one first with start_workout.")
        val ex = resolveExercise(args, deps.exerciseRepo)
            ?: return@ToolDefinition errResult("Exercise not found.")
        var entryIndex = session.entries.indexOfFirst { it.entry.exerciseId == ex.id }
        if (entryIndex == -1) {
            entryIndex = deps.workoutEngine.addExerciseToSession(session.session.id, ex.id)
                ?: return@ToolDefinition errResult("Failed to add exercise to workout.")
            session = deps.workoutRepo.getActiveSession()
                ?: return@ToolDefinition errResult("Failed to reload workout.")
        }
        val entryBundle = session.entries.getOrNull(entryIndex)
            ?: return@ToolDefinition errResult("Could not locate exercise entry.")
        val newSet = deps.workoutEngine.addSet(entryBundle.entry.id)
            ?: return@ToolDefinition errResult("Could not add set.")

        val updated = newSet.copy(
            weightKg = if (args.hasKey("weight_kg")) {
                val w = args.dbl("weight_kg")
                if (w != null && (!w.isFinite() || w < -500.0 || w > 5_000.0)) {
                    return@ToolDefinition errResult("weight_kg must be a finite number between -500 and 5000.")
                }
                w
            } else newSet.weightKg,
            reps = if (args.hasKey("reps")) {
                val r = args.int("reps")
                if (r != null && r !in 0..10_000) {
                    return@ToolDefinition errResult("reps must be between 0 and 10000.")
                }
                r
            } else newSet.reps,
            timeSeconds = if (args.hasKey("time_seconds")) {
                val t = args.int("time_seconds")
                if (t != null && t !in 0..86_400) {
                    return@ToolDefinition errResult("time_seconds must be between 0 and 86400.")
                }
                t
            } else newSet.timeSeconds,
            distanceMeters = if (args.hasKey("distance_meters")) {
                val d = args.dbl("distance_meters")
                if (d != null && (!d.isFinite() || d < 0.0 || d > 1_000_000.0)) {
                    return@ToolDefinition errResult("distance_meters must be between 0 and 1000000.")
                }
                d
            } else newSet.distanceMeters,
            rpe = if (args.hasKey("rpe")) {
                val rpe = args.dbl("rpe")
                if (rpe != null && (!rpe.isFinite() || rpe !in 1.0..10.0)) {
                    return@ToolDefinition errResult("rpe must be between 1.0 and 10.0.")
                }
                rpe
            } else newSet.rpe,
            rir = if (args.hasKey("rir")) {
                val rir = args.int("rir")
                if (rir != null && rir !in 0..10) {
                    return@ToolDefinition errResult("rir must be between 0 and 10.")
                }
                rir
            } else newSet.rir,
            setType = parseSetType(args.str("kind")) ?: newSet.setType,
            side = parseSide(args.str("side")) ?: newSet.side,
        )
        deps.workoutEngine.updateSet(updated)
        val shouldComplete = args.bool("complete") == true
        if (shouldComplete) {
            deps.workoutEngine.toggleSetCompletion(
                sessionId = session.session.id,
                entryId = entryBundle.entry.id,
                setId = updated.id,
                forceCompleteOnly = true,
            )
        }
        val setIndex = entryBundle.sets.size
        okResult(
            buildJsonObject {
                put("exerciseName", ex.name)
                put("entryIndex", entryIndex)
                put("setIndex", setIndex)
                put("completed", shouldComplete)
            },
        )
    },
)

private fun toolStartRest(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "start_rest",
    description = "Inicia el descanso entre sets dentro del entrenamiento activo.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("duration_seconds" to ToolParamSchema.IntParam("Duracion en segundos.")),
    ),
    execute = { args ->
        val active = deps.workoutRepo.getActiveSession()
            ?: return@ToolDefinition errResult("No active workout.")
        val settings = deps.settingsRepo.getSettings()
        val duration = args.int("duration_seconds")?.takeIf { it > 0 }?.coerceIn(1, 36_000)
            ?: settings.defaultRestSeconds.coerceIn(1, 36_000)
        deps.restTimerController.start(
            durationSeconds = duration,
            exerciseName = active.entries.firstOrNull()?.entry?.exerciseNameSnapshot.orEmpty(),
            setLabel = "",
        )
        okResult(buildJsonObject { put("durationSeconds", duration) })
    },
)

private fun toolPauseRest(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "pause_rest",
    description = "Pausa el descanso entre sets en curso.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        if (!deps.settingsRepo.getRestTimerState().isActive) {
            return@ToolDefinition errResult("No active rest timer.")
        }
        deps.restTimerController.pause()
        okResult(buildJsonObject { put("paused", true) })
    },
)

private fun toolResumeRest(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "resume_rest",
    description = "Reanuda un descanso pausado.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        if (!deps.settingsRepo.getRestTimerState().isActive) {
            return@ToolDefinition errResult("No active rest timer.")
        }
        deps.restTimerController.resume()
        okResult(buildJsonObject { put("resumed", true) })
    },
)

private fun toolSkipRest(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "skip_rest",
    description = "Cancela el descanso entre sets en curso.",
    parameters = ToolParamSchema.Obj(),
    execute = {
        if (!deps.settingsRepo.getRestTimerState().isActive) {
            return@ToolDefinition errResult("No active rest timer.")
        }
        deps.restTimerController.skip()
        okResult(buildJsonObject { put("skipped", true) })
    },
)

private fun toolUpdateSessionNotes(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "update_session_notes",
    description = "Actualiza las notas de una sesion por id.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "session_id" to ToolParamSchema.Str("Id de la sesion."),
            "notes" to ToolParamSchema.Str("Nuevo texto de notas."),
        ),
        required = listOf("session_id", "notes"),
    ),
    execute = { args ->
        val id = args.str("session_id")?.trim().orEmpty()
        val notes = args.str("notes").orEmpty()
        if (deps.workoutRepo.getSessionById(id) == null) {
            return@ToolDefinition errResult("Session not found.")
        }
        deps.workoutEngine.updateSessionNotes(id, notes)
        okResult(buildJsonObject { put("id", id); put("notesLength", notes.length) })
    },
)

private fun toolDeleteSession(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "delete_session",
    description = "Borra una sesion historica del registro. Destructivo: requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "session_id" to ToolParamSchema.Str(),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("session_id", "confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "delete_session")?.let { return@ToolDefinition it }
        val id = args.str("session_id")?.trim().orEmpty()
        if (deps.workoutRepo.getSessionById(id) == null) {
            return@ToolDefinition errResult("Session not found.")
        }
        deps.workoutRepo.deleteSession(id)
        okResult(buildJsonObject { put("deletedId", id) })
    },
)
