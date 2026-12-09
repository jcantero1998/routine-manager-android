package com.forge.workout.domain.util

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.MuscleGroup

object ExerciseCatalogSearch {

    private val WHITESPACE_REGEX = Regex("\\s+")

    private data class RankedTemplate(
        val template: ExerciseCatalogTemplate,
        val tier: Int,
        val sortName: String,
    )

    fun search(
        templates: List<ExerciseCatalogTemplate>,
        query: String,
        isSpanish: Boolean,
        muscleFilter: MuscleGroup? = null,
        equipmentFilter: Equipment? = null,
        excludeNormalizedNames: Set<String> = emptySet(),
        limit: Int = Int.MAX_VALUE,
    ): List<ExerciseCatalogTemplate> {
        if (limit <= 0) return emptyList()

        val normQuery = UnitConverter.normalizeSearch(query)
        val tokens = if (normQuery.isEmpty()) {
            emptyList()
        } else {
            normQuery.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        }

        val ranked = ArrayList<RankedTemplate>()

        for (template in templates) {
            val normEs = UnitConverter.normalizeSearch(template.nameEs)
            val normEn = UnitConverter.normalizeSearch(template.nameEn)
            if (normEs in excludeNormalizedNames || normEn in excludeNormalizedNames) continue

            if (muscleFilter != null && template.muscleGroups.none { it.matchesFilter(muscleFilter) }) {
                continue
            }
            if (equipmentFilter != null && equipmentFilter !in template.equipment) {
                continue
            }

            val localizedRaw = template.localizedName(isSpanish)
            val normLocalized = if (isSpanish) normEs else normEn
            val normOther = if (isSpanish) normEn else normEs

            if (tokens.isEmpty()) {
                ranked += RankedTemplate(
                    template = template,
                    tier = 0,
                    sortName = normLocalized.ifEmpty { localizedRaw.lowercase() },
                )
                continue
            }

            val normAliases = template.aliases.map { UnitConverter.normalizeSearch(it) }
            val combined = buildString {
                append(normEs)
                append(' ')
                append(normEn)
                for (a in normAliases) {
                    append(' ')
                    append(a)
                }
            }

            if (!tokens.all { token -> combined.contains(token) }) {
                continue
            }

            val tier = when {
                normLocalized == normQuery -> 0
                normLocalized.startsWith(normQuery) -> 1
                normLocalized.contains(normQuery) -> 2
                normOther.startsWith(normQuery) || normAliases.any { it.startsWith(normQuery) } -> 3
                normOther.contains(normQuery) || normAliases.any { it.contains(normQuery) } -> 4
                else -> 5
            }

            ranked += RankedTemplate(
                template = template,
                tier = tier,
                sortName = normLocalized.ifEmpty { localizedRaw.lowercase() },
            )
        }

        ranked.sortWith(
            compareBy<RankedTemplate> { it.tier }
                .thenBy { it.sortName },
        )

        return if (limit >= ranked.size) {
            ranked.map { it.template }
        } else {
            ranked.take(limit).map { it.template }
        }
    }
}
