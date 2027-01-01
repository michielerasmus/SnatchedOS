package com.local.snatchedos.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

data class ExerciseItem(
    val name: String,
    val sets: String = "3",
    val reps: String = "8-12",
    val notes: String = ""
) {
    fun displayLine(): String {
        val base = "$name — $sets × $reps"
        return if (notes.isNotBlank()) "$base ($notes)" else base
    }
}

data class CustomDayWorkout(
    val focus: String,
    val exercises: List<ExerciseItem>,
    val cardioTitle: String,
    val cardioMinutes: Int,
    val cardioDetails: String = ""
)

class UserPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("snatched_v2_prefs", Context.MODE_PRIVATE)

    fun getLiftDays(): Set<DayOfWeek> {
        val saved = prefs.getStringSet("lift_days", null)
            ?: setOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")
        return saved.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }.toSet()
    }

    fun setLiftDays(days: Set<DayOfWeek>) {
        prefs.edit().putStringSet("lift_days", days.map { it.name }.toSet()).apply()
    }

    fun getWeekOffset(): Int = prefs.getInt("week_offset", 0)

    fun setWeekOffset(offset: Int) {
        prefs.edit().putInt("week_offset", offset).apply()
    }

    fun getMealSwapIndex(weekIndex: Int, day: DayOfWeek, slot: String): Int =
        prefs.getInt("swap_${weekIndex}_${day.name}_$slot", 0)

    fun cycleMealSwap(weekIndex: Int, day: DayOfWeek, slot: String, totalOptions: Int): Int {
        val current = getMealSwapIndex(weekIndex, day, slot)
        val next = (current + 1) % totalOptions
        prefs.edit().putInt("swap_${weekIndex}_${day.name}_$slot", next).apply()
        return next
    }

    fun getCheckedGroceries(weekIndex: Int): Set<String> =
        prefs.getStringSet("groceries_$weekIndex", emptySet())?.toSet() ?: emptySet()

    fun toggleGrocery(weekIndex: Int, item: String): Set<String> {
        val updated = getCheckedGroceries(weekIndex).toMutableSet()
        if (!updated.add(item)) updated.remove(item)
        prefs.edit().putStringSet("groceries_$weekIndex", updated).apply()
        return updated
    }

    fun clearCheckedGroceries(weekIndex: Int) {
        prefs.edit().remove("groceries_$weekIndex").apply()
    }

    // --- Custom Workouts per Day (stored locally as JSON) ---
    fun getCustomWorkout(day: DayOfWeek): CustomDayWorkout? {
        val raw = prefs.getString("custom_workout_${day.name}", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("exercises") ?: JSONArray()
            val list = mutableListOf<ExerciseItem>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                list.add(
                    ExerciseItem(
                        name = item.optString("name", ""),
                        sets = item.optString("sets", "3"),
                        reps = item.optString("reps", "10"),
                        notes = item.optString("notes", "")
                    )
                )
            }
            CustomDayWorkout(
                focus = obj.optString("focus", "Custom Workout"),
                exercises = list,
                cardioTitle = obj.optString("cardioTitle", "PM Cardio"),
                cardioMinutes = obj.optInt("cardioMinutes", 30),
                cardioDetails = obj.optString("cardioDetails", "")
            )
        }.getOrNull()
    }

    fun saveCustomWorkout(day: DayOfWeek, workout: CustomDayWorkout) {
        val arr = JSONArray()
        workout.exercises.forEach { ex ->
            arr.put(
                JSONObject().apply {
                    put("name", ex.name)
                    put("sets", ex.sets)
                    put("reps", ex.reps)
                    put("notes", ex.notes)
                }
            )
        }
        val obj = JSONObject().apply {
            put("focus", workout.focus)
            put("cardioTitle", workout.cardioTitle)
            put("cardioMinutes", workout.cardioMinutes)
            put("cardioDetails", workout.cardioDetails)
            put("exercises", arr)
        }
        prefs.edit().putString("custom_workout_${day.name}", obj.toString()).apply()
    }

    fun clearCustomWorkout(day: DayOfWeek) {
        prefs.edit().remove("custom_workout_${day.name}").apply()
    }

    // --- Live Exercise Checkboxes per Date ---
    fun getCheckedExercises(dateIso: String): Set<String> =
        prefs.getStringSet("checked_ex_$dateIso", emptySet())?.toSet() ?: emptySet()

    fun toggleCheckedExercise(dateIso: String, key: String): Set<String> {
        val updated = getCheckedExercises(dateIso).toMutableSet()
        if (!updated.add(key)) updated.remove(key)
        prefs.edit().putStringSet("checked_ex_$dateIso", updated).apply()
        return updated
    }

    fun hasNotified(tag: String, dateIso: String): Boolean =
        prefs.getString("notif_$tag", "") == dateIso

    fun markNotified(tag: String, dateIso: String) {
        prefs.edit().putString("notif_$tag", dateIso).apply()
    }
}
