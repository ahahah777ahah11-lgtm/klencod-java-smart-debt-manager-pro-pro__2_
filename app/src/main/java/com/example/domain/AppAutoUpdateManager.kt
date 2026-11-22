package com.example.domain

import android.content.Context
import android.content.SharedPreferences
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.BuildConfig
import com.example.data.io.ImportAutoFixer
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.DebtStatuses
import com.example.data.remote.GoogleDriveSyncManager
import com.example.notifications.DebtDeadlineScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

data class AppAutoUpdateState(
    val autoUpdateEnabled: Boolean = true,
    val autoFixImportErrorsEnabled: Boolean = true,
    val installedVersionName: String = BuildConfig.VERSION_NAME,
    val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    val dataCatalogVersion: Int = AppAutoUpdateManager.CURRENT_CATALOG_VERSION,
    val lastAutoUpdateAtMillis: Long = 0L,
    val lastUpdateSummary: String = "التحديثات التلقائية مفعّلة داخل التطبيق",
    val lastRepairedRecordsCount: Int = 0,
    val isUpdating: Boolean = false
)

data class AppAutoUpdateReport(
    val syncedCatalogVersion: Int,
    val addedProvidersCount: Int,
    val addedTemplatesCount: Int,
    val autoUpdatedDebtsStatusCount: Int,
    val trimmedCustomersCount: Int,
    val summaryAr: String
) {
    val totalUpdatesApplied: Int
        get() = addedProvidersCount + addedTemplatesCount + autoUpdatedDebtsStatusCount + trimmedCustomersCount
}

class AppAutoUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!AppAutoUpdateManager.isAutoUpdateEnabled(applicationContext)) {
            return Result.success()
        }
        val db = SmartDebtDatabase.getInstance(applicationContext)
        val res = AppAutoUpdateManager.runAutomaticUpdateCycle(
            context = applicationContext,
            db = db,
            reason = "WORK_MANAGER"
        )
        return res.fold(
            onSuccess = { report ->
                Result.success(
                    workDataOf(
                        "catalog_version" to report.syncedCatalogVersion,
                        "updates_applied" to report.totalUpdatesApplied
                    )
                )
            },
            onFailure = {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        )
    }
}

object AppAutoUpdateManager {
    const val CURRENT_CATALOG_VERSION = 5
    const val UNIQUE_AUTO_UPDATE_WORK = "smart_debt_in_app_auto_update"

    private const val PREFS_NAME = "smart_debt_auto_update_prefs"
    private const val KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled"
    private const val KEY_AUTO_FIX_IMPORT = "auto_fix_import_errors"
    private const val KEY_CATALOG_VERSION = "catalog_version"
    private const val KEY_LAST_UPDATE_AT = "last_update_at"
    private const val KEY_LAST_SUMMARY = "last_summary"
    private const val KEY_LAST_REPAIRED = "last_repaired_count"

    private val _state = MutableStateFlow(AppAutoUpdateState())
    val state: StateFlow<AppAutoUpdateState> = _state.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refreshStateFromPrefs(context: Context): AppAutoUpdateState {
        val p = prefs(context)
        val loaded = AppAutoUpdateState(
            autoUpdateEnabled = p.getBoolean(KEY_AUTO_UPDATE_ENABLED, true),
            autoFixImportErrorsEnabled = p.getBoolean(KEY_AUTO_FIX_IMPORT, true),
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE,
            dataCatalogVersion = p.getInt(KEY_CATALOG_VERSION, CURRENT_CATALOG_VERSION),
            lastAutoUpdateAtMillis = p.getLong(KEY_LAST_UPDATE_AT, 0L),
            lastUpdateSummary = p.getString(KEY_LAST_SUMMARY, null)
                ?: "التحديثات التلقائية مفعّلة (الإصدار ${BuildConfig.VERSION_NAME})",
            lastRepairedRecordsCount = p.getInt(KEY_LAST_REPAIRED, 0),
            isUpdating = _state.value.isUpdating
        )
        _state.value = loaded
        return loaded
    }

