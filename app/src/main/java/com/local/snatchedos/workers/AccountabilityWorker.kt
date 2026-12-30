package com.local.snatchedos.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.local.snatchedos.data.AppDatabase
import com.local.snatchedos.data.UserPrefs
import com.local.snatchedos.data.WorkoutLogEntry
import com.local.snatchedos.health.HealthConnectManager
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class AccountabilityWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val todayIso = today.toString()
        val hour = LocalTime.now().hour
        val prefs = UserPrefs(applicationContext)
        val db = AppDatabase.get(applicationContext).dao()
        val health = HealthConnectManager(applicationContext)

        // 1. Tuesday Night GLP-1 Injection Reminder (fires once after 18:00)
        if (today.dayOfWeek == DayOfWeek.TUESDAY && hour >= 18 && !prefs.hasNotified("glp1", todayIso)) {
            sendNotification(
                id = 1003,
                title = "Tuesday Night: GLP-1 Shot Reminder",
                body = "Time for your weekly injection. Open SnatchedOS to log your dose and any side effects."
            )
            prefs.markNotified("glp1", todayIso)
        }

        // 2. Sunday Evening Schedule & Meal Plan Reminder (fires once after 17:00)
        if (today.dayOfWeek == DayOfWeek.SUNDAY && hour >= 17 && !prefs.hasNotified("sunday_plan", todayIso)) {
            sendNotification(
                id = 1001,
                title = "Sunday Reset: Set Next Week's Schedule",
                body = "Pick your lifting days for Monday–Sunday so SnatchedOS can build your workouts, meals & shopping list."
            )
            prefs.markNotified("sunday_plan", todayIso)
        }

        // 3. Health Connect Sync + Evening Workout Accountability Check (after 19:00 on Lift Days)
        if (health.isAvailable() && health.hasAllPermissions()) {
            val snapshot = health.readTodayActivity()
            if (snapshot.workoutCompleted) {
                db.upsertWorkout(
                    WorkoutLogEntry(
                        dateIso = todayIso,
                        title = snapshot.workoutTitle ?: "Synced Session",
                        completed = true,
                        syncedFromHealthConnect = true,
                        durationMinutes = snapshot.totalWorkoutMinutes
                    )
                )
            } else if (today.dayOfWeek in prefs.getLiftDays() && hour >= 19 && !prefs.hasNotified("lift_check", todayIso)) {
                sendNotification(
                    id = 1002,
                    title = "Workout Accountability Check",
                    body = "No lift detected in Health Connect yet today (${snapshot.totalSteps} steps). Get your session in to keep building muscle!"
                )
                prefs.markNotified("lift_check", todayIso)
            }
        }
        return Result.success()
    }

    private fun sendNotification(id: Int, title: String, body: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "snatched_reminders"
        val channel = NotificationChannel(channelId, "Accountability & Plans", NotificationManager.IMPORTANCE_HIGH)
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(id, notification)
    }

    companion object {
        fun scheduleDailyCheck(context: Context) {
            val request = PeriodicWorkRequestBuilder<AccountabilityWorker>(4, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_accountability",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
