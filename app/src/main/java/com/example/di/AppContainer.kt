package com.example.di

import android.content.Context
import com.example.ai.AppDiagnosticsEngine
import com.example.ai.CloudAiService
import com.example.ai.LocalAccountingAnalyst
import com.example.data.io.BackupManager
import com.example.data.io.DatabaseImporter
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.dao.CustomerRecordDao
import com.example.data.local.dao.DebtDao
import com.example.data.local.dao.PaymentDao
import com.example.data.remote.AuthSessionProvider
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.FirebaseAuthSessionProvider
import com.example.data.repository.AccountingRepository

class AppContainer(
    context: Context,
    smartDbOverride: SmartDebtDatabase? = null,
    appDbOverride: AppDatabase? = null,
    authProviderOverride: AuthSessionProvider? = null
) {
    private val appContext = context.applicationContext

    val database: SmartDebtDatabase by lazy {
        smartDbOverride ?: SmartDebtDatabase.getInstance(appContext)
    }
    val appDatabase: AppDatabase by lazy {
        appDbOverride ?: AppDatabase.getInstance(appContext)
    }
    val debtDao: DebtDao by lazy {
        database.debtDao()
    }
    val paymentDao: PaymentDao by lazy {
        database.paymentDao()
    }
    val customerRecordDao: CustomerRecordDao by lazy {
        appDbOverride?.customerDao() ?: appDatabase.customerDao()
    }
    val repository: AccountingRepository by lazy {
        AccountingRepository(database)
    }
    val cloudSyncRepository: CloudSyncRepository by lazy {
        CloudSyncRepository(
            context = appContext,
            db = database,
            authProvider = authProviderOverride ?: FirebaseAuthSessionProvider(appContext)
        )
    }
    val importer: DatabaseImporter by lazy {
        DatabaseImporter(database)
    }
    val backupManager: BackupManager by lazy {
        BackupManager(database)
    }
    val localAnalyst: LocalAccountingAnalyst by lazy {
        LocalAccountingAnalyst(database)
    }
    val cloudAiService: CloudAiService by lazy {
        CloudAiService()
    }
    val diagnosticsEngine: AppDiagnosticsEngine by lazy {
        AppDiagnosticsEngine(database)
    }
}
