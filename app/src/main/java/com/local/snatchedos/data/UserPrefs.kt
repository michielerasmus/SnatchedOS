package com.local.snatchedos.data

import android.content.Context
import java.time.DayOfWeek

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

    fun hasNotified(tag: String, dateIso: String): Boolean =
        prefs.getString("notif_$tag", "") == dateIso

    fun markNotified(tag: String, dateIso: String) {
        prefs.edit().putString("notif_$tag", dateIso).apply()
    }
}
