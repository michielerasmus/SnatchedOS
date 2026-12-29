package com.local.snatchedos.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlin.math.log10

@Entity(tableName = "body_metrics")
data class BodyMetricEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateIso: String,
    val weightKg: Float,
    val heightCm: Float = 178f,
    val muscleMassKg: Float? = null,
    val bodyFatPercent: Float? = null,
    val waistCm: Float? = null,
    val hipsCm: Float? = null,
    val shouldersCm: Float? = null,
    val chestCm: Float? = null,
    val neckCm: Float? = null,
    val armFlexedCm: Float? = null,
    val thighCm: Float? = null
) {
    fun waistToHeightRatio(): Float? = waistCm?.let { it / heightCm }

    fun shoulderToWaistRatio(): Float? =
        if (shouldersCm != null && waistCm != null && waistCm > 0) shouldersCm / waistCm else null

    fun estimatedNavyBodyFat(): Float? {
        if (waistCm == null || neckCm == null || waistCm <= neckCm) return bodyFatPercent
        val denom = 1.0324 - 0.19077 * log10((waistCm - neckCm).toDouble()) +
                    0.15456 * log10(heightCm.toDouble())
        return ((495.0 / denom) - 450.0).toFloat()
    }
}

@Entity(tableName = "food_logs")
data class FoodLogEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateIso: String,
    val mealSlot: String,
    val description: String,
    val calories: Int,
    val proteinG: Int,
    val satFatG: Int,
    val solubleFiberG: Int,
    val waterMl: Int = 0,
    val ibsTag: String = "Great"
)

@Entity(tableName = "workout_logs")
data class WorkoutLogEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateIso: String,
    val title: String,
    val completed: Boolean = false,
    val syncedFromHealthConnect: Boolean = false,
    val durationMinutes: Int = 0,
    val notes: String = ""
)

@Entity(tableName = "glp1_shots")
data class Glp1ShotEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateIso: String,
    val doseMg: Float,
    val sideEffects: String = "None"
)

@Dao
interface SnatchedDao {
    @Insert suspend fun insertMetric(entry: BodyMetricEntry)
    @Query("SELECT * FROM body_metrics ORDER BY dateIso DESC")
    fun getAllMetrics(): Flow<List<BodyMetricEntry>>

    @Insert suspend fun insertFood(entry: FoodLogEntry)
    @Query("SELECT * FROM food_logs WHERE dateIso = :date")
    fun getFoodForDate(date: String): Flow<List<FoodLogEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(entry: WorkoutLogEntry)
    @Query("SELECT * FROM workout_logs WHERE dateIso = :date LIMIT 1")
    suspend fun getWorkoutForDate(date: String): WorkoutLogEntry?

    @Insert suspend fun insertShot(entry: Glp1ShotEntry)
    @Query("SELECT * FROM glp1_shots ORDER BY dateIso DESC LIMIT 1")
    fun getLatestShot(): Flow<Glp1ShotEntry?>
}

@Database(
    entities = [BodyMetricEntry::class, FoodLogEntry::class, WorkoutLogEntry::class, Glp1ShotEntry::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SnatchedDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "snatched_local.db")
                .build().also { INSTANCE = it }
        }
    }
}
