package com.forge.workout.data.repository

import android.content.Context
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.util.ExerciseCatalogSearch
import kotlinx.serialization.json.Json

interface ExerciseCatalogRepository {
    fun getAll(): List<ExerciseCatalogTemplate>
    fun findById(id: String): ExerciseCatalogTemplate?
    fun search(
        query: String,
        isSpanish: Boolean,
        muscleFilter: MuscleGroup? = null,
        equipmentFilter: Equipment? = null,
        excludeNormalizedNames: Set<String> = emptySet(),
        limit: Int = Int.MAX_VALUE,
    ): List<ExerciseCatalogTemplate>
}

class AssetExerciseCatalogRepository(
    private val context: Context,
) : ExerciseCatalogRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private val cachedTemplates: List<ExerciseCatalogTemplate> by lazy {
        runCatching {
            val raw = context.assets.open("exercise_catalog.json")
                .bufferedReader()
                .use { it.readText() }
            json.decodeFromString<List<ExerciseCatalogTemplate>>(raw)
        }.getOrDefault(emptyList())
    }

    private val byId: Map<String, ExerciseCatalogTemplate> by lazy {
        cachedTemplates.associateBy { it.id }
    }

    override fun getAll(): List<ExerciseCatalogTemplate> = cachedTemplates

    override fun findById(id: String): ExerciseCatalogTemplate? = byId[id]

    override fun search(
        query: String,
        isSpanish: Boolean,
        muscleFilter: MuscleGroup?,
        equipmentFilter: Equipment?,
        excludeNormalizedNames: Set<String>,
        limit: Int,
    ): List<ExerciseCatalogTemplate> = ExerciseCatalogSearch.search(
        templates = cachedTemplates,
        query = query,
        isSpanish = isSpanish,
        muscleFilter = muscleFilter,
        equipmentFilter = equipmentFilter,
        excludeNormalizedNames = excludeNormalizedNames,
        limit = limit,
    )
}
