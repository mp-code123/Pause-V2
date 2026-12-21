package com.pause.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONArray
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PausePrefs.FILE, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PausePrefs.ENABLED, false)) return Result.success()

        val personal = prefs.getString(PausePrefs.MESSAGES, "").orEmpty()
            .lines().map { it.trim() }.filter { it.isNotEmpty() }
        val randomMessages = listOf(
            "Pause for a moment. You can choose what happens next.",
            "A feeling is temporary. Give yourself time before acting.",
            "Take one slow breath, then decide what deserves your attention.",
            "Remember your goals. One small choice at a time."
        )
        val usePersonal = personal.isNotEmpty()
        val useRandom = prefs.getBoolean(PausePrefs.RANDOM, true)
        val message = when {
            usePersonal && useRandom -> if (Random.nextBoolean()) personal.random() else randomMessages.random()
            usePersonal -> personal.random()
            else -> randomMessages.random()
        }
        if (BuildVersion.notificationsAllowed(applicationContext)) {
            val notification = NotificationCompat.Builder(applicationContext, PausePrefs.CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Pause. Remember why you started.")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(applicationContext).notify(Random.nextInt(10000, 999999), notification)
        }
        ReminderScheduler.scheduleNext(applicationContext)
        return Result.success()
    }
}

object PausePrefs {
    const val FILE = "pause_preferences"
    const val CHANNEL = "pause_reminders"
    const val ENABLED = "schedule_enabled"
    const val SCHEDULES = "custom_schedules"
    const val MESSAGES = "personal_messages"
    const val RANDOM = "random_messages"
}

object BuildVersion {
    fun notificationsAllowed(context: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

object ReminderScheduler {
    fun scheduleNext(context: Context) {
        val prefs = context.getSharedPreferences(PausePrefs.FILE, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PausePrefs.ENABLED, false)) {
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork("pause_next_reminder")
            return
        }
        val schedules = try { JSONArray(prefs.getString(PausePrefs.SCHEDULES, "[]")) }
            catch (_: Exception) { JSONArray() }
        val now = LocalDateTime.now()
        var next: LocalDateTime? = null
        for (i in 0 until schedules.length()) {
            val item = schedules.optJSONObject(i) ?: continue
            val hour = item.optInt("hour", -1)
            val minute = item.optInt("minute", -1)
            val days = item.optString("days", "")
            if (hour !in 0..23 || minute !in 0..59) continue
            for (day in DayOfWeek.values()) {
                if (!days.split(",").contains(day.value.toString())) continue
                var candidate = now.with(TemporalAdjusters.nextOrSame(day))
                    .withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                if (!candidate.isAfter(now)) candidate = candidate.plusWeeks(1)
                if (next == null || candidate.isBefore(next)) next = candidate
            }
        }
        if (next == null) return
        val delay = java.time.Duration.between(now, next).toMillis().coerceAtLeast(1000)
        val request = androidx.work.OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
        androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
            "pause_next_reminder", androidx.work.ExistingWorkPolicy.REPLACE, request
        )
    }
}
