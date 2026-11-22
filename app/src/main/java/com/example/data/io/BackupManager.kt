package com.example.data.io

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.AllocationType
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupHistoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.ReminderStatus
import com.example.data.local.entity.SmsLogEntity
import com.example.data.local.entity.SmsTemplateEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferAllocationEntity
import com.example.data.local.entity.TransferCompanyEntity
import com.example.data.local.entity.TransferEntity
import com.example.data.local.entity.TransferStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BackupPayload(
    val schemaVersion: Int = SmartDebtDatabase.CURRENT_SCHEMA_VERSION,
    val appId: String = "com.smartdebt.app",
    val exportedAt: Long = System.currentTimeMillis(),
    val customers: List<BackupCustomer> = emptyList(),
    val transactions: List<BackupTransaction> = emptyList(),
    val transfers: List<BackupTransfer> = emptyList(),
    val transferAllocations: List<BackupAllocation> = emptyList(),
    val transferCompanies: List<BackupCompany> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
    val smsTemplates: List<BackupTemplate> = emptyList(),
    val smsLogs: List<BackupSmsLog> = emptyList(),
    val auditLogs: List<BackupAuditLog> = emptyList(),
    val settings: BackupSettings? = null
)

@Serializable
data class BackupCustomer(
    val id: Long,
    val accountNumber: String,
    val fullName: String,
    val phoneNumber: String,
    val alternativePhone: String = "",
    val address: String = "",
    val notes: String = "",
    val status: String = CustomerStatus.ACTIVE.name,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupTransaction(
    val id: Long,
    val customerId: Long,
    val type: String,
    val amount: Double,
    val signedImpact: Double,
    val currency: String = "ريال",
    val title: String,
    val notes: String = "",
    val transactionDate: Long,
    val dueDate: Long? = null,
    val linkedTransferId: Long? = null,
    val reversesTransactionId: Long? = null,
    val idempotencyKey: String? = null,
    val isReversed: Boolean = false,
    val createdAt: Long
)

@Serializable
data class BackupTransfer(
    val id: Long,
    val companyId: Long? = null,
    val companyName: String,
    val referenceNumber: String,
    val normalizedCompanyKey: String,
    val normalizedReferenceKey: String,
    val senderName: String = "",
    val senderPhone: String = "",
    val receiverName: String = "",
    val receiverPhone: String = "",
    val customerId: Long? = null,
    val originalAmount: Double,
    val currency: String = "ريال",
    val transferFees: Double = 0.0,
    val netAmount: Double,
    val customerPaymentAmount: Double,
    val transferDate: Long,
    val receiptNumber: String = "",
    val notes: String = "",
    val status: String,
    val linkedPaymentTransactionId: Long? = null,
    val matchConfidence: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupAllocation(
    val id: Long,
    val transferId: Long,
    val paymentTransactionId: Long,
    val debtTransactionId: Long? = null,
    val allocatedAmount: Double,
    val allocationType: String,
    val createdAt: Long
)

@Serializable
data class BackupCompany(
    val id: Long,
    val name: String,
    val normalizedKey: String,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val defaultFeePolicy: String = "COMPANY_SEPARATE",
    val notes: String = ""
)

@Serializable
data class BackupReminder(
    val id: Long,
    val customerId: Long,
    val title: String,
    val message: String,
    val dueDate: Long,
    val channel: String = "SMS",
    val status: String = ReminderStatus.PENDING.name,
    val createdAt: Long
)

@Serializable
data class BackupTemplate(
    val id: Long,
    val name: String,
    val body: String,
    val category: String = "REMINDER",
    val isDefault: Boolean = false,
    val updatedAt: Long
)

@Serializable
data class BackupSmsLog(
    val id: Long,
    val customerId: Long? = null,
    val customerName: String,
    val phoneNumber: String,
    val channel: String = "SMS",
    val messageBody: String,
    val status: String,
    val createdAt: Long
)

@Serializable
data class BackupAuditLog(
    val id: Long,
    val action: String,
    val entityType: String,
    val entityId: Long? = null,
    val details: String,
    val createdAt: Long
)

@Serializable
data class BackupSettings(
    val storeName: String = "متجري المحاسبي",
    val contactPhone: String = "",
    val defaultCurrency: String = "ريال",
    val allowCustomerCreditBalance: Boolean = true,
    val requireConfirmationForOverpayment: Boolean = true,
    val deductTransferFeesFromCustomer: Boolean = false,
    val autoAllocateOldestDebts: Boolean = true,
    val themeMode: String = "SYSTEM",
    val colorSchemePreset: String = "NAVY_OFFICIAL",
    val fontFamilyPreset: String = "CAIRO",
    val fontScaleMultiplier: Float = 1.0f,
    val cloudAiEnabled: Boolean = false,
    val cloudAiConsentGranted: Boolean = false,
    val shareNamesWithCloudAi: Boolean = false,
    val customPrimaryColorHex: String = "#103B59",
    val iconTintPreset: String = "MATCH_THEME",
    val appIconVariantId: String = "DEFAULT",
    val cardCornerStyle: String = "ROUNDED",
    val compactDensity: Boolean = false,
    val autoRemindAllEnabled: Boolean = false,
    val autoRemindScope: String = "ALL_DEBTORS",
    val autoRemindIntervalDays: Int = 7,
    val autoRemindHour: Int = 9,
    val autoRemindMinute: Int = 0,
    val autoRemindChannel: String = "SMS",
    val preferredYemenCurrencyRateSar: Double = 430.0,
    val preferredYemenCurrencyRateUsd: Double = 1620.0
)

data class BackupPreview(
    val isValid: Boolean,
    val schemaVersion: Int,
    val exportedAt: Long,
    val customersCount: Int,
    val transactionsCount: Int,
    val transfersCount: Int,
    val allocationsCount: Int,
    val remindersCount: Int,
    val templatesCount: Int,
    val warnings: List<String>,
    val errorMessage: String? = null
)

class BackupManager(private val db: SmartDebtDatabase) {

    companion object {
        const val DEFAULT_BACKUP_FILENAME = "SmartDebtManager-backup.json"
    }

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportBackupJson(recordHistory: Boolean = true): String {
        val customers = db.customerDao().getAllCustomersOnce()
        val transactions = db.accountingDao().getAllTransactionsOnce()
        val transfers = db.transferDao().getAllTransfersOnce()
        val allocations = db.transferDao().getAllAllocationsOnce()
        val companies = db.transferDao().getAllCompaniesOnce()
        val reminders = db.operationsDao().getAllRemindersOnce()
        val templates = db.operationsDao().getAllSmsTemplatesOnce()
        val smsLogs = db.operationsDao().getAllSmsLogsOnce()
        val auditLogs = db.operationsDao().getAllAuditLogsOnce()
        val settings = db.operationsDao().getAppSettingsOnce()

        val payload = BackupPayload(
            schemaVersion = SmartDebtDatabase.CURRENT_SCHEMA_VERSION,
            exportedAt = System.currentTimeMillis(),
            customers = customers.map {
                BackupCustomer(
                    id = it.id,
                    accountNumber = it.accountNumber,
                    fullName = it.fullName,
                    phoneNumber = it.phoneNumber,
                    alternativePhone = it.alternativePhone,
                    address = it.address,
                    notes = it.notes,
                    status = it.status.name,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            },
            transactions = transactions.map {
                BackupTransaction(
                    id = it.id,
                    customerId = it.customerId,
                    type = it.type.name,
                    amount = it.amount,
                    signedImpact = it.signedImpact,
                    currency = it.currency,
                    title = it.title,
                    notes = it.notes,
                    transactionDate = it.transactionDate,
                    dueDate = it.dueDate,
                    linkedTransferId = it.linkedTransferId,
                    reversesTransactionId = it.reversesTransactionId,
                    idempotencyKey = it.idempotencyKey,
                    isReversed = it.isReversed,
                    createdAt = it.createdAt
                )
            },
            transfers = transfers.map {
                BackupTransfer(
                    id = it.id,
                    companyId = it.companyId,
                    companyName = it.companyName,
                    referenceNumber = it.referenceNumber,
                    normalizedCompanyKey = it.normalizedCompanyKey,
                    normalizedReferenceKey = it.normalizedReferenceKey,
                    senderName = it.senderName,
                    senderPhone = it.senderPhone,
                    receiverName = it.receiverName,
                    receiverPhone = it.receiverPhone,
                    customerId = it.customerId,
                    originalAmount = it.originalAmount,
                    currency = it.currency,
                    transferFees = it.transferFees,
                    netAmount = it.netAmount,
                    customerPaymentAmount = it.customerPaymentAmount,
                    transferDate = it.transferDate,
                    receiptNumber = it.receiptNumber,
                    notes = it.notes,
                    status = it.status.name,
                    linkedPaymentTransactionId = it.linkedPaymentTransactionId,
                    matchConfidence = it.matchConfidence,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            },
            transferAllocations = allocations.map {
                BackupAllocation(
                    id = it.id,
                    transferId = it.transferId,
                    paymentTransactionId = it.paymentTransactionId,
                    debtTransactionId = it.debtTransactionId,
                    allocatedAmount = it.allocatedAmount,
                    allocationType = it.allocationType.name,
                    createdAt = it.createdAt
                )
            },
            transferCompanies = companies.map {
                BackupCompany(
                    id = it.id,
                    name = it.name,
                    normalizedKey = it.normalizedKey,
                    isDefault = it.isDefault,
                    isActive = it.isActive,
                    defaultFeePolicy = it.defaultFeePolicy,
                    notes = it.notes
                )
            },
            reminders = reminders.map {
                BackupReminder(
                    id = it.id,
                    customerId = it.customerId,
                    title = it.title,
                    message = it.message,
                    dueDate = it.dueDate,
                    channel = it.channel,
                    status = it.status.name,
                    createdAt = it.createdAt
                )
            },
            smsTemplates = templates.map {
                BackupTemplate(
                    id = it.id,
                    name = it.name,
                    body = it.body,
                    category = it.category,
                    isDefault = it.isDefault,
                    updatedAt = it.updatedAt
                )
            },
            smsLogs = smsLogs.map {
                BackupSmsLog(
                    id = it.id,
                    customerId = it.customerId,
                    customerName = it.customerName,
                    phoneNumber = it.phoneNumber,
                    channel = it.channel,
                    messageBody = it.messageBody,
                    status = it.status,
                    createdAt = it.createdAt
                )
            },
            auditLogs = auditLogs.map {
                BackupAuditLog(
                    id = it.id,
                    action = it.action,
                    entityType = it.entityType,
                    entityId = it.entityId,
                    details = it.details,
                    createdAt = it.createdAt
                )
            },
            settings = settings?.let {
                BackupSettings(
                    storeName = it.storeName,
                    contactPhone = it.contactPhone,
                    defaultCurrency = it.defaultCurrency,
                    allowCustomerCreditBalance = it.allowCustomerCreditBalance,
                    requireConfirmationForOverpayment = it.requireConfirmationForOverpayment,
                    deductTransferFeesFromCustomer = it.deductTransferFeesFromCustomer,
                    autoAllocateOldestDebts = it.autoAllocateOldestDebts,
                    themeMode = it.themeMode,
                    colorSchemePreset = it.colorSchemePreset,
                    fontFamilyPreset = it.fontFamilyPreset,
                    fontScaleMultiplier = it.fontScaleMultiplier,
                    cloudAiEnabled = it.cloudAiEnabled,
                    cloudAiConsentGranted = it.cloudAiConsentGranted,
                    shareNamesWithCloudAi = it.shareNamesWithCloudAi,
                    customPrimaryColorHex = it.customPrimaryColorHex,
                    iconTintPreset = it.iconTintPreset,
                    appIconVariantId = it.appIconVariantId,
                    cardCornerStyle = it.cardCornerStyle,
                    compactDensity = it.compactDensity,
                    autoRemindAllEnabled = it.autoRemindAllEnabled,
                    autoRemindScope = it.autoRemindScope,
                    autoRemindIntervalDays = it.autoRemindIntervalDays,
                    autoRemindHour = it.autoRemindHour,
                    autoRemindMinute = it.autoRemindMinute,
                    autoRemindChannel = it.autoRemindChannel,
                    preferredYemenCurrencyRateSar = it.preferredYemenCurrencyRateSar,
                    preferredYemenCurrencyRateUsd = it.preferredYemenCurrencyRateUsd
                )
            }
        )

        if (recordHistory) {
            db.operationsDao().insertBackupHistory(
                BackupHistoryEntity(
                    fileName = DEFAULT_BACKUP_FILENAME,
                    operationType = "EXPORT_BACKUP",
                    customersCount = customers.size,
                    transactionsCount = transactions.size,
                    transfersCount = transfers.size,
                    status = "SUCCESS",
                    notes = "تصدير نسخة احتياطية كاملة بصيغة JSON"
                )
            )
        }
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    fun validateAndPreviewBackup(jsonContent: String): BackupPreview {
        return try {
            val payload = json.decodeFromString(BackupPayload.serializer(), jsonContent)
            val warnings = mutableListOf<String>()

            if (payload.schemaVersion > SmartDebtDatabase.CURRENT_SCHEMA_VERSION) {
                return BackupPreview(
                    isValid = false,
                    schemaVersion = payload.schemaVersion,
                    exportedAt = payload.exportedAt,
                    customersCount = payload.customers.size,
                    transactionsCount = payload.transactions.size,
                    transfersCount = payload.transfers.size,
                    allocationsCount = payload.transferAllocations.size,
                    remindersCount = payload.reminders.size,
                    templatesCount = payload.smsTemplates.size,
                    warnings = emptyList(),
                    errorMessage = "إصدار مخطط النسخة الاحتياطية (${payload.schemaVersion}) أحدث من إصدار التطبيق الحالي"
                )
            }
            if (payload.schemaVersion < SmartDebtDatabase.CURRENT_SCHEMA_VERSION) {
                warnings.add("سيتم تطبيق ترقية تلقائية للمخطط من الإصدار ${payload.schemaVersion} إلى ${SmartDebtDatabase.CURRENT_SCHEMA_VERSION}")
            }

            val customerIds = payload.customers.map { it.id }.toSet()
            val orphanTx = payload.transactions.count { it.customerId !in customerIds }
            if (orphanTx > 0) {
                warnings.add("تم اكتشاف $orphanTx معاملة بدون عميل مطابق وسيتم تخطيها لحماية سلامة البيانات")
            }

            BackupPreview(
                isValid = true,
                schemaVersion = payload.schemaVersion,
                exportedAt = payload.exportedAt,
                customersCount = payload.customers.size,
                transactionsCount = payload.transactions.size,
                transfersCount = payload.transfers.size,
                allocationsCount = payload.transferAllocations.size,
                remindersCount = payload.reminders.size,
                templatesCount = payload.smsTemplates.size,
                warnings = warnings
            )
        } catch (e: Exception) {
            BackupPreview(
                isValid = false,
                schemaVersion = 0,
                exportedAt = 0L,
                customersCount = 0,
                transactionsCount = 0,
                transfersCount = 0,
                allocationsCount = 0,
                remindersCount = 0,
                templatesCount = 0,
                warnings = emptyList(),
                errorMessage = "ملف النسخة الاحتياطية غير صالح أو تالف: ${e.localizedMessage ?: "خطأ قراءة JSON"}"
            )
        }
    }

    suspend fun restoreBackup(
        context: Context?,
        jsonContent: String,
        sourceFileName: String
    ): Result<BackupPreview> = runCatching {
        val preview = validateAndPreviewBackup(jsonContent)
        require(preview.isValid) { preview.errorMessage ?: "ملف النسخة الاحتياطية غير صالح" }

        val payload = json.decodeFromString(BackupPayload.serializer(), jsonContent)

        // Step 1: Automatic pre-restore safety backup before modifying database
        val safetyJson = exportBackupJson(recordHistory = false)
        if (context != null) {
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            val safetyFile = File(backupDir, "pre_restore_${System.currentTimeMillis()}_$DEFAULT_BACKUP_FILENAME")
            safetyFile.writeText(safetyJson, Charsets.UTF_8)
        }
        db.operationsDao().insertBackupHistory(
            BackupHistoryEntity(
                fileName = "pre_restore_$DEFAULT_BACKUP_FILENAME",
                operationType = "AUTO_PRE_RESTORE_BACKUP",
                customersCount = db.customerDao().getAllCustomersOnce().size,
                transactionsCount = db.accountingDao().getAllTransactionsOnce().size,
                transfersCount = db.transferDao().getAllTransfersOnce().size,
                status = "SUCCESS",
                notes = "نسخة أمان تلقائية قبل الاستعادة من $sourceFileName"
            )
        )

        // Step 2: Atomic transactional restore in FK-safe order
        val validCustomerIds = payload.customers.map { it.id }.toSet()
        val validTransactions = payload.transactions.filter { it.customerId in validCustomerIds }
        val validTxIds = validTransactions.map { it.id }.toSet()
        val validCompanies = payload.transferCompanies
        val validCompanyIds = validCompanies.map { it.id }.toSet()
        val validTransfers = payload.transfers.map { tr ->
            tr.copy(
                companyId = tr.companyId?.takeIf { it in validCompanyIds },
                customerId = tr.customerId?.takeIf { it in validCustomerIds }
            )
        }
        val validTransferIds = validTransfers.map { it.id }.toSet()
        val validAllocations = payload.transferAllocations.filter {
            it.transferId in validTransferIds && it.paymentTransactionId in validTxIds
        }

        db.withTransaction {
            // Clear child tables before parent tables
            db.transferDao().deleteAllAllocations()
            db.operationsDao().deleteAllReminders()
            db.operationsDao().deleteAllSmsLogs()
            db.transferDao().deleteAllTransfers()
            db.accountingDao().deleteAll()
            db.customerDao().deleteAll()
            db.transferDao().deleteAllCompanies()
            db.operationsDao().deleteAllTemplates()
            db.operationsDao().deleteAllAuditLogs()

            // Restore parent tables first
            if (validCompanies.isNotEmpty()) {
                db.transferDao().insertAllCompaniesReplace(
                    validCompanies.map {
                        TransferCompanyEntity(
                            id = it.id,
                            name = it.name,
                            normalizedKey = it.normalizedKey,
                            isDefault = it.isDefault,
                            isActive = it.isActive,
                            defaultFeePolicy = it.defaultFeePolicy,
                            notes = it.notes
                        )
                    }
                )
            }

            if (payload.customers.isNotEmpty()) {
                db.customerDao().insertAllReplace(
                    payload.customers.map {
                        CustomerEntity(
                            id = it.id,
                            accountNumber = it.accountNumber,
                            fullName = it.fullName,
                            phoneNumber = it.phoneNumber,
                            alternativePhone = it.alternativePhone,
                            address = it.address,
                            notes = it.notes,
                            status = runCatching { CustomerStatus.valueOf(it.status) }.getOrDefault(CustomerStatus.ACTIVE),
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt
                        )
                    }
                )
            }

            // Order transactions so originals precede reversals (FK self-reference)
            val orderedTx = validTransactions.sortedBy { it.reversesTransactionId != null }
            if (orderedTx.isNotEmpty()) {
                db.accountingDao().insertAllReplace(
                    orderedTx.map {
                        TransactionEntity(
                            id = it.id,
                            customerId = it.customerId,
                            type = runCatching { TransactionType.valueOf(it.type) }.getOrDefault(TransactionType.DEBT),
                            amount = it.amount,
                            signedImpact = it.signedImpact,
                            currency = it.currency,
                            title = it.title,
                            notes = it.notes,
                            transactionDate = it.transactionDate,
                            dueDate = it.dueDate,
                            linkedTransferId = it.linkedTransferId,
                            reversesTransactionId = it.reversesTransactionId?.takeIf { revId -> revId in validTxIds },
                            idempotencyKey = it.idempotencyKey,
                            isReversed = it.isReversed,
                            createdAt = it.createdAt
                        )
                    }
                )
            }

            if (validTransfers.isNotEmpty()) {
                db.transferDao().insertAllTransfersReplace(
                    validTransfers.map {
                        TransferEntity(
                            id = it.id,
                            companyId = it.companyId,
                            companyName = it.companyName,
                            referenceNumber = it.referenceNumber,
                            normalizedCompanyKey = it.normalizedCompanyKey,
                            normalizedReferenceKey = it.normalizedReferenceKey,
                            senderName = it.senderName,
                            senderPhone = it.senderPhone,
                            receiverName = it.receiverName,
                            receiverPhone = it.receiverPhone,
                            customerId = it.customerId,
                            originalAmount = it.originalAmount,
                            currency = it.currency,
                            transferFees = it.transferFees,
                            netAmount = it.netAmount,
                            customerPaymentAmount = it.customerPaymentAmount,
                            transferDate = it.transferDate,
                            receiptNumber = it.receiptNumber,
                            notes = it.notes,
                            status = runCatching { TransferStatus.valueOf(it.status) }.getOrDefault(TransferStatus.NEW),
                            linkedPaymentTransactionId = it.linkedPaymentTransactionId,
                            matchConfidence = it.matchConfidence,
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt
                        )
                    }
                )
            }

            if (validAllocations.isNotEmpty()) {
                db.transferDao().insertAllocations(
                    validAllocations.map {
                        TransferAllocationEntity(
                            id = it.id,
                            transferId = it.transferId,
                            paymentTransactionId = it.paymentTransactionId,
                            debtTransactionId = it.debtTransactionId?.takeIf { d -> d in validTxIds },
                            allocatedAmount = it.allocatedAmount,
                            allocationType = runCatching { AllocationType.valueOf(it.allocationType) }.getOrDefault(AllocationType.AUTO_FIFO),
                            createdAt = it.createdAt
                        )
                    }
                )
            }

            val validReminders = payload.reminders.filter { it.customerId in validCustomerIds }
            if (validReminders.isNotEmpty()) {
                db.operationsDao().insertAllRemindersReplace(
                    validReminders.map {
                        ReminderEntity(
                            id = it.id,
                            customerId = it.customerId,
                            title = it.title,
                            message = it.message,
                            dueDate = it.dueDate,
                            channel = it.channel,
                            status = runCatching { ReminderStatus.valueOf(it.status) }.getOrDefault(ReminderStatus.PENDING),
                            createdAt = it.createdAt
                        )
                    }
                )
            }

            if (payload.smsTemplates.isNotEmpty()) {
                db.operationsDao().insertAllTemplatesReplace(
                    payload.smsTemplates.map {
                        SmsTemplateEntity(
                            id = it.id,
                            name = it.name,
                            body = it.body,
                            category = it.category,
                            isDefault = it.isDefault,
                            updatedAt = it.updatedAt
                        )
                    }
                )
            } else {
                SmartDebtDatabase.seedReferenceConfiguration(db)
            }

            if (payload.smsLogs.isNotEmpty()) {
                db.operationsDao().insertAllSmsLogsReplace(
                    payload.smsLogs.map {
                        SmsLogEntity(
                            id = it.id,
                            customerId = it.customerId?.takeIf { cid -> cid in validCustomerIds },
                            customerName = it.customerName,
                            phoneNumber = it.phoneNumber,
                            channel = it.channel,
                            messageBody = it.messageBody,
                            status = it.status,
                            createdAt = it.createdAt
                        )
                    }
                )
            }

            if (payload.auditLogs.isNotEmpty()) {
                db.operationsDao().insertAllAuditLogsReplace(
                    payload.auditLogs.map {
                        AuditLogEntity(
                            id = it.id,
                            action = it.action,
                            entityType = it.entityType,
                            entityId = it.entityId,
                            details = it.details,
                            createdAt = it.createdAt
                        )
                    }
                )
            }

            payload.settings?.let { s ->
                db.operationsDao().upsertAppSettings(
                    AppSettingsEntity(
                        id = 1,
                        storeName = s.storeName,
                        contactPhone = s.contactPhone,
                        defaultCurrency = s.defaultCurrency,
                        allowCustomerCreditBalance = s.allowCustomerCreditBalance,
                        requireConfirmationForOverpayment = s.requireConfirmationForOverpayment,
                        deductTransferFeesFromCustomer = s.deductTransferFeesFromCustomer,
                        autoAllocateOldestDebts = s.autoAllocateOldestDebts,
                        themeMode = s.themeMode,
                        colorSchemePreset = s.colorSchemePreset,
                        fontFamilyPreset = s.fontFamilyPreset,
                        fontScaleMultiplier = s.fontScaleMultiplier,
                        cloudAiEnabled = s.cloudAiEnabled,
                        cloudAiConsentGranted = s.cloudAiConsentGranted,
                        shareNamesWithCloudAi = s.shareNamesWithCloudAi,
                        customPrimaryColorHex = s.customPrimaryColorHex,
                        iconTintPreset = s.iconTintPreset,
                        appIconVariantId = s.appIconVariantId,
                        cardCornerStyle = s.cardCornerStyle,
                        compactDensity = s.compactDensity,
                        autoRemindAllEnabled = s.autoRemindAllEnabled,
                        autoRemindScope = s.autoRemindScope,
                        autoRemindIntervalDays = s.autoRemindIntervalDays,
                        autoRemindHour = s.autoRemindHour,
                        autoRemindMinute = s.autoRemindMinute,
                        autoRemindChannel = s.autoRemindChannel,
                        preferredYemenCurrencyRateSar = s.preferredYemenCurrencyRateSar,
                        preferredYemenCurrencyRateUsd = s.preferredYemenCurrencyRateUsd
                    )
                )
            }

            db.operationsDao().insertBackupHistory(
                BackupHistoryEntity(
                    fileName = sourceFileName,
                    operationType = "RESTORE",
                    customersCount = payload.customers.size,
                    transactionsCount = validTransactions.size,
                    transfersCount = validTransfers.size,
                    status = "SUCCESS",
                    notes = "تمت استعادة البيانات بنجاح من النسخة الاحتياطية"
                )
            )
            db.operationsDao().insertAuditLog(
                AuditLogEntity(
                    action = "BACKUP_RESTORE",
                    entityType = "DATABASE",
                    details = "استعادة قاعدة البيانات من $sourceFileName (${payload.customers.size} عميل، ${validTransactions.size} معاملة)"
                )
            )
        }
        preview
    }
}
