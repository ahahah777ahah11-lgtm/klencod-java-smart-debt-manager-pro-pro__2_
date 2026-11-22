package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.FileProvider
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.io.BackupManager
import com.example.data.local.SmartDebtDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GoogleDriveLinkState(
    val isLinked: Boolean = false,
    val accountEmail: String = "",
    val displayName: String = "",
    val dailyAutoSyncEnabled: Boolean = false,
    val lastSyncAtMillis: Long = 0L,
    val lastCustomersCount: Int = 0,
    val lastDebtsCount: Int = 0,
    val lastPaymentsCount: Int = 0,
    val lastArchivePath: String = ""
)

data class DriveSyncSnapshotResult(
    val fileName: String,
    val filePath: String,
    val syncedAtMillis: Long,
    val customersCount: Int,
    val debtsCount: Int,
    val paymentsCount: Int
)

class GoogleDriveDailySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val state = GoogleDriveSyncManager.getState(applicationContext)
        if (!state.isLinked || !state.dailyAutoSyncEnabled) {
            return Result.success()
        }
        val res = GoogleDriveSyncManager.performDriveBackupSync(
            context = applicationContext,
            db = SmartDebtDatabase.getInstance(applicationContext)
        )
        return res.fold(
            onSuccess = { snap ->
                Result.success(
                    workDataOf(
                        "customers_count" to snap.customersCount,
                        "debts_count" to snap.debtsCount,
                        "payments_count" to snap.paymentsCount
                    )
                )
            },
            onFailure = {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        )
    }
}

object GoogleDriveSyncManager {
    const val UNIQUE_DAILY_DRIVE_SYNC_WORK = "google_drive_daily_auto_sync"

    private const val PREFS_NAME = "google_drive_link_prefs"
    private const val KEY_IS_LINKED = "is_linked"
    private const val KEY_EMAIL = "account_email"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_DAILY_AUTO_SYNC = "daily_auto_sync"
    private const val KEY_LAST_SYNC_AT = "last_sync_at"
    private const val KEY_LAST_CUSTOMERS = "last_customers"
    private const val KEY_LAST_DEBTS = "last_debts"
    private const val KEY_LAST_PAYMENTS = "last_payments"
    private const val KEY_LAST_ARCHIVE_PATH = "last_archive_path"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getState(context: Context): GoogleDriveLinkState {
        val p = prefs(context)
        return GoogleDriveLinkState(
            isLinked = p.getBoolean(KEY_IS_LINKED, false),
            accountEmail = p.getString(KEY_EMAIL, "").orEmpty(),
            displayName = p.getString(KEY_DISPLAY_NAME, "").orEmpty(),
            dailyAutoSyncEnabled = p.getBoolean(KEY_DAILY_AUTO_SYNC, false),
            lastSyncAtMillis = p.getLong(KEY_LAST_SYNC_AT, 0L),
            lastCustomersCount = p.getInt(KEY_LAST_CUSTOMERS, 0),
            lastDebtsCount = p.getInt(KEY_LAST_DEBTS, 0),
            lastPaymentsCount = p.getInt(KEY_LAST_PAYMENTS, 0),
            lastArchivePath = p.getString(KEY_LAST_ARCHIVE_PATH, "").orEmpty()
        )
    }

    fun linkAccount(
        context: Context,
        email: String,
        displayName: String = "",
        enableDailyAutoSync: Boolean = true
    ): GoogleDriveLinkState {
        val cleanEmail = email.trim()
        require(cleanEmail.isNotBlank() && cleanEmail.contains("@")) {
            "يرجى إدخال بريد إلكتروني صحيح لحساب Google Drive"
        }
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") }
        prefs(context).edit()
            .putBoolean(KEY_IS_LINKED, true)
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_DISPLAY_NAME, cleanName)
            .putBoolean(KEY_DAILY_AUTO_SYNC, enableDailyAutoSync)
            .apply()

        if (enableDailyAutoSync) {
            scheduleDailyAutoSync(context)
        } else {
            cancelDailyAutoSync(context)
        }
        return getState(context)
    }

    fun unlinkAccount(context: Context): GoogleDriveLinkState {
        cancelDailyAutoSync(context)
        prefs(context).edit()
            .putBoolean(KEY_IS_LINKED, false)
            .putString(KEY_EMAIL, "")
            .putString(KEY_DISPLAY_NAME, "")
            .putBoolean(KEY_DAILY_AUTO_SYNC, false)
            .apply()
        return getState(context)
    }

    fun setDailyAutoSyncEnabled(context: Context, enabled: Boolean): GoogleDriveLinkState {
        val current = getState(context)
        val effectiveEnabled = enabled && current.isLinked
        prefs(context).edit()
            .putBoolean(KEY_DAILY_AUTO_SYNC, effectiveEnabled)
            .apply()
        if (effectiveEnabled) {
            scheduleDailyAutoSync(context)
        } else {
            cancelDailyAutoSync(context)
        }
        return getState(context)
    }

    fun syncScheduleIfLinked(context: Context) {
        val state = getState(context)
        if (state.isLinked && state.dailyAutoSyncEnabled) {
            scheduleDailyAutoSync(context)
        }
    }

    private fun scheduleDailyAutoSync(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<GoogleDriveDailySyncWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .addTag(UNIQUE_DAILY_DRIVE_SYNC_WORK)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_DAILY_DRIVE_SYNC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    private fun cancelDailyAutoSync(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_DAILY_DRIVE_SYNC_WORK)
        }
    }

    suspend fun performDriveBackupSync(
        context: Context,
        db: SmartDebtDatabase
    ): Result<DriveSyncSnapshotResult> = runCatching {
        val state = getState(context)
        require(state.isLinked) { "يرجى ربط حساب Google Drive أولاً" }

        val now = System.currentTimeMillis()
        val customersCount = db.customerDao().getAllCustomersOnce().size
        val debtsCount = db.debtDao().getAllDebtsOnce().size
        val paymentsCount = db.paymentDao().getAllPaymentsOnce().size

        val backupJson = BackupManager(db).exportBackupJson(recordHistory = true)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val fileName = "SmartDebt_DriveSync_$stamp.json"
        val backupDir = File(context.applicationContext.filesDir, "backups").apply { mkdirs() }
        val archiveFile = File(backupDir, fileName)
        archiveFile.writeText(backupJson, Charsets.UTF_8)

        prefs(context).edit()
            .putLong(KEY_LAST_SYNC_AT, now)
            .putInt(KEY_LAST_CUSTOMERS, customersCount)
            .putInt(KEY_LAST_DEBTS, debtsCount)
            .putInt(KEY_LAST_PAYMENTS, paymentsCount)
            .putString(KEY_LAST_ARCHIVE_PATH, archiveFile.absolutePath)
            .apply()

        DriveSyncSnapshotResult(
            fileName = fileName,
            filePath = archiveFile.absolutePath,
            syncedAtMillis = now,
            customersCount = customersCount,
            debtsCount = debtsCount,
            paymentsCount = paymentsCount
        )
    }

    fun launchSaveToGoogleDriveIntent(context: Context, archiveFile: File) {
        if (!archiveFile.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archiveFile
        )
        val driveIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية - مدير الديون الذكي")
            setPackage("com.google.android.apps.docs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedDrive = runCatching {
            context.startActivity(driveIntent)
            true
        }.getOrDefault(false)

        if (!launchedDrive) {
            val chooser = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية - مدير الديون الذكي")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "حفظ النسخة في Google Drive"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(chooser) }
        }
    }
}
