package com.forge.workout.domain.model

data class SupersetTransition(
    val nextEntryIndex: Int? = null,
    val suppressRestTimer: Boolean = false,
)

object SupersetLayout {

    /**
     * Computes human-friendly superset labels (`A1`, `A2`, `B1`, `B2`, ...) for a list of
     * `supersetGroup` IDs. Singleton groups (count < 2) are treated as non-supersets (`null`).
     */
    fun computeLabels(groupIds: List<String?>): List<String?> {
        val counts = mutableMapOf<String, Int>()
        for (raw in groupIds) {
            val g = raw?.takeIf { it.isNotBlank() } ?: continue
            counts[g] = (counts[g] ?: 0) + 1
        }
        val groupLetter = mutableMapOf<String, String>()
        val memberIndex = mutableMapOf<String, Int>()
        var nextGroupIdx = 0
        return groupIds.map { raw ->
            val g = raw?.takeIf { it.isNotBlank() }
            if (g == null || (counts[g] ?: 0) < 2) {
                null
            } else {
                val letter = groupLetter.getOrPut(g) {
                    val idx = nextGroupIdx++
                    if (idx < 26) ('A' + idx).toString() else "S${idx + 1}"
                }
                val num = (memberIndex[g] ?: 0) + 1
                memberIndex[g] = num
                "$letter$num"
            }
        }
    }

    /**
     * Strips any blank or singleton (count < 2) group IDs so orphan exercises never remain
     * marked as a superset.
     */
    fun cleanupSingletonGroups(groupIds: List<String?>): List<String?> {
        val counts = mutableMapOf<String, Int>()
        for (raw in groupIds) {
            val g = raw?.takeIf { it.isNotBlank() } ?: continue
            counts[g] = (counts[g] ?: 0) + 1
        }
        return groupIds.map { raw ->
            val g = raw?.takeIf { it.isNotBlank() }
            if (g != null && (counts[g] ?: 0) >= 2) g else null
        }
    }

    /**
     * Returns all entry indices belonging to the same valid superset group as [index],
     * or `emptyList()` if [index] is not part of a multi-exercise superset.
     */
    fun partnerIndices(groupIds: List<String?>, index: Int): List<Int> {
        val g = groupIds.getOrNull(index)?.takeIf { it.isNotBlank() } ?: return emptyList()
        val indices = groupIds.indices.filter { groupIds[it] == g }
        return if (indices.size >= 2) indices else emptyList()
    }

    /**
     * Resolves what should happen right after completing [completedSet] in entry [currentIndex]:
     * - Warm-up sets stay on the current exercise without superset jumps.
     * - If another exercise later in the same superset round still has pending sets, jump to it
     *   immediately and suppress the auto rest timer so the athlete moves without resting.
     * - At the end of a round (last partner with pending sets in the round), trigger normal rest
     *   and cue back to the first partner in the superset that still has pending sets.
     */
    fun resolveTransition(
        entries: List<SessionEntryWithSets>,
        currentIndex: Int,
        completedSet: LoggedSet,
    ): SupersetTransition {
        if (completedSet.setType == SetType.WARMUP) return SupersetTransition()
        val group = entries.getOrNull(currentIndex)?.entry?.supersetGroup
            ?.takeIf { it.isNotBlank() } ?: return SupersetTransition()
        val groupIndices = entries.indices.filter { entries[it].entry.supersetGroup == group }
        if (groupIndices.size < 2) return SupersetTransition()

        fun hasPendingSets(idx: Int): Boolean =
            entries[idx].sets.any { it.id != completedSet.id && !it.isCompleted }

        val nextInRound = groupIndices.firstOrNull { idx -> idx > currentIndex && hasPendingSets(idx) }
        if (nextInRound != null) {
            return SupersetTransition(
                nextEntryIndex = nextInRound,
                suppressRestTimer = true,
            )
        }

        val wrapToStart = groupIndices.firstOrNull { idx -> idx < currentIndex && hasPendingSets(idx) }
        if (wrapToStart != null) {
            return SupersetTransition(
                nextEntryIndex = wrapToStart,
                suppressRestTimer = false,
            )
        }

        return SupersetTransition(nextEntryIndex = null, suppressRestTimer = false)
    }
}
