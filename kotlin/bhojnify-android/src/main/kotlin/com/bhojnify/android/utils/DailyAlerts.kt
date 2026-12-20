package com.bhojnify.android.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bhojnify.android.MainActivity
import com.bhojnify.core.i18n.I18n
import com.bhojnify.core.model.MessState
import com.bhojnify.core.service.DateUtils
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** One local notification each morning summarising what needs attention. Entirely on-device. */
object DailyAlerts {
    private const val CHANNEL_ID = "daily_alerts"
    private const val NOTIFICATION_ID = 3001
    private const val WORK = "daily_alerts"
    private const val PREFS = "bhojnify_alerts"
    private const val KEY_ENABLED = "enabled"
    private const val HOUR = 8

    fun isEnabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) schedule(context, replace = true) else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun schedule(context: Context, replace: Boolean = false) {
        if (!isEnabled(context)) return
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(HOUR, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<DailyAlertsWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, request
        )
    }

    /** Builds the lines for today; empty when nothing needs attention. Public for testing/preview. */
    fun lines(state: MessState, today: String = DateUtils.todayString()): List<String> {
        fun t(key: String, vars: Map<String, Any> = emptyMap()) = I18n.translate(state.language, key, vars)
        val active = state.customers.filter { it.joiningDate <= today }
        val expiringToday = active.filter { it.expiryDate == today }
        val soon = active.filter { it.expiryDate > today && DateUtils.daysBetween(today, it.expiryDate) <= 3 }
        val lowStock = state.inventory.filter { it.quantity <= it.minimum }
        val dueReminders = state.reminders.filter { it.dueDate <= today }
        return buildList {
            if (expiringToday.isNotEmpty()) add(t("alertExpiringToday", mapOf("count" to expiringToday.size, "names" to expiringToday.take(3).joinToString { it.name })))
            if (soon.isNotEmpty()) add(t("alertExpiringSoon", mapOf("count" to soon.size)))
            if (lowStock.isNotEmpty()) add(t("alertLowStock", mapOf("items" to lowStock.take(4).joinToString { it.name })))
            if (dueReminders.isNotEmpty()) add(t("alertReminders", mapOf("count" to dueReminders.size)))
        }
    }

    fun post(context: Context, state: MessState) {
        val lines = lines(state)
        if (lines.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, I18n.translate(state.language, "dailyAlerts"), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(I18n.translate(state.language, "alertTitle"))
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

class DailyAlertsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!DailyAlerts.isEnabled(applicationContext)) return Result.success()
        BackupManager.readSavedState(applicationContext)?.let { DailyAlerts.post(applicationContext, it) }
        return Result.success()
    }
}
