package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolParamSchema
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.util.UnitConverter
import java.util.UUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun exerciseTools(deps: AiToolDeps): List<ToolDefinition> = listOf(
    toolCreateExercise(deps),
    toolUpdateExercise(deps),
    toolArchiveExercise(deps),
    toolUnarchiveExercise(deps),
    toolDeleteExercise(deps),
)

private fun toolCreateExercise(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "create_exercise",
    description = "Crea un ejercicio en el catalogo con tipo, grupos musculares, equipamiento y objetivos opcionales.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "name" to ToolParamSchema.Str("Nombre del ejercicio."),
            "kind" to ToolParamSchema.Str("Tipo de ejercicio.", WIRE_EXERCISE_KINDS),
            "muscle_groups" to ToolParamSchema.Arr(ToolParamSchema.Str(enumValues = WIRE_MUSCLE_GROUPS), "Grupos musculares."),
            "equipment" to ToolParamSchema.Arr(ToolParamSchema.Str(enumValues = WIRE_EQUIPMENT), "Equipamiento."),
            "unilateral" to ToolParamSchema.Bool("Izquierda/derecha por separado. Default false."),
            "target_sets" to ToolParamSchema.IntParam("Series objetivo."),
            "target_reps" to ToolParamSchema.IntParam("Repeticiones objetivo."),
            "target_weight_kg" to ToolParamSchema.Num("Peso objetivo kg."),
            "target_time_seconds" to ToolParamSchema.IntParam("Tiempo objetivo seg."),
            "target_distance_meters" to ToolParamSchema.IntParam("Distancia objetivo m."),
            "target_rir" to ToolParamSchema.IntParam("RIR objetivo 0-10."),
            "weight_count_mode" to ToolParamSchema.Str("total o per_side.", WIRE_WEIGHT_MODES),
            "weight_includes_bar" to ToolParamSchema.Bool("Si incluye barra. Default true."),
            "bar_weight_kg" to ToolParamSchema.Num("Peso de barra en kg."),
            "rest_seconds" to ToolParamSchema.IntParam("Descanso entre series seg."),
            "notes" to ToolParamSchema.Str("Notas libres."),
        ),
        required = listOf("name", "kind", "muscle_groups", "equipment"),
    ),
    execute = { args ->
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return@ToolDefinition errResult("name is required.")
        val all = deps.exerciseRepo.getAll()
        if (all.any { UnitConverter.normalizeSearch(it.name) == UnitConverter.normalizeSearch(name) }) {
            return@ToolDefinition errResult("Exercise \"$name\" already exists.")
        }
        val kind = parseExerciseKind(args.str("kind"))
            ?: return@ToolDefinition errResult("kind must be one of: ${WIRE_EXERCISE_KINDS.joinToString(", ")}.")
        val muscles = normalizeStringArray(args["muscle_groups"]).mapNotNull(::parseMuscleGroup).distinct()
        if (muscles.isEmpty()) return@ToolDefinition errResult("muscle_groups must include at least one valid group.")
        val equipment = normalizeStringArray(args["equipment"]).mapNotNull(::parseEquipment).distinct()
        if (equipment.isEmpty()) return@ToolDefinition errResult("equipment must include at least one valid item.")

        val now = System.currentTimeMillis()
        val created = Exercise(
            id = UUID.randomUUID().toString(),
            name = name,
            kind = kind,
            muscleGroups = muscles,
            equipment = equipment,
            unilateral = args.bool("unilateral") == true,
            notes = args.str("notes") ?: "",
            defaultSets = args.int("target_sets"),
            defaultWeightKg = args.dbl("target_weight_kg"),
            defaultReps = args.int("target_reps"),
            defaultTimeSeconds = args.int("target_time_seconds"),
            defaultDistanceMeters = args.dbl("target_distance_meters"),
            defaultRir = args.int("target_rir"),
            defaultRestSeconds = args.int("rest_seconds"),
            weightCountMode = parseWeightCountMode(args.str("weight_count_mode")) ?: WeightCountMode.TOTAL,
            weightIncludesBar = args.bool("weight_includes_bar") ?: true,
            customBarWeightKg = args.dbl("bar_weight_kg")?.takeIf { it > 0.0 },
            createdAt = now,
            updatedAt = now,
        )
        deps.exerciseRepo.upsert(created)
        okResult(
            buildJsonObject {
                put("id", created.id)
                put("name", created.name)
                put("kind", created.kind.toWire())
                put("muscleGroups", buildJsonArray { created.muscleGroups.forEach { add(JsonPrimitive(it.toWire())) } })
                put("equipment", buildJsonArray { created.equipment.forEach { add(JsonPrimitive(it.toWire())) } })
            },
        )
    },
)

