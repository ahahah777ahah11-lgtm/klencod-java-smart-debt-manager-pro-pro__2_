package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["accountNumber"], unique = true),
        Index(value = ["fullName"]),
        Index(value = ["phoneNumber"]),
        Index(value = ["status"])
    ]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountNumber: String,
    val fullName: String,
    val phoneNumber: String,
    val alternativePhone: String = "",
    val address: String = "",
    val notes: String = "",
    val status: CustomerStatus = CustomerStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["reversesTransactionId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["transactionDate"]),
        Index(value = ["type"]),
        Index(value = ["linkedTransferId"], unique = true),
        Index(value = ["reversesTransactionId"]),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val type: TransactionType,
    val amount: Double,
    val signedImpact: Double,
    val currency: String = "ريال",
    val title: String,
    val notes: String = "",
    val transactionDate: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val linkedTransferId: Long? = null,
    val reversesTransactionId: Long? = null,
    val idempotencyKey: String? = null,
    val isReversed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transfer_companies",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["normalizedKey"], unique = true)
    ]
)
data class TransferCompanyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val normalizedKey: String,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val defaultFeePolicy: String = "COMPANY_SEPARATE",
    val notes: String = ""
)

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = TransferCompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["companyId"]),
        Index(value = ["customerId"]),
        Index(value = ["status"]),
        Index(value = ["transferDate"]),
        Index(value = ["normalizedCompanyKey", "normalizedReferenceKey"], unique = true),
        Index(value = ["linkedPaymentTransactionId"], unique = true)
    ]
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    val transferDate: Long = System.currentTimeMillis(),
    val receiptNumber: String = "",
    val notes: String = "",
    val status: TransferStatus = TransferStatus.NEW,
    val linkedPaymentTransactionId: Long? = null,
    val matchConfidence: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transfer_allocations",
    foreignKeys = [
        ForeignKey(
            entity = TransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["transferId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["paymentTransactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtTransactionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["transferId"]),
        Index(value = ["paymentTransactionId"]),
        Index(value = ["debtTransactionId"])
    ]
)
data class TransferAllocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transferId: Long,
    val paymentTransactionId: Long,
    val debtTransactionId: Long? = null,
    val allocatedAmount: Double,
    val allocationType: AllocationType,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["dueDate"]),
        Index(value = ["status"])
    ]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val title: String,
    val message: String,
    val dueDate: Long,
    val channel: String = "SMS",
    val status: ReminderStatus = ReminderStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sms_templates",
    indices = [Index(value = ["name"], unique = true)]
)
data class SmsTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val body: String,
    val category: String = "REMINDER",
    val isDefault: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sms_logs",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["createdAt"])
    ]
)
data class SmsLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long? = null,
    val customerName: String,
    val phoneNumber: String,
    val channel: String = "SMS",
    val messageBody: String,
    val status: String = "OPENED_IN_SMS_APP",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "import_history",
    indices = [Index(value = ["createdAt"])]
)
data class ImportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val fileFormat: String,
    val importedCustomersCount: Int,
    val importedTransactionsCount: Int,
    val skippedDuplicatesCount: Int,
    val status: String,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["action"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val action: String,
    val entityType: String,
    val entityId: Long? = null,
    val details: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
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

@Entity(
    tableName = "backup_history",
    indices = [Index(value = ["createdAt"])]
)
data class BackupHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val operationType: String,
    val customersCount: Int,
    val transactionsCount: Int,
    val transfersCount: Int,
    val status: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
