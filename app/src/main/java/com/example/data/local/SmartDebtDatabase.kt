package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AccountingDao
import com.example.data.local.dao.CustomerDao
import com.example.data.local.dao.DebtDao
import com.example.data.local.dao.OperationsDao
import com.example.data.local.dao.PaymentDao
import com.example.data.local.dao.TransferDao
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupHistoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.Debt
import com.example.data.local.entity.ImportHistoryEntity
import com.example.data.local.entity.Payment
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.SmsLogEntity
import com.example.data.local.entity.SmsTemplateEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransferAllocationEntity
import com.example.data.local.entity.TransferCompanyEntity
import com.example.data.local.entity.TransferEntity
import com.example.domain.MessageTemplatesCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CustomerEntity::class,
        TransactionEntity::class,
        TransferEntity::class,
        TransferAllocationEntity::class,
        TransferCompanyEntity::class,
        ReminderEntity::class,
        SmsTemplateEntity::class,
        SmsLogEntity::class,
        ImportHistoryEntity::class,
        AuditLogEntity::class,
        AppSettingsEntity::class,
        BackupHistoryEntity::class,
        Debt::class,
        Payment::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class SmartDebtDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun accountingDao(): AccountingDao
    abstract fun transferDao(): TransferDao
    abstract fun operationsDao(): OperationsDao
    abstract fun debtDao(): DebtDao
    abstract fun paymentDao(): PaymentDao

    companion object {
        const val DATABASE_NAME = "smart_debt_manager.db"
        const val CURRENT_SCHEMA_VERSION = 4

        // Preserves all financial records for future schema upgrades
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `dueDate` INTEGER,
                        `status` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_customerName` ON `debts` (`customerName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_status` ON `debts` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_dueDate` ON `debts` (`dueDate`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `customPrimaryColorHex` TEXT NOT NULL DEFAULT '#103B59'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `iconTintPreset` TEXT NOT NULL DEFAULT 'MATCH_THEME'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `appIconVariantId` TEXT NOT NULL DEFAULT 'DEFAULT'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `cardCornerStyle` TEXT NOT NULL DEFAULT 'ROUNDED'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `compactDensity` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindAllEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindScope` TEXT NOT NULL DEFAULT 'ALL_DEBTORS'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindIntervalDays` INTEGER NOT NULL DEFAULT 7")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindHour` INTEGER NOT NULL DEFAULT 9")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindMinute` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoRemindChannel` TEXT NOT NULL DEFAULT 'SMS'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `preferredYemenCurrencyRateSar` REAL NOT NULL DEFAULT 430.0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `preferredYemenCurrencyRateUsd` REAL NOT NULL DEFAULT 1620.0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `debtId` INTEGER,
                        `customerId` INTEGER,
                        `customerName` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `paymentDate` INTEGER NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_debtId` ON `payments` (`debtId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_customerId` ON `payments` (`customerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_customerName` ON `payments` (`customerName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_paymentDate` ON `payments` (`paymentDate`)")
            }
        }

        @Volatile
        private var INSTANCE: SmartDebtDatabase? = null

        fun getInstance(context: Context): SmartDebtDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { db ->
                    INSTANCE = db
                }
            }
        }

        private fun buildDatabase(context: Context): SmartDebtDatabase {
            return Room.databaseBuilder(
                context,
                SmartDebtDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedReferenceConfiguration(getInstance(context))
                        }
                    }
                })
                .build()
        }

        /**
         * Seeds ONLY system reference configuration (default transfer companies,
         * default SMS templates, and default AppSettings). Never seeds fake customers
         * or fake financial records in production.
         */
        suspend fun seedReferenceConfiguration(db: SmartDebtDatabase) {
            val transferDao = db.transferDao()
            val opsDao = db.operationsDao()

            if (opsDao.getAppSettingsOnce() == null) {
                opsDao.upsertAppSettings(AppSettingsEntity())
            }

            val defaultCompanies = listOf(
                TransferCompanyEntity(
                    name = "النجم (Al Najm)",
                    normalizedKey = "al_najm",
                    isDefault = true
                ),
                TransferCompanyEntity(
                    name = "الامتياز إكسبرس (Al Imtiyaz Express)",
                    normalizedKey = "al_imtiyaz_express",
                    isDefault = true
                ),
                TransferCompanyEntity(
                    name = "دادية (Dadiah)",
                    normalizedKey = "dadiah",
                    isDefault = true
                ),
                TransferCompanyEntity(
                    name = "الأقوى موني (Al Akoua Money)",
                    normalizedKey = "al_akoua_money",
                    isDefault = true
                ),
                TransferCompanyEntity(
                    name = "HP",
                    normalizedKey = "hp",
                    isDefault = true
                )
            )
            defaultCompanies.forEach { transferDao.insertCompanyIgnore(it) }

            val defaultTemplates = MessageTemplatesCatalog.variedDefaultTemplates
            defaultTemplates.forEach { opsDao.insertSmsTemplateIgnore(it) }
        }
    }
}
