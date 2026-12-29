package com.local.snatchedos.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

data class DailyHealthSnapshot(
    val workoutCompleted: Boolean,
    val totalWorkoutMinutes: Int,
    val workoutTitle: String?,
    val totalSteps: Long
)

class HealthConnectManager(private val context: Context) {

    val requiredPermissions = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),

        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(NutritionRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getWritePermission(BodyFatRecord::class),
        HealthPermission.getWritePermission(LeanBodyMassRecord::class)
    )

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasAllPermissions(): Boolean {
        val granted = client.permissionController.getGrantedPermissions()
        return granted.containsAll(requiredPermissions)
    }

    suspend fun readTodayActivity(): DailyHealthSnapshot {
        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now().atStartOfDay(zone).toInstant()
        val now = Instant.now()
        val range = TimeRangeFilter.between(startOfDay, now)

        val exercises = client.readRecords(
            ReadRecordsRequest(ExerciseSessionRecord::class, range)
        ).records

        val steps = client.readRecords(
            ReadRecordsRequest(StepsRecord::class, range)
        ).records.sumOf { it.count }

        val totalMinutes = exercises.sumOf {
            java.time.Duration.between(it.startTime, it.endTime).toMinutes().toInt()
        }

        val primaryTitle = exercises.firstOrNull()?.title
            ?: if (exercises.isNotEmpty()) "Synced Workout" else null

        return DailyHealthSnapshot(
            workoutCompleted = totalMinutes >= 20,
            totalWorkoutMinutes = totalMinutes,
            workoutTitle = primaryTitle,
            totalSteps = steps
        )
    }

    suspend fun writeWorkout(
        title: String,
        durationMinutes: Long,
        exerciseType: Int = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
    ) {
        val end = Instant.now()
        val start = end.minusSeconds(durationMinutes * 60)
        val offset = ZoneOffset.systemDefault().rules.getOffset(end)

        val record = ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            exerciseType = exerciseType,
            title = title,
            metadata = Metadata.manualEntry()
        )
        client.insertRecords(listOf(record))
    }

    suspend fun writeMeal(
        mealName: String,
        mealSlot: String,
        calories: Double,
        proteinGrams: Double,
        satFatGrams: Double,
        fiberGrams: Double
    ) {
        val end = Instant.now()
        val start = end.minusSeconds(600)
        val offset = ZoneOffset.systemDefault().rules.getOffset(end)

        val mealType = when (mealSlot.lowercase()) {
            "breakfast" -> MealType.MEAL_TYPE_BREAKFAST
            "lunch" -> MealType.MEAL_TYPE_LUNCH
            "dinner" -> MealType.MEAL_TYPE_DINNER
            else -> MealType.MEAL_TYPE_SNACK
        }

        val record = NutritionRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            name = mealName,
            mealType = mealType,
            energy = Energy.kilocalories(calories),
            protein = Mass.grams(proteinGrams),
            saturatedFat = Mass.grams(satFatGrams),
            dietaryFiber = Mass.grams(fiberGrams),
            metadata = Metadata.manualEntry()
        )
        client.insertRecords(listOf(record))
    }

    suspend fun writeWater(milliliters: Double) {
        val end = Instant.now()
        val start = end.minusSeconds(60)
        val offset = ZoneOffset.systemDefault().rules.getOffset(end)

        val record = HydrationRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            volume = Volume.milliliters(milliliters),
            metadata = Metadata.manualEntry()
        )
        client.insertRecords(listOf(record))
    }

    suspend fun writeBodyMetrics(
        weightKg: Double,
        bodyFatPercent: Double? = null,
        muscleMassKg: Double? = null
    ) {
        val now = Instant.now()
        val offset = ZoneOffset.systemDefault().rules.getOffset(now)
        val records = mutableListOf<Record>()

        records.add(
            WeightRecord(
                time = now,
                zoneOffset = offset,
                weight = Mass.kilograms(weightKg),
                metadata = Metadata.manualEntry()
            )
        )

        bodyFatPercent?.let {
            records.add(
                BodyFatRecord(
                    time = now,
                    zoneOffset = offset,
                    percentage = Percentage(it),
                    metadata = Metadata.manualEntry()
                )
            )
        }

        muscleMassKg?.let {
            records.add(
                LeanBodyMassRecord(
                    time = now,
                    zoneOffset = offset,
                    mass = Mass.kilograms(it),
                    metadata = Metadata.manualEntry()
                )
            )
        }

        client.insertRecords(records)
    }
}
