package com.forge.workout.domain.util

import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate

object ExerciseNameLocalizer {

    private val TEMPLATE_PAIRS: List<Pair<String, String>> = listOf(
        // Chest
        "Barbell Bench Press" to "Press banca con barra",
        "Incline Barbell Bench" to "Press inclinado con barra",
        "Incline Dumbbell Press" to "Press inclinado con mancuernas",
        "Dumbbell Chest Fly" to "Aperturas con mancuernas",
        "Cable Crossover" to "Cruce de poleas",
        "Chest Dips" to "Fondos en paralelas (pecho)",
        "Chest Press Machine" to "Press de pecho en máquina",
        "Kettlebell Floor Press" to "Press en el suelo con kettlebell",
        "Plyometric Push-Ups" to "Flexiones pliométricas",
        "Push-Ups" to "Flexiones",
        // Back
        "Deadlift" to "Peso muerto",
        "Romanian Deadlift" to "Peso muerto rumano",
        "Dumbbell Romanian Deadlift" to "Peso muerto rumano con mancuernas",
        "Pull-Up" to "Dominadas pronas",
        "Lat Pulldown" to "Jalón al pecho",
        "Barbell Row" to "Remo con barra",
        "One-Arm Dumbbell Row" to "Remo con mancuerna a una mano",
        "Seated Cable Row" to "Remo sentado en polea",
        "Face Pull" to "Face Pull en polea",
        "Band Row" to "Remo con banda elástica",
        "One-Arm Kettlebell Row" to "Remo con kettlebell a una mano",
        "Superman Hold" to "Superman isométrico",
        // Shoulders
        "Overhead Barbell Press" to "Press militar con barra",
        "Dumbbell Shoulder Press" to "Press de hombros con mancuernas",
        "Dumbbell Lateral Raise" to "Elevaciones laterales con mancuernas",
        "Dumbbell Front Raise" to "Elevaciones frontales con mancuernas",
        "Rear Delt Fly" to "Pájaros con mancuernas",
        "Kettlebell Overhead Press" to "Press de hombro con kettlebell",
        "Kettlebell Halo" to "Halo con kettlebell",
        "Pike Push-Ups" to "Flexiones en pica",
        // Arms
        "Barbell Curl" to "Curl de bíceps con barra",
        "Barbell Biceps Curl" to "Curl de bíceps con barra",
        "Dumbbell Curl" to "Curl de bíceps con mancuernas",
        "Hammer Curl" to "Curl martillo con mancuernas",
        "Preacher Curl Machine" to "Curl predicador en máquina",
        "Band Biceps Curl" to "Curl de bíceps con banda elástica",
        "Triceps Pushdown" to "Extensión de tríceps en polea",
        "Cable Triceps Pushdown" to "Extensión de tríceps en polea",
        "Overhead Dumbbell Extension" to "Extensión de tríceps tras nuca con mancuerna",
        "Skullcrusher" to "Press francés con barra",
        "Bench Dips" to "Fondos entre bancos",
        "Close-Grip Bench Press" to "Press banca agarre estrecho",
        "Diamond Push-Ups" to "Flexiones diamante",
        // Legs & Glutes
        "Barbell Back Squat" to "Sentadilla trasera con barra",
        "Front Squat" to "Sentadilla frontal con barra",
        "Goblet Squat" to "Sentadilla Goblet",
        "Kettlebell Goblet Squat" to "Sentadilla Goblet con kettlebell",
        "Leg Press" to "Prensa de piernas",
        "Walking Lunges" to "Zancadas caminando",
        "Leg Extension" to "Extensión de cuádriceps",
        "Bulgarian Split Squat" to "Sentadilla búlgara",
        "Bodyweight Squat" to "Sentadilla con peso corporal",
        "Jump Squat" to "Sentadilla con salto",
        "Straight-Leg Quad Raise" to "Elevación de pierna recta (cuádriceps)",
        "Resistance Band TKE" to "Extensión de rodilla con banda (TKE)",
        "Lying Leg Curl" to "Curl femoral tumbado",
        "Seated Leg Curl" to "Curl femoral sentado",
        "Barbell Hip Thrust" to "Hip Thrust con barra",
        "Glute Bridge" to "Puente de glúteo",
        "Kettlebell Swing" to "Swing con kettlebell",
        "Standing Calf Raise" to "Elevación de talones de pie (gemelos)",
        "Seated Calf Raise" to "Elevación de talones sentado (sóleo)",
        "Bodyweight Calf Raise" to "Elevación de talones sin peso",
        // Core & Conditioning
        "Plank" to "Plancha abdominal",
        "Forearm Plank" to "Plancha abdominal",
        "Hanging Leg Raise" to "Elevaciones de piernas colgado",
        "Cable Crunch" to "Crunch abdominal en polea",
        "Dead Bug" to "Bicho muerto (Dead Bug)",
        "Farmer's Carry" to "Paseo del granjero",
        "Treadmill Run" to "Carrera en cinta",
    )

