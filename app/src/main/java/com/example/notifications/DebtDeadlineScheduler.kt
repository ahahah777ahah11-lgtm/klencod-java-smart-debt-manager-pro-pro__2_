package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class NotificationScheduleConfig(
    val enabled: Boolean = true,
    val leadDays: Int = 3,
    val hour: Int = 9,
    val minute: Int = 0,
    val lastRunAtMillis: Long = 0L,
    val lastAlertCount: Int = 0
)

object DebtDeadlineScheduler {
    const val ACTION_CHECK_DEBT_DEADLINES = "com.example.ACTION_CHECK_DEBT_DEADLINES"
    private const val PREFS_NAME = "debt_notification_prefs"
    private const val KEY_ENABLED = "schedule_enabled"
    private const val KEY_LEAD_DAYS = "lead_days"
    private const val KEY_HOUR = "reminder_hour"
    private const val KEY_MINUTE = "reminder_minute"
    private const val KEY_LAST_RUN_AT = "last_run_at"
    private const val KEY_LAST_ALERT_COUNT = "last_alert_count"
    private const val ALARM_REQUEST_CODE = 7201

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfig(context: Context): NotificationScheduleConfig {
        val p = prefs(context)
        return NotificationScheduleConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            leadDays = p.getInt(KEY_LEAD_DAYS, 3),
            hour = p.getInt(KEY_HOUR, 9),
            minute = p.getInt(KEY_MINUTE, 0),
            lastRunAtMillis = p.getLong(KEY_LAST_RUN_AT, 0L),
            lastAlertCount = p.getInt(KEY_LAST_ALERT_COUNT, 0)
        )
    }

    fun isScheduleEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun getLeadDays(context: Context): Int = prefs(context).getInt(KEY_LEAD_DAYS, 3)

    fun setLeadDays(context: Context, leadDays: Int) {
        prefs(context).edit().putInt(KEY_LEAD_DAYS, leadDays.coerceIn(1, 30)).apply()
    }

    fun recordRunStats(context: Context, runAtMillis: Long, alertCount: Int) {
        prefs(context).edit()
            .putLong(KEY_LAST_RUN_AT, runAtMillis)
            .putInt(KEY_LAST_ALERT_COUNT, alertCount)
            .apply()
    }

    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val appContext = context.applicationContext
        val intent = Intent(appContext, DebtDeadlineReceiver::class.java).apply {
            action = ACTION_CHECK_DEBT_DEADLINES
        }
        return PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleDailyCheck(
        context: Context,
        hour: Int = getConfig(context).hour,
        minute: Int = getConfig(context).minute,
        leadDays: Int = getConfig(context).leadDays
    ) {
        val appContext = context.applicationContext
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val safeLeadDays = leadDays.coerceIn(1, 30)

        DebtDeadlineNotifier.ensureChannel(appContext)
        prefs(appContext).edit()
            .putBoolean(KEY_ENABLED, true)
            .putInt(KEY_HOUR, safeHour)
            .putInt(KEY_MINUTE, safeMinute)
            .putInt(KEY_LEAD_DAYS, safeLeadDays)
            .apply()

        val firstTriggerMillis = computeNextTriggerMillis(safeHour, safeMinute)
        val initialDelayMillis = (firstTriggerMillis - System.currentTimeMillis()).coerceAtLeast(0L)

        // Schedule with Android WorkManager (periodic 24h worker surviving reboots & Doze)
        runCatching {
            val workRequest = PeriodicWorkRequestBuilder<DebtOverdueWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(DebtOverdueWorker.KEY_LEAD_DAYS to safeLeadDays))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                .addTag(DebtOverdueWorker.UNIQUE_PERIODIC_WORK_NAME)
                .build()

            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                DebtOverdueWorker.UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext)
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            firstTriggerMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun enqueueImmediateWorkCheck(context: Context, leadDays: Int = getLeadDays(context)) {
        val appContext = context.applicationContext
        runCatching {
            val request = OneTimeWorkRequestBuilder<DebtOverdueWorker>()
                .setInputData(workDataOf(DebtOverdueWorker.KEY_LEAD_DAYS to leadDays.coerceIn(1, 30)))
                .addTag(DebtOverdueWorker.UNIQUE_IMMEDIATE_WORK_NAME)
                .build()
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                DebtOverdueWorker.UNIQUE_IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun cancelScheduledChecks(context: Context) {
        val appContext = context.applicationContext
        prefs(appContext).edit().putBoolean(KEY_ENABLED, false).apply()
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(DebtOverdueWorker.UNIQUE_PERIODIC_WORK_NAME)
        }
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildAlarmPendingIntent(appContext))
    }

    fun syncScheduleWithPrefs(context: Context) {
        val config = getConfig(context)
        if (config.enabled) {
            scheduleDailyCheck(
                context = context,
                hour = config.hour,
                minute = config.minute,
                leadDays = config.leadDays
            )
        }
    }

    suspend fun runImmediateCheck(
        context: Context,
        smartDb: SmartDebtDatabase = SmartDebtDatabase.getInstance(context.applicationContext),
        appDb: AppDatabase = AppDatabase.getInstance(context.applicationContext),
        nowMillis: Long = System.currentTimeMillis()
    ): List<DebtDeadlineAlert> {
        val alerts = DebtDeadlineNotifier.evaluateAndNotifyFromDatabases(
            context = context,
            smartDb = smartDb,
            appDb = appDb,
            leadDays = getLeadDays(context),
            nowMillis = nowMillis
        )
        recordRunStats(context, nowMillis, alerts.size)
        return alerts
    }
}