private fun toolUpdateExercise(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "update_exercise",
    description = "Actualiza uno o varios campos de un ejercicio existente. Pasa null para limpiar valores opcionales.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "exercise_id" to ToolParamSchema.Str(),
            "exercise_name" to ToolParamSchema.Str(),
            "new_name" to ToolParamSchema.Str("Nuevo nombre."),
            "kind" to ToolParamSchema.Str(enumValues = WIRE_EXERCISE_KINDS),
            "muscle_groups" to ToolParamSchema.Arr(ToolParamSchema.Str(enumValues = WIRE_MUSCLE_GROUPS)),
            "equipment" to ToolParamSchema.Arr(ToolParamSchema.Str(enumValues = WIRE_EQUIPMENT)),
            "unilateral" to ToolParamSchema.Bool(),
            "target_sets" to ToolParamSchema.IntParam(),
            "target_reps" to ToolParamSchema.IntParam(),
            "target_weight_kg" to ToolParamSchema.Num(),
            "bar_weight_kg" to ToolParamSchema.Num(),
            "target_time_seconds" to ToolParamSchema.IntParam(),
            "target_distance_meters" to ToolParamSchema.IntParam(),
            "target_rir" to ToolParamSchema.IntParam(),
            "weight_count_mode" to ToolParamSchema.Str(enumValues = WIRE_WEIGHT_MODES),
            "weight_includes_bar" to ToolParamSchema.Bool(),
            "rest_seconds" to ToolParamSchema.IntParam(),
            "notes" to ToolParamSchema.Str(),
        ),
    ),
    execute = { args ->
        val ex = resolveExercise(args, deps.exerciseRepo)
            ?: return@ToolDefinition errResult("Exercise not found.")
        val updatedFields = mutableListOf<String>()
        var next = ex

        val newName = args.str("new_name")?.trim()
        if (!newName.isNullOrEmpty() && UnitConverter.normalizeSearch(newName) != UnitConverter.normalizeSearch(ex.name)) {
            val all = deps.exerciseRepo.getAll()
            if (all.any { it.id != ex.id && UnitConverter.normalizeSearch(it.name) == UnitConverter.normalizeSearch(newName) }) {
                return@ToolDefinition errResult("Another exercise already uses the name \"$newName\".")
            }
            next = next.copy(name = newName)
            updatedFields += "name"
        }
        parseExerciseKind(args.str("kind"))?.let { next = next.copy(kind = it); updatedFields += "kind" }
        if (args["muscle_groups"] is JsonArray) {
            val m = normalizeStringArray(args["muscle_groups"]).mapNotNull(::parseMuscleGroup).distinct()
            if (m.isNotEmpty()) { next = next.copy(muscleGroups = m); updatedFields += "muscleGroups" }
        }
        if (args["equipment"] is JsonArray) {
            val eq = normalizeStringArray(args["equipment"]).mapNotNull(::parseEquipment).distinct()
            if (eq.isNotEmpty()) { next = next.copy(equipment = eq); updatedFields += "equipment" }
        }
        args.bool("unilateral")?.let { next = next.copy(unilateral = it); updatedFields += "unilateral" }
        if (args.hasKey("target_sets")) {
            next = next.copy(defaultSets = if (args.isExplicitNull("target_sets")) null else args.int("target_sets") ?: next.defaultSets)
            updatedFields += "targetSets"
        }
        if (args.hasKey("target_reps")) {
            next = next.copy(defaultReps = if (args.isExplicitNull("target_reps")) null else args.int("target_reps") ?: next.defaultReps)
            updatedFields += "targetReps"
        }
        if (args.hasKey("target_weight_kg")) {
            next = next.copy(defaultWeightKg = if (args.isExplicitNull("target_weight_kg")) null else args.dbl("target_weight_kg") ?: next.defaultWeightKg)
            updatedFields += "targetWeightKg"
        }
        if (args.hasKey("target_time_seconds")) {
            next = next.copy(defaultTimeSeconds = if (args.isExplicitNull("target_time_seconds")) null else args.int("target_time_seconds") ?: next.defaultTimeSeconds)
            updatedFields += "targetTimeSeconds"
        }
        if (args.hasKey("target_distance_meters")) {
            next = next.copy(defaultDistanceMeters = if (args.isExplicitNull("target_distance_meters")) null else args.dbl("target_distance_meters") ?: next.defaultDistanceMeters)
            updatedFields += "targetDistanceMeters"
        }
        if (args.hasKey("target_rir")) {
            next = next.copy(defaultRir = if (args.isExplicitNull("target_rir")) null else args.int("target_rir") ?: next.defaultRir)
            updatedFields += "targetRir"
        }
        if (args.hasKey("rest_seconds")) {
            next = next.copy(defaultRestSeconds = if (args.isExplicitNull("rest_seconds")) null else args.int("rest_seconds") ?: next.defaultRestSeconds)
            updatedFields += "restSeconds"
        }
        if (args.hasKey("bar_weight_kg")) {
            val v = args.dbl("bar_weight_kg")?.takeIf { it > 0.0 }
            next = next.copy(customBarWeightKg = v)
            updatedFields += "barWeightKg"
        }
        parseWeightCountMode(args.str("weight_count_mode"))?.let {
            next = next.copy(weightCountMode = it)
            updatedFields += "weightCountMode"
        }
        args.bool("weight_includes_bar")?.let { next = next.copy(weightIncludesBar = it); updatedFields += "weightIncludesBar" }
        args.str("notes")?.let { next = next.copy(notes = it); updatedFields += "notes" }

        if (updatedFields.isEmpty()) return@ToolDefinition errResult("Provide at least one field to update.")
        deps.exerciseRepo.upsert(next.copy(updatedAt = System.currentTimeMillis()))
        okResult(
            buildJsonObject {
                put("id", ex.id)
                put("updatedFields", JsonArray(updatedFields.map { JsonPrimitive(it) }))
            },
        )
    },
)

