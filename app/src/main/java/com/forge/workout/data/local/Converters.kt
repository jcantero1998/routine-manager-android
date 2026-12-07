package com.forge.workout.data.local

import androidx.room.TypeConverter
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoWeekOverride
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromExerciseKind(value: ExerciseKind): String = value.name

    @TypeConverter
    fun toExerciseKind(value: String): ExerciseKind =
        runCatching { ExerciseKind.valueOf(value) }.getOrDefault(ExerciseKind.WEIGHT_REPS)

    @TypeConverter
    fun fromNullableExerciseKind(value: ExerciseKind?): String? = value?.name

    @TypeConverter
    fun toNullableExerciseKind(value: String?): ExerciseKind? =
        value?.let { raw -> runCatching { ExerciseKind.valueOf(raw) }.getOrNull() }

    @TypeConverter
    fun fromModalityConfig(value: ModalityConfig?): String? =
        value?.takeUnless { it.isEmpty() }?.let { json.encodeToString(it) }

    @TypeConverter
    fun toModalityConfig(value: String?): ModalityConfig? =
        value?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<ModalityConfig>(raw) }.getOrNull()
        }

    @TypeConverter
    fun fromWeightCountMode(value: WeightCountMode): String = value.name

    @TypeConverter
    fun toWeightCountMode(value: String): WeightCountMode =
        runCatching { WeightCountMode.valueOf(value) }.getOrDefault(WeightCountMode.TOTAL)

    @TypeConverter
    fun fromSetType(value: SetType): String = value.name

    @TypeConverter
    fun toSetType(value: String): SetType =
        runCatching { SetType.valueOf(value) }.getOrDefault(SetType.WORKING)

    @TypeConverter
    fun fromSide(value: Side): String = value.name

    @TypeConverter
    fun toSide(value: String): Side =
        runCatching { Side.valueOf(value) }.getOrDefault(Side.BOTH)

    @TypeConverter
    fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus =
        runCatching { SessionStatus.valueOf(value) }.getOrDefault(SessionStatus.IN_PROGRESS)

    @TypeConverter
    fun fromMuscleGroupList(value: List<MuscleGroup>): String = json.encodeToString(value)

    @TypeConverter
    fun toMuscleGroupList(value: String): List<MuscleGroup> =
        runCatching { json.decodeFromString<List<MuscleGroup>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromEquipmentList(value: List<Equipment>): String = json.encodeToString(value)

    @TypeConverter
    fun toEquipmentList(value: String): List<Equipment> =
        runCatching { json.decodeFromString<List<Equipment>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromIntList(value: List<Int>): String = json.encodeToString(value)

    @TypeConverter
    fun toIntList(value: String): List<Int> =
        runCatching { json.decodeFromString<List<Int>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromSetTargetList(value: List<SetTarget>): String = json.encodeToString(value)

    @TypeConverter
    fun toSetTargetList(value: String): List<SetTarget> =
        runCatching { json.decodeFromString<List<SetTarget>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromNullableStringList(value: List<String?>): String = json.encodeToString(value)

    @TypeConverter
    fun toNullableStringList(value: String): List<String?> =
        runCatching { json.decodeFromString<List<String?>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromMesoProgression(value: MesoProgression): String = json.encodeToString(value)

    @TypeConverter
    fun toMesoProgression(value: String): MesoProgression =
        runCatching { json.decodeFromString<MesoProgression>(value) }.getOrDefault(MesoProgression())

    @TypeConverter
    fun fromMesoWeekOverrideList(value: List<MesoWeekOverride>): String = json.encodeToString(value)

    @TypeConverter
    fun toMesoWeekOverrideList(value: String): List<MesoWeekOverride> =
        runCatching { json.decodeFromString<List<MesoWeekOverride>>(value) }.getOrDefault(emptyList())
}