    private val BUILTIN_NOTE_PAIRS: List<Pair<String, String>> = listOf(
        "Retract shoulder blades, control eccentric to lower chest." to
            "Retrae escápulas y controla la bajada hacia la parte baja del pecho.",
        "Control the eccentric and touch lower chest lightly." to
            "Controla la bajada y toca ligeramente la parte baja del pecho.",
    )

    private val DAY_NAME_PAIRS: List<Pair<String, String>> = listOf(
        "Full Body A" to "Cuerpo Completo A",
        "Full Body B" to "Cuerpo Completo B",
        "Full Body C" to "Cuerpo Completo C",
        "Strength A" to "Fuerza A",
        "Strength B" to "Fuerza B",
        "Upper Body" to "Tren Superior",
        "Lower Body" to "Tren Inferior",
        "Chest & Back" to "Pecho y Espalda",
        "Shoulders & Arms" to "Hombros y Brazos",
        "Push" to "Empuje",
        "Pull" to "Tirón",
        "Legs" to "Pierna",
    )

    private val pairByNormEn: Map<String, Pair<String, String>> by lazy {
        TEMPLATE_PAIRS.associateBy { UnitConverter.normalizeSearch(it.first) }
    }

    private val pairByNormEs: Map<String, Pair<String, String>> by lazy {
        TEMPLATE_PAIRS.associateBy { UnitConverter.normalizeSearch(it.second) }
    }

    private val dayByNormEn: Map<String, Pair<String, String>> by lazy {
        DAY_NAME_PAIRS.associateBy { UnitConverter.normalizeSearch(it.first) }
    }

    private val dayByNormEs: Map<String, Pair<String, String>> by lazy {
        DAY_NAME_PAIRS.associateBy { UnitConverter.normalizeSearch(it.second) }
    }

    private val noteByNormEn: Map<String, Pair<String, String>> by lazy {
        BUILTIN_NOTE_PAIRS.associateBy { UnitConverter.normalizeSearch(it.first) }
    }

    private val noteByNormEs: Map<String, Pair<String, String>> by lazy {
        BUILTIN_NOTE_PAIRS.associateBy { UnitConverter.normalizeSearch(it.second) }
    }

    private val templateEquivByNorm: Map<String, Set<String>> by lazy {
        val grouped = HashMap<String, MutableSet<String>>(TEMPLATE_PAIRS.size * 2)
        for ((en, es) in TEMPLATE_PAIRS) {
            val normEn = UnitConverter.normalizeSearch(en)
            val normEs = UnitConverter.normalizeSearch(es)
            grouped.getOrPut(normEn) { linkedSetOf(normEn) }.add(normEs)
            grouped.getOrPut(normEs) { linkedSetOf(normEs) }.add(normEn)
        }
        grouped
    }

    private class CatalogIndex(
        val byNorm: Map<String, ExerciseCatalogTemplate>,
        val equivByNorm: Map<String, Set<String>>,
    )

    @Volatile
    private var cachedCatalogIndex: Pair<List<ExerciseCatalogTemplate>, CatalogIndex>? = null