private fun toolArchiveExercise(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "archive_exercise",
    description = "Archiva un ejercicio ocultandolo del catalogo activo sin borrar historial.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("exercise_id" to ToolParamSchema.Str(), "exercise_name" to ToolParamSchema.Str()),
    ),
    execute = { args ->
        val ex = resolveExercise(args, deps.exerciseRepo) ?: return@ToolDefinition errResult("Exercise not found.")
        if (ex.isArchived) return@ToolDefinition okResult(buildJsonObject { put("id", ex.id); put("alreadyArchived", true) })
        deps.exerciseRepo.setArchived(ex.id, true)
        okResult(buildJsonObject { put("id", ex.id); put("name", ex.name); put("archived", true) })
    },
)

private fun toolUnarchiveExercise(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "unarchive_exercise",
    description = "Recupera un ejercicio archivado.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf("exercise_id" to ToolParamSchema.Str(), "exercise_name" to ToolParamSchema.Str()),
    ),
    execute = { args ->
        val ex = resolveExercise(args, deps.exerciseRepo) ?: return@ToolDefinition errResult("Exercise not found.")
        if (!ex.isArchived) return@ToolDefinition okResult(buildJsonObject { put("id", ex.id); put("alreadyActive", true) })
        deps.exerciseRepo.setArchived(ex.id, false)
        okResult(buildJsonObject { put("id", ex.id); put("name", ex.name); put("archived", false) })
    },
)

private fun toolDeleteExercise(deps: AiToolDeps): ToolDefinition = ToolDefinition(
    name = "delete_exercise",
    description = "Borra un ejercicio o lo archiva automaticamente si tiene sesiones historicas. Requiere confirm=true.",
    parameters = ToolParamSchema.Obj(
        properties = mapOf(
            "exercise_id" to ToolParamSchema.Str(),
            "exercise_name" to ToolParamSchema.Str(),
            "confirm" to ToolParamSchema.Bool("Debe ser true."),
        ),
        required = listOf("confirm"),
    ),
    execute = { args ->
        requireConfirm(args, "delete_exercise")?.let { return@ToolDefinition it }
        val ex = resolveExercise(args, deps.exerciseRepo) ?: return@ToolDefinition errResult("Exercise not found.")
        val inUse = deps.exerciseRepo.hasWorkoutHistory(ex.id)
        if (inUse) {
            deps.exerciseRepo.setArchived(ex.id, true)
        } else {
            deps.exerciseRepo.deleteExercise(ex.id)
        }
        okResult(
            buildJsonObject {
                put("id", ex.id)
                put("name", ex.name)
                put("removed", !inUse)
                put("archived", inUse)
            },
        )
    },
)
