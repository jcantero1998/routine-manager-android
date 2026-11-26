package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolParamSchema
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import java.util.UUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun routineTools(deps: AiToolDeps): List<ToolDefinition> = listOf(
    toolCreateRoutine(deps),
    toolUpdateRoutine(deps),
    toolAddExercisesToRoutine(deps),
    toolRemoveExercisesFromRoutine(deps),
    toolReorderRoutineExercises(deps),
    toolArchiveRoutine(deps),
    toolUnarchiveRoutine(deps),
    toolDuplicateRoutine(deps),
    toolDeleteRoutine(deps),
)

private fun toolCreateRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "create_routine",
    description = "Crea una rutina nueva con nombre y dias programados (0=domingo, 6=sabado) y ejercicios opcionales existentes.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "name" to ToolParamSchema.Str("Nombre de la rutina."),
            "scheduled_days" to ToolParamSchema.Arr(ToolParamSchema.IntParam(), "Dias 0-6 (0=domingo, 6=sabado)."),
            "exercise_names" to ToolParamSchema.Arr(ToolParamSchema.Str(), "Nombres de ejercicios a añadir en orden."),
        ),
        required = listOf("name", "scheduled_days"),
    ),
    execute = { args ->
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return@ToolDefinition errResult("name is required.")
        val scheduledIso = normalizeWeekDaysToIso(args["scheduled_days"])
        val allExercises = deps.exerciseRepo.getAll()
        val now = System.currentTimeMillis()
        val routineId = UUID.randomUUID().toString()
        val prescriptions = mutableListOf<RoutineExercise>()
        val missing = mutableListOf<String>()
        val seenIds = mutableSetOf<String>()

        for (raw in normalizeStringArray(args["exercise_names"])) {
            val found = findExerciseByName(raw, allExercises)
            if (found == null) {
                missing += raw
            } else if (seenIds.add(found.id)) {
                prescriptions += RoutineExercise(
                    id = UUID.randomUUID().toString(),
                    routineId = routineId,
                    exerciseId = found.id,
                    position = prescriptions.size,
                    targetSets = found.defaultSets ?: 3,
                    targetWeightKg = found.defaultWeightKg,
                    targetReps = found.defaultReps,
                    targetRepsMax = found.defaultRepsMax,
                    targetTimeSeconds = found.defaultTimeSeconds,
                    targetDistanceMeters = found.defaultDistanceMeters,
                    targetRir = found.defaultRir,
                    targetRirMax = found.defaultRirMax,
                    restSeconds = found.defaultRestSeconds,
                    setTargets = found.defaultSetTargets,
                )
            }
        }

        val existingRoutines = deps.routineRepo.getAllWithExercises()
        val nextSort = (existingRoutines.maxOfOrNull { it.routine.sortOrder } ?: -1) + 1
        val routine = Routine(
            id = routineId,
            name = name,
            scheduledDays = scheduledIso,
            sortOrder = nextSort,
            createdAt = now,
            updatedAt = now,
        )
        deps.routineRepo.saveRoutineWithExercises(routine, prescriptions)

        okResult(
            buildJsonObject {
                put("id", routine.id)
                put("name", routine.name)
                put("scheduledDays", buildJsonArray { scheduledIso.forEach { add(JsonPrimitive(isoDayToPwa(it))) } })
                put("addedExerciseCount", prescriptions.size)
                put("missingExercises", JsonArray(missing.map { JsonPrimitive(it) }))
            },
        )
    },
)

private fun toolUpdateRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "update_routine",
    description = "Actualiza nombre y/o dias programados de una rutina existente.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str("Id de la rutina."),
            "routine_name" to ToolParamSchema.Str("Nombre de la rutina."),
            "new_name" to ToolParamSchema.Str("Nuevo nombre (opcional)."),
            "scheduled_days" to ToolParamSchema.Arr(ToolParamSchema.IntParam(), "Nuevos dias 0-6 (opcional)."),
        ),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found. Use list_routines first.")
        val newName = args.str("new_name")?.trim()?.takeIf { it.isNotEmpty() }
        val newDays = if (args["scheduled_days"] is JsonArray) normalizeWeekDaysToIso(args["scheduled_days"]) else null
        if (newName == null && newDays == null) {
            return@ToolDefinition errResult("Provide at least new_name or scheduled_days.")
        }
        val updated = rwe.routine.copy(
            name = newName ?: rwe.routine.name,
            scheduledDays = newDays ?: rwe.routine.scheduledDays,
            updatedAt = System.currentTimeMillis(),
        )
        deps.routineRepo.saveRoutineWithExercises(updated, rwe.items.map { it.prescription })
        okResult(
            buildJsonObject {
                put("id", updated.id)
                put("name", updated.name)
                put("scheduledDays", buildJsonArray { updated.scheduledDays.forEach { add(JsonPrimitive(isoDayToPwa(it))) } })
            },
        )
    },
)