    private fun catalogIndexFor(catalog: List<ExerciseCatalogTemplate>): CatalogIndex? {
        if (catalog.isEmpty()) return null
        cachedCatalogIndex?.let { (ref, idx) ->
            if (ref === catalog) return idx
        }
        val byNorm = HashMap<String, ExerciseCatalogTemplate>(catalog.size * 2)
        val equivByNorm = HashMap<String, MutableSet<String>>(catalog.size * 2)
        for (tpl in catalog) {
            val normEn = UnitConverter.normalizeSearch(tpl.nameEn)
            val normEs = UnitConverter.normalizeSearch(tpl.nameEs)
            if (normEn.isNotEmpty()) byNorm.putIfAbsent(normEn, tpl)
            if (normEs.isNotEmpty()) byNorm.putIfAbsent(normEs, tpl)
            if (normEn.isNotEmpty() || normEs.isNotEmpty()) {
                val pair = buildList {
                    if (normEn.isNotEmpty()) add(normEn)
                    if (normEs.isNotEmpty()) add(normEs)
                }
                for (key in pair) {
                    equivByNorm.getOrPut(key) { linkedSetOf() }.addAll(pair)
                }
            }
        }
        val built = CatalogIndex(byNorm = byNorm, equivByNorm = equivByNorm)
        cachedCatalogIndex = catalog to built
        return built
    }

    fun localizeName(
        rawName: String,
        isSpanish: Boolean,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
    ): String {
        val norm = UnitConverter.normalizeSearch(rawName)
        if (norm.isEmpty()) return rawName

        val catalogMatch = catalogIndexFor(catalog)?.byNorm?.get(norm)
        if (catalogMatch != null) {
            return catalogMatch.localizedName(isSpanish)
        }

        val pairMatch = pairByNormEn[norm] ?: pairByNormEs[norm]
        if (pairMatch != null) {
            return if (isSpanish) pairMatch.second else pairMatch.first
        }

        return rawName
    }

    fun localizeNotes(
        rawNotes: String,
        rawName: String,
        isSpanish: Boolean,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
    ): String {
        if (rawNotes.isBlank()) return rawNotes
        val normNotes = UnitConverter.normalizeSearch(rawNotes)
        val normName = UnitConverter.normalizeSearch(rawName)

        if (normName.isNotEmpty()) {
            val catalogMatch = catalogIndexFor(catalog)?.byNorm?.get(normName)
            if (catalogMatch != null) {
                val enNoteNorm = UnitConverter.normalizeSearch(catalogMatch.notesEn)
                val esNoteNorm = UnitConverter.normalizeSearch(catalogMatch.notesEs)
                if (normNotes == enNoteNorm || normNotes == esNoteNorm) {
                    return catalogMatch.localizedNotes(isSpanish)
                }
            }
        }

        val builtinNote = noteByNormEn[normNotes] ?: noteByNormEs[normNotes]
        if (builtinNote != null) {
            return if (isSpanish) builtinNote.second else builtinNote.first
        }

        return rawNotes
    }

    fun localizeDayName(rawDayName: String, isSpanish: Boolean): String {
        val norm = UnitConverter.normalizeSearch(rawDayName)
        val match = dayByNormEn[norm] ?: dayByNormEs[norm] ?: return rawDayName
        return if (isSpanish) match.second else match.first
    }

    fun equivalentNormalizedNames(
        rawName: String,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
    ): Set<String> {
        val norm = UnitConverter.normalizeSearch(rawName)
        if (norm.isEmpty()) return emptySet()

        val fromCatalog = catalogIndexFor(catalog)?.equivByNorm?.get(norm)
        val fromPairs = templateEquivByNorm[norm]
        if (fromCatalog == null && fromPairs == null) {
            return setOf(norm)
        }
        val result = LinkedHashSet<String>(4)
        result += norm
        if (fromCatalog != null) result.addAll(fromCatalog)
        if (fromPairs != null) result.addAll(fromPairs)
        return result
    }

    fun localizeExercise(
        exercise: Exercise,
        isSpanish: Boolean,
        catalog: List<ExerciseCatalogTemplate>,
    ): Exercise? {
        val localizedName = localizeName(exercise.name, isSpanish, catalog)
        val localizedNotes = localizeNotes(exercise.notes, exercise.name, isSpanish, catalog)
        if (localizedName == exercise.name && localizedNotes == exercise.notes) {
            return null
        }
        return exercise.copy(
            name = localizedName,
            notes = localizedNotes,
        )
    }
}
