package com.aulapro.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aulapro.AulaProApp
import com.aulapro.MainActivity
import com.aulapro.R
import com.aulapro.data.toAgenda
import com.aulapro.data.toDueTask
import com.aulapro.domain.Agenda
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

data class ReminderSettings(val enabled: Boolean = false, val hour: Int = 7, val daysAhead: Int = 1)

object Reminders {
    private const val WORK = "daily-reminder"
    private const val CHANNEL = "agenda"

    private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun settings(context: Context): ReminderSettings = prefs(context).let {
        ReminderSettings(it.getBoolean("enabled", false), it.getInt("hour", 7), it.getInt("daysAhead", 1))
    }

    fun save(context: Context, settings: ReminderSettings) {
        prefs(context).edit()
            .putBoolean("enabled", settings.enabled)
            .putInt("hour", settings.hour)
            .putInt("daysAhead", settings.daysAhead)
            .apply()
        schedule(context, replace = true)
    }

    /** Un aviso al día, hacia la hora elegida (Android puede retrasarlo para ahorrar batería). */
    fun schedule(context: Context, replace: Boolean = false) {
        val work = WorkManager.getInstance(context)
        val settings = settings(context)
        if (!settings.enabled) {
            work.cancelUniqueWork(WORK)
            return
        }
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(settings.hour, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP
        work.enqueueUniquePeriodicWork(WORK, policy, request)
    }

    fun show(context: Context, lines: List<String>) {
        val manager = NotificationManagerCompat.from(context)
        if (lines.isEmpty() || !manager.areNotificationsEnabled()) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Agenda docente", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_foreground)
            .setContentTitle("AulaPro: ${lines.size} pendiente(s) próximo(s)")
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.take(8).joinToString("\n")))
            // El detalle no se muestra en la pantalla bloqueada.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(1, notification)
        } catch (e: SecurityException) {
            // El permiso se retiró entre la comprobación y el envío.
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AulaProApp
        val settings = Reminders.settings(app)
        if (!settings.enabled) return Result.success()
        val subjects = app.repository.subjects().first().associate { it.id to it.name }
        val items = toAgenda(app.planner.events().first(), app.planner.cuts().first()) { subjects[it].orEmpty() }
        val tasks = app.planner.tasks().first().map { it.toDueTask() }
        Reminders.show(app, Agenda.reminderLines(items, tasks, LocalDate.now(), settings.daysAhead))
        return Result.success()
    }
}