private fun toolAddExercisesToRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "add_exercises_to_routine",
    description = "Añade uno o varios ejercicios (por nombre) al final de una rutina.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
            "exercise_names" to ToolParamSchema.Arr(ToolParamSchema.Str(), "Nombres de ejercicios a añadir."),
        ),
        required = listOf("exercise_names"),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found. Use list_routines first.")
        val names = normalizeStringArray(args["exercise_names"])
        if (names.isEmpty()) return@ToolDefinition errResult("exercise_names must be a non-empty array.")

        val allExercises = deps.exerciseRepo.getAll()
        val updatedItems = rwe.items.map { it.prescription }.toMutableList()
        val presentIds = updatedItems.mapTo(mutableSetOf()) { it.exerciseId }
        val added = mutableListOf<String>()
        val alreadyPresent = mutableListOf<String>()
        val missing = mutableListOf<String>()

        for (raw in names) {
            val found = findExerciseByName(raw, allExercises)
            if (found == null) {
                missing += raw
            } else if (!presentIds.add(found.id)) {
                alreadyPresent += found.name
            } else {
                updatedItems += RoutineExercise(
                    id = UUID.randomUUID().toString(),
                    routineId = rwe.routine.id,
                    exerciseId = found.id,
                    position = updatedItems.size,
                    targetSets = found.defaultSets ?: 3,
                    targetWeightKg = found.defaultWeightKg,
                    targetReps = found.defaultReps,
                    targetRepsMax = found.defaultRepsMax,
                    targetTimeSeconds = found.defaultTimeSeconds,
                    targetDistanceMeters = found.defaultDistanceMeters,
                    targetRir = found.defaultRir,
                    targetRirMax = found.defaultRirMax,
                    restSeconds = found.defaultRestSeconds,
                    setTargets = found.defaultSetTargets,
                )
                added += found.name
            }
        }
        deps.routineRepo.saveRoutineWithExercises(
            rwe.routine.copy(updatedAt = System.currentTimeMillis()),
            updatedItems,
        )
        okResult(
            buildJsonObject {
                put("routineId", rwe.routine.id)
                put("routineName", rwe.routine.name)
                put("added", JsonArray(added.map { JsonPrimitive(it) }))
                put("alreadyPresent", JsonArray(alreadyPresent.map { JsonPrimitive(it) }))
                put("missing", JsonArray(missing.map { JsonPrimitive(it) }))
            },
        )
    },
)

private fun toolRemoveExercisesFromRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "remove_exercises_from_routine",
    description = "Quita ejercicios (por nombre) de una rutina sin borrarlos del catalogo.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
            "exercise_names" to ToolParamSchema.Arr(ToolParamSchema.Str(), "Nombres de ejercicios a quitar."),
        ),
        required = listOf("exercise_names"),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        val names = normalizeStringArray(args["exercise_names"])
        if (names.isEmpty()) return@ToolDefinition errResult("exercise_names must be a non-empty array.")

        val allExercises = deps.exerciseRepo.getAll()
        val remaining = rwe.items.map { it.prescription }.toMutableList()
        val removed = mutableListOf<String>()
        val notInRoutine = mutableListOf<String>()
        val missing = mutableListOf<String>()

        for (raw in names) {
            val found = findExerciseByName(raw, allExercises)
            if (found == null) {
                missing += raw
                continue
            }
            val removedAny = remaining.removeAll { it.exerciseId == found.id }
            if (removedAny) removed += found.name else notInRoutine += found.name
        }
        deps.routineRepo.saveRoutineWithExercises(
            rwe.routine.copy(updatedAt = System.currentTimeMillis()),
            remaining,
        )
        okResult(
            buildJsonObject {
                put("routineId", rwe.routine.id)
                put("removed", JsonArray(removed.map { JsonPrimitive(it) }))
                put("notInRoutine", JsonArray(notInRoutine.map { JsonPrimitive(it) }))
                put("missing", JsonArray(missing.map { JsonPrimitive(it) }))
            },
        )
    },
)

