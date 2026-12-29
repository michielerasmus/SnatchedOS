package com.local.snatchedos.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.local.snatchedos.data.AppDatabase
import com.local.snatchedos.data.WorkoutLogEntry
import com.local.snatchedos.health.HealthConnectManager
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class AccountabilityWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val db = AppDatabase.get(applicationContext).dao()
        val health = HealthConnectManager(applicationContext)

        if (today.dayOfWeek == DayOfWeek.SUNDAY) {
            sendNotification(
                id = 1001,
                title = "Sunday Reset: Next Week's Plan is Ready",
                body = "Review your Mon–Sun lifting split, IBS/cholesterol-friendly meals, and shopping list."
            )
        }

        if (health.isAvailable() && health.hasAllPermissions()) {
            val snapshot = health.readTodayActivity()
            if (snapshot.workoutCompleted) {
                db.upsertWorkout(
                    WorkoutLogEntry(
                        dateIso = today.toString(),
                        title = snapshot.workoutTitle ?: "Synced Session",
                        completed = true,
                        syncedFromHealthConnect = true,
                        durationMinutes = snapshot.totalWorkoutMinutes
                    )
                )
            } else if (today.dayOfWeek != DayOfWeek.SATURDAY && today.dayOfWeek != DayOfWeek.SUNDAY) {
                sendNotification(
                    id = 1002,
                    title = "Workout Accountability Check",
                    body = "Nothing logged in Health Connect yet today (${snapshot.totalSteps} steps). Get your lift in to protect that muscle mass!"
                )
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
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(id, notification)
    }

    companion object {
        fun scheduleDailyCheck(context: Context) {
            val request = PeriodicWorkRequestBuilder<AccountabilityWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_accountability",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