    fun isAutoUpdateEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_UPDATE_ENABLED, true)

    fun isAutoFixImportEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_FIX_IMPORT, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean): AppAutoUpdateState {
        prefs(context).edit().putBoolean(KEY_AUTO_UPDATE_ENABLED, enabled).apply()
        if (enabled) {
            scheduleAutomaticUpdates(context)
        } else {
            cancelAutomaticUpdates(context)
        }
        return refreshStateFromPrefs(context)
    }

    fun setAutoFixImportErrorsEnabled(context: Context, enabled: Boolean): AppAutoUpdateState {
        prefs(context).edit().putBoolean(KEY_AUTO_FIX_IMPORT, enabled).apply()
        return refreshStateFromPrefs(context)
    }

    fun scheduleAutomaticUpdates(context: Context) {
        if (!isAutoUpdateEnabled(context)) return
        runCatching {
            val request = PeriodicWorkRequestBuilder<AppAutoUpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                .addTag(UNIQUE_AUTO_UPDATE_WORK)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_AUTO_UPDATE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun cancelAutomaticUpdates(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_AUTO_UPDATE_WORK)
        }
    }

    /**
     * Automatically updates reference catalogs, heals database consistency,
     * refreshes overdue debt states, and syncs schedules in background/startup/post-import.
     */
    suspend fun runAutomaticUpdateCycle(
        context: Context?,
        db: SmartDebtDatabase,
        reason: String = "AUTO"
    ): Result<AppAutoUpdateReport> = runCatching {
        context?.let { refreshStateFromPrefs(it) }
        _state.value = _state.value.copy(isUpdating = true)

        val now = System.currentTimeMillis()
        var addedProviders = 0
        var addedTemplates = 0
        var updatedDebtsCount = 0
        var trimmedCustomersCount = 0

        try {
            // 1. Ensure reference defaults & any newly added templates
            val existingTemplateNames = db.operationsDao().getAllSmsTemplatesOnce().map { it.name }.toSet()
            MessageTemplatesCatalog.variedDefaultTemplates.forEach { tpl ->
                if (tpl.name !in existingTemplateNames) {
                    val inserted = db.operationsDao().insertSmsTemplateIgnore(tpl)
                    if (inserted > 0) addedTemplates++
                }
            }

            // 2. Auto-sync Yemeni financial providers without touching customized existing companies
            val existingCompanyKeys = db.transferDao().getAllCompaniesOnce().map { it.normalizedKey }.toSet()
            YemenFinanceDirectory.allProviders.forEach { provider ->
                if (provider.normalizedKey !in existingCompanyKeys) {
                    val inserted = db.transferDao().insertCompanyIgnore(provider.toTransferCompanyEntity(isActive = true))
                    if (inserted > 0) addedProviders++
                }
            }

            // 3. Auto-update overdue debt statuses from dueDate
            val allDebts = db.debtDao().getAllDebtsOnce()
            allDebts.forEach { debt ->
                if (debt.status != DebtStatuses.PAID &&
                    debt.status != DebtStatuses.OVERDUE &&
                    debt.dueDate != null &&
                    debt.dueDate < now
                ) {
                    db.debtDao().updateDebt(debt.copy(status = DebtStatuses.OVERDUE))
                    updatedDebtsCount++
                }
            }

            // 4. Auto-clean malformed spaces / Arabic digits in customer records
            val customers = db.customerDao().getAllCustomersOnce()
            customers.forEach { cust ->
                val cleanName = cust.fullName.replace(Regex("\\s+"), " ").trim()
                val cleanPhone = ImportAutoFixer.autoFixPhoneValue(cust.phoneNumber)
                val updatedPhone = if (cleanPhone.isNotBlank() && cleanPhone != cust.phoneNumber) cleanPhone else cust.phoneNumber
                if (cleanName != cust.fullName || updatedPhone != cust.phoneNumber) {
                    db.customerDao().updateCustomer(
                        cust.copy(
                            fullName = cleanName.ifBlank { cust.fullName },
                            phoneNumber = updatedPhone,
                            updatedAt = now
                        )
                    )
                    trimmedCustomersCount++
                }
            }

            // 5. Refresh notifications & Drive sync schedules
            if (context != null) {
                DebtDeadlineScheduler.syncScheduleWithPrefs(context)
                GoogleDriveSyncManager.syncScheduleIfLinked(context)
            }

            val totalChanges = addedProviders + addedTemplates + updatedDebtsCount + trimmedCustomersCount
            val summary = if (totalChanges > 0) {
                "تم التحديث التلقائي ($reason): +$addedProviders جهة مالية، +$addedTemplates قالب، تحديث $updatedDebtsCount دين متأخر، إصلاح $trimmedCustomersCount عميل"
            } else {
                "النظام محدّث تلقائياً بالكامل (الكتالوج v$CURRENT_CATALOG_VERSION • الإصدار ${BuildConfig.VERSION_NAME})"
            }

            db.operationsDao().insertAuditLog(
                AuditLogEntity(
                    action = "AUTO_APP_UPDATE",
                    entityType = "SYSTEM",
                    details = summary
                )
            )

            context?.let {
                prefs(it).edit()
                    .putInt(KEY_CATALOG_VERSION, CURRENT_CATALOG_VERSION)
                    .putLong(KEY_LAST_UPDATE_AT, now)
                    .putString(KEY_LAST_SUMMARY, summary)
                    .putInt(KEY_LAST_REPAIRED, updatedDebtsCount + trimmedCustomersCount)
                    .apply()
            }

            _state.value = _state.value.copy(
                dataCatalogVersion = CURRENT_CATALOG_VERSION,
                lastAutoUpdateAtMillis = now,
                lastUpdateSummary = summary,
                lastRepairedRecordsCount = updatedDebtsCount + trimmedCustomersCount,
                isUpdating = false
            )

            AppAutoUpdateReport(
                syncedCatalogVersion = CURRENT_CATALOG_VERSION,
                addedProvidersCount = addedProviders,
                addedTemplatesCount = addedTemplates,
                autoUpdatedDebtsStatusCount = updatedDebtsCount,
                trimmedCustomersCount = trimmedCustomersCount,
                summaryAr = summary
            )
        } finally {
            _state.value = _state.value.copy(isUpdating = false)
        }
    }
}