private fun toolReorderRoutineExercises(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "reorder_routine_exercises",
    description = "Reordena los ejercicios de una rutina segun la lista de nombres dada.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
            "exercise_names" to ToolParamSchema.Arr(ToolParamSchema.Str(), "Nuevos nombres en el orden deseado."),
        ),
        required = listOf("exercise_names"),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        val names = normalizeStringArray(args["exercise_names"])
        if (names.isEmpty()) return@ToolDefinition errResult("exercise_names must be a non-empty array.")

        val allExercises = deps.exerciseRepo.getAll()
        val byExId = rwe.items.associateBy { it.exercise.id }
        val ordered = mutableListOf<RoutineExercise>()
        val seenIds = mutableSetOf<String>()
        val missing = mutableListOf<String>()

        for (raw in names) {
            val found = findExerciseByName(raw, allExercises)
            if (found == null) {
                missing += raw
                continue
            }
            val detail = byExId[found.id]
            if (detail != null && seenIds.add(found.id)) {
                ordered += detail.prescription
            }
        }
        for (detail in rwe.items.sortedBy { it.prescription.position }) {
            if (detail.exercise.id !in seenIds) {
                ordered += detail.prescription
            }
        }
        deps.routineRepo.saveRoutineWithExercises(
            rwe.routine.copy(updatedAt = System.currentTimeMillis()),
            ordered,
        )
        val refreshed = deps.routineRepo.getWithExercises(rwe.routine.id)
        val newOrder = refreshed?.items?.sortedBy { it.prescription.position }?.map { it.exercise.name }.orEmpty()
        okResult(
            buildJsonObject {
                put("routineId", rwe.routine.id)
                put("newOrder", JsonArray(newOrder.map { JsonPrimitive(it) }))
                put("missing", JsonArray(missing.map { JsonPrimitive(it) }))
            },
        )
    },
)

private fun toolArchiveRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "archive_routine",
    description = "Archiva una rutina de forma reversible.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
        ),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        if (rwe.routine.isArchived) {
            return@ToolDefinition okResult(buildJsonObject { put("id", rwe.routine.id); put("alreadyArchived", true) })
        }
        deps.routineRepo.setArchived(rwe.routine.id, true)
        okResult(buildJsonObject { put("id", rwe.routine.id); put("name", rwe.routine.name); put("archived", true) })
    },
)

private fun toolUnarchiveRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "unarchive_routine",
    description = "Recupera una rutina archivada a las activas.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
        ),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        if (!rwe.routine.isArchived) {
            return@ToolDefinition okResult(buildJsonObject { put("id", rwe.routine.id); put("alreadyActive", true) })
        }
        deps.routineRepo.setArchived(rwe.routine.id, false)
        okResult(buildJsonObject { put("id", rwe.routine.id); put("name", rwe.routine.name); put("archived", false) })
    },
)

private fun toolDuplicateRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "duplicate_routine",
    description = "Crea una copia de una rutina existente con un nuevo nombre.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
            "new_name" to ToolParamSchema.Str("Nombre para la copia (obligatorio)."),
        ),
        required = listOf("new_name"),
    ),
    execute = { args ->
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        val newName = args.str("new_name")?.trim().orEmpty()
        if (newName.isEmpty()) return@ToolDefinition errResult("new_name is required.")
        val copy = deps.routineRepo.duplicateRoutine(rwe.routine.id, newName)
            ?: return@ToolDefinition errResult("Could not duplicate routine.")
        okResult(
            buildJsonObject {
                put("id", copy.routine.id)
                put("name", copy.routine.name)
                put("copiedFromId", rwe.routine.id)
                put("copiedFromName", rwe.routine.name)
                put("exerciseCount", copy.items.size)
            },
        )
    },
)

private fun toolDeleteRoutine(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "delete_routine",
    description = "Borra DEFINITIVAMENTE una rutina. Destructivo: requiere confirm=true tras confirmar con el usuario.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "routine_id" to ToolParamSchema.Str(),
            "routine_name" to ToolParamSchema.Str(),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "delete_routine")?.let { return@ToolDefinition it }
        val rwe = resolveRoutine(args, deps.routineRepo)
            ?: return@ToolDefinition errResult("Routine not found.")
        deps.routineRepo.deleteRoutine(rwe.routine.id)
        okResult(buildJsonObject { put("deletedId", rwe.routine.id); put("deletedName", rwe.routine.name) })
    },
)
