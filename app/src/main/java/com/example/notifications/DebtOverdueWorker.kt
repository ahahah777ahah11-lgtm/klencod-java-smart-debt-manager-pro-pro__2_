package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf

class DebtOverdueWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val leadDays = inputData.getInt(
                KEY_LEAD_DAYS,
                DebtDeadlineScheduler.getLeadDays(applicationContext)
            ).coerceIn(1, 30)

            val alerts = DebtDeadlineNotifier.evaluateAndNotifyFromDatabases(
                context = applicationContext,
                leadDays = leadDays,
                nowMillis = System.currentTimeMillis()
            )
            DebtDeadlineScheduler.recordRunStats(
                context = applicationContext,
                runAtMillis = System.currentTimeMillis(),
                alertCount = alerts.size
            )
            Result.success(
                workDataOf(OUTPUT_ALERT_COUNT to alerts.size)
            )
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "debt_overdue_periodic_work"
        const val UNIQUE_IMMEDIATE_WORK_NAME = "debt_overdue_immediate_work"
        const val KEY_LEAD_DAYS = "lead_days"
        const val OUTPUT_ALERT_COUNT = "alert_count"
    }
}
