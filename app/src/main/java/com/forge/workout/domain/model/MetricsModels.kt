package com.forge.workout.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class BodyweightEntry(
    val id: String,
    val takenAt: Long,
    val weightKg: Double,
    val notes: String = "",
    val createdAt: Long = takenAt,
    val updatedAt: Long = takenAt,
)

@Serializable
enum class BodyPart(val displayName: String) {
    NECK("Neck"),
    CHEST("Chest"),
    WAIST("Waist"),
    HIPS("Hips"),
    LEFT_ARM("Left Arm"),
    RIGHT_ARM("Right Arm"),
    LEFT_THIGH("Left Thigh"),
    RIGHT_THIGH("Right Thigh"),
    LEFT_CALF("Left Calf"),
    RIGHT_CALF("Right Calf"),
}

@Serializable
data class BodyMeasurementEntry(
    val id: String,
    val takenAt: Long,
    val neckCm: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
    val leftArmCm: Double? = null,
    val rightArmCm: Double? = null,
    val leftThighCm: Double? = null,
    val rightThighCm: Double? = null,
    val leftCalfCm: Double? = null,
    val rightCalfCm: Double? = null,
    val notes: String = "",
    val createdAt: Long = takenAt,
    val updatedAt: Long = takenAt,
) {
    fun valueFor(part: BodyPart): Double? = when (part) {
        BodyPart.NECK -> neckCm
        BodyPart.CHEST -> chestCm
        BodyPart.WAIST -> waistCm
        BodyPart.HIPS -> hipsCm
        BodyPart.LEFT_ARM -> leftArmCm
        BodyPart.RIGHT_ARM -> rightArmCm
        BodyPart.LEFT_THIGH -> leftThighCm
        BodyPart.RIGHT_THIGH -> rightThighCm
        BodyPart.LEFT_CALF -> leftCalfCm
        BodyPart.RIGHT_CALF -> rightCalfCm
    }

    fun recordedParts(): List<Pair<BodyPart, Double>> =
        BodyPart.entries.mapNotNull { part -> valueFor(part)?.let { part to it } }
}

@Serializable
enum class ThemeMode(val displayName: String) {
    SYSTEM("System Default"),
    DARK("Dark"),
    LIGHT("Light"),
}

@Serializable
enum class AppLanguage {
    SYSTEM,
    EN,
    ES,
}

@Serializable
enum class WeightUnit(val symbol: String, val displayName: String) {
    KG("kg", "Kilograms (kg)"),
    LB("lb", "Pounds (lb)"),
}

@Serializable
enum class ThemeColor {
    VIBRANT,
    COBALT,
    CYAN,
    VIOLET,
    ROSE,
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeColor: ThemeColor = ThemeColor.VIBRANT,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultBarbellKg: Double = 20.0,
    val availablePlatesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val defaultRestSeconds: Int = 90,
    val warmupRestSeconds: Int = 0,
    val preWarningSeconds: Int = 10,
    val finalCountdownTickSeconds: Int = 3,
    val autoRestTimer: Boolean = true,
    val autoCloseRest: Boolean = false,
    val keepScreenOn: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val vibrateInBackground: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val showRestCountdownNotification: Boolean = false,
    val showActiveWorkoutNotification: Boolean = true,
    val warmupScreenEnabled: Boolean = true,
    val cooldownScreenEnabled: Boolean = true,
    val unilateralHalfSets: Boolean = true,
    val unilateralHalfRestSeconds: Int = 0,
    val showEffectiveWeight: Boolean = true,
    val includeBodyweightInE1rm: Boolean = false,
    val firstDayOfWeek: Int = 1,
    val timerPresetsSeconds: List<Int> = listOf(30, 60, 90, 120, 180),
    val prepCountdownSeconds: Int = 0,
    val intervalBeepEnabled: Boolean = false,
    val intervalBeepSeconds: Int = 30,
    val autoSecondsPerRep: Int = 3,
    val autoVoiceCues: Boolean = true,
    val autoCountdownCues: Boolean = true,
    val oledDimEnabled: Boolean = false,
    val oledDimAfterSeconds: Int = 60,
    val autoOpenSetDialog: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val autoBackupIntervalDays: Int = 7,
    val autoBackupKeepCopies: Int = 5,
    val gcAutoEnabled: Boolean = true,
    val gcIntervalDays: Int = 30,
    val onboardingCompleted: Boolean = false,
)
