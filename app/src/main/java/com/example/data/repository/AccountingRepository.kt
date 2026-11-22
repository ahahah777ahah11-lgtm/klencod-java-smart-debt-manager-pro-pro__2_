package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.DebtWithAllocatedPaid
import com.example.data.local.dao.ReminderWithCustomer
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.dao.TransferWithCustomer
import com.example.data.local.entity.AllocationType
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupHistoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.ImportHistoryEntity
import com.example.data.local.entity.Payment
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
import com.example.domain.Formatters
import com.example.domain.SmsHelper
import com.example.domain.TransferMatcher
import com.example.domain.YemenFinanceDirectory
import com.example.domain.YemenFinancialProvider
import com.example.domain.YemenProviderCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.math.abs
import kotlin.math.min

data class AutoReminderBatchResult(
    val createdCount: Int,
    val skippedExistingCount: Int,
    val totalEligibleCustomers: Int
)

sealed interface TransferApprovalResult {
    data class Posted(
        val paymentTransactionId: Long,
        val allocationsCount: Int,
        val excessCreditAmount: Double
    ) : TransferApprovalResult

    data class NeedsOverpaymentConfirmation(
        val currentBalance: Double,
        val paymentAmount: Double,
        val excessAmount: Double
    ) : TransferApprovalResult

    data class Rejected(val reason: String) : TransferApprovalResult
}

data class ManualAllocationInput(
    val debtTransactionId: Long,
    val amount: Double
)

enum class TransferAllocationMode {
    AUTO_FIFO,
    MANUAL,
    UNALLOCATED
}

class AccountingRepository(private val db: SmartDebtDatabase) {

    private val customerDao = db.customerDao()
    private val accountingDao = db.accountingDao()
    private val transferDao = db.transferDao()
    private val opsDao = db.operationsDao()
    private val debtDao = db.debtDao()
    private val paymentDao = db.paymentDao()

    val customersWithBalance: Flow<List<CustomerWithBalance>> = customerDao.observeCustomersWithBalance()
    val allTransactions: Flow<List<TransactionWithCustomer>> = accountingDao.observeAllTransactionsWithCustomer()
    val allDebts: Flow<List<Debt>> = debtDao.observeAllDebts()
    val allPayments: Flow<List<Payment>> = paymentDao.observeAllPayments()
    val allTransfers: Flow<List<TransferWithCustomer>> = transferDao.observeAllTransfers()
    val transferCompanies: Flow<List<TransferCompanyEntity>> = transferDao.observeTransferCompanies()
    val reminders: Flow<List<ReminderWithCustomer>> = opsDao.observeRemindersWithCustomer()
    val smsTemplates: Flow<List<SmsTemplateEntity>> = opsDao.observeSmsTemplates()
    val smsLogs: Flow<List<SmsLogEntity>> = opsDao.observeSmsLogs()
    val importHistory: Flow<List<ImportHistoryEntity>> = opsDao.observeImportHistory()
    val auditLogs: Flow<List<AuditLogEntity>> = opsDao.observeAuditLogs()
    val backupHistory: Flow<List<BackupHistoryEntity>> = opsDao.observeBackupHistory()
    val appSettings: Flow<AppSettingsEntity> = opsDao.observeAppSettings().map { it ?: AppSettingsEntity() }

    fun observeCustomer(customerId: Long): Flow<CustomerWithBalance?> =
        customerDao.observeCustomerWithBalance(customerId)

    fun observeCustomerTransactions(customerId: Long): Flow<List<TransactionWithCustomer>> =
        accountingDao.observeCustomerTransactionsAsc(customerId)

    fun observePaymentsForCustomerName(customerName: String): Flow<List<Payment>> =
        paymentDao.observePaymentsForCustomer(customerName)

    fun observePaymentsByCustomerId(customerId: Long): Flow<List<Payment>> =
        paymentDao.observePaymentsByCustomerId(customerId)

    fun observePaymentsForDebt(debtId: Long): Flow<List<Payment>> =
        paymentDao.observePaymentsForDebt(debtId)

    fun observeCustomerTransfers(customerId: Long): Flow<List<TransferWithCustomer>> =
        transferDao.observeTransfersForCustomer(customerId)

    fun observeCustomerDebtsWithAllocations(customerId: Long): Flow<List<DebtWithAllocatedPaid>> =
        accountingDao.observeCustomerDebtsWithAllocations(customerId)

    fun observeTransfer(transferId: Long): Flow<TransferWithCustomer?> =
        transferDao.observeTransferById(transferId)

    fun observeTransferAllocations(transferId: Long): Flow<List<TransferAllocationEntity>> =
        transferDao.observeAllocationsForTransfer(transferId)

    fun observeDebtsByStatus(status: String): Flow<List<Debt>> = debtDao.observeDebtsByStatus(status)

    fun searchDebts(query: String): Flow<List<Debt>> = debtDao.searchDebtsByCustomerName(query)

    suspend fun getDebtById(id: Long): Debt? = debtDao.getDebtById(id)

    suspend fun insertDebt(debt: Debt): Long = debtDao.insertDebt(debt)

    suspend fun updateDebt(debt: Debt) = debtDao.updateDebt(debt)

    suspend fun updateDebtStatus(id: Long, status: String) = debtDao.updateDebtStatus(id, status)

    suspend fun deleteDebt(debt: Debt) = debtDao.deleteDebt(debt)

    suspend fun deleteDebtById(id: Long) = debtDao.deleteDebtById(id)

    suspend fun getSettingsOnce(): AppSettingsEntity =
        opsDao.getAppSettingsOnce() ?: AppSettingsEntity().also { opsDao.upsertAppSettings(it) }

    suspend fun updateSettings(settings: AppSettingsEntity) {
        opsDao.upsertAppSettings(settings)
        opsDao.insertAuditLog(
            AuditLogEntity(
                action = "SETTINGS_UPDATE",
                entityType = "APP_SETTINGS",
                entityId = 1L,
                details = "تحديث إعدادات التطبيق أو المظهر أو الخصوصية"
            )
        )
    }

    suspend fun generateNextAccountNumber(): String {
        val next = customerDao.getMaxCustomerId() + 1001L
        var candidate = "ACC-$next"
        var attempt = 0
        while (customerDao.getCustomerByAccountNumber(candidate) != null && attempt < 50) {
            attempt++
            candidate = "ACC-${next + attempt}"
        }
        return candidate
    }

    suspend fun createCustomer(
        accountNumber: String,
        fullName: String,
        phoneNumber: String,
        alternativePhone: String,
        address: String,
        notes: String,
        openingDebitBalance: Double = 0.0,
        idempotencyKey: String? = null
    ): Result<Long> = runCatching {
        val cleanName = fullName.trim()
        require(cleanName.isNotBlank()) { "اسم العميل مطلوب" }
        val cleanAccount = accountNumber.trim().ifBlank { generateNextAccountNumber() }
        require(customerDao.getCustomerByAccountNumber(cleanAccount) == null) {
            "رقم الحساب ($cleanAccount) مستخدم بالفعل"
        }

        val now = System.currentTimeMillis()
        db.withTransaction {
            val customerId = customerDao.insertCustomer(
                CustomerEntity(
                    accountNumber = cleanAccount,
                    fullName = cleanName,
                    phoneNumber = phoneNumber.trim(),
                    alternativePhone = alternativePhone.trim(),
                    address = address.trim(),
                    notes = notes.trim(),
                    status = CustomerStatus.ACTIVE,
                    createdAt = now,
                    updatedAt = now
                )
            )
            if (openingDebitBalance > 0.0) {
                val settings = getSettingsOnce()
                accountingDao.insertTransactionIgnore(
                    TransactionEntity(
                        customerId = customerId,
                        type = TransactionType.OPENING_BALANCE,
                        amount = openingDebitBalance,
                        signedImpact = openingDebitBalance,
                        currency = settings.defaultCurrency,
                        title = "رصيد افتتاحي مدين",
                        notes = "رصيد افتتاحي عند إنشاء الحساب",
                        transactionDate = now,
                        idempotencyKey = idempotencyKey ?: "opening_${customerId}_$now",
                        createdAt = now
                    )
                )
            }
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "CUSTOMER_CREATE",
                    entityType = "CUSTOMER",
                    entityId = customerId,
                    details = "إضافة عميل جديد: $cleanName ($cleanAccount)"
                )
            )
            customerId
        }
    }

    suspend fun updateCustomer(customer: CustomerEntity): Result<Unit> = runCatching {
        require(customer.fullName.isNotBlank()) { "اسم العميل مطلوب" }
        val existingByAcc = customerDao.getCustomerByAccountNumber(customer.accountNumber.trim())
        require(existingByAcc == null || existingByAcc.id == customer.id) {
            "رقم الحساب مستخدم لعميل آخر"
        }
        val updated = customer.copy(
            accountNumber = customer.accountNumber.trim(),
            fullName = customer.fullName.trim(),
            phoneNumber = customer.phoneNumber.trim(),
            alternativePhone = customer.alternativePhone.trim(),
            address = customer.address.trim(),
            notes = customer.notes.trim(),
            updatedAt = System.currentTimeMillis()
        )
        db.withTransaction {
            customerDao.updateCustomer(updated)
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "CUSTOMER_UPDATE",
                    entityType = "CUSTOMER",
                    entityId = updated.id,
                    details = "تحديث بيانات العميل: ${updated.fullName} (مع الحفاظ الكامل على السجل المالي)"
                )
            )
        }
    }

    suspend fun setCustomerStatus(customerId: Long, status: CustomerStatus): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            customerDao.updateStatus(customerId, status, now)
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = if (status == CustomerStatus.ARCHIVED) "CUSTOMER_ARCHIVE" else "CUSTOMER_RESTORE",
                    entityType = "CUSTOMER",
                    entityId = customerId,
                    details = "تغيير حالة العميل إلى ${status.labelAr}"
                )
            )
        }
    }

    suspend fun markCustomersDebtsAsPaid(customerIds: List<Long>): Result<Int> = runCatching {
        if (customerIds.isEmpty()) return@runCatching 0
        val now = System.currentTimeMillis()
        val settings = getSettingsOnce()
        db.withTransaction {
            val selectedCustomers = customerDao.getCustomersByIds(customerIds)
            if (selectedCustomers.isEmpty()) return@withTransaction 0

            val normalizedNames = selectedCustomers
                .map { Formatters.normalizeName(it.fullName) }
                .toSet()

            var settledCustomersCount = 0
            for (customer in selectedCustomers) {
                val balance = accountingDao.getCustomerBalanceOnce(customer.id)
                if (balance > 0.001) {
                    accountingDao.insertTransactionIgnore(
                        TransactionEntity(
                            customerId = customer.id,
                            type = TransactionType.PAYMENT,
                            amount = balance,
                            signedImpact = -balance,
                            currency = settings.defaultCurrency,
                            title = "تسوية جماعية للديون",
                            notes = "تحديد الديون كمدفوعة عبر القائمة المتعددة",
                            transactionDate = now,
                            idempotencyKey = "batch_pay_${customer.id}_${java.util.UUID.randomUUID()}",
                            createdAt = now
                        )
                    )
                    customerDao.updateCustomer(customer.copy(updatedAt = now))
                    settledCustomersCount++
                }
            }

            val matchingDebtIds = debtDao.getAllDebtsOnce()
                .filter {
                    it.status != DebtStatuses.PAID &&
                        Formatters.normalizeName(it.customerName) in normalizedNames
                }
                .map { it.id }

            if (matchingDebtIds.isNotEmpty()) {
                debtDao.updateDebtsStatus(matchingDebtIds, DebtStatuses.PAID)
            }

            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "CUSTOMERS_BATCH_MARK_PAID",
                    entityType = "CUSTOMER",
                    entityId = null,
                    details = "تسوية ديون ${selectedCustomers.size} عميل وتحديث ${matchingDebtIds.size} سجل دين إلى مدفوع"
                )
            )
            maxOf(settledCustomersCount, matchingDebtIds.size, selectedCustomers.size)
        }
    }

    suspend fun markDebtsPaidByCustomerNames(names: List<String>): Int {
        if (names.isEmpty()) return 0
        val normalized = names.map { Formatters.normalizeName(it) }.toSet()
        val matchingDebtIds = debtDao.getAllDebtsOnce()
            .filter { it.status != DebtStatuses.PAID && Formatters.normalizeName(it.customerName) in normalized }
            .map { it.id }
        if (matchingDebtIds.isNotEmpty()) {
            debtDao.updateDebtsStatus(matchingDebtIds, DebtStatuses.PAID)
        }
        return matchingDebtIds.size
    }

    suspend fun deleteCustomersAndDebts(customerIds: List<Long>): Result<Int> = runCatching {
        if (customerIds.isEmpty()) return@runCatching 0
        db.withTransaction {
            val selectedCustomers = customerDao.getCustomersByIds(customerIds)
            if (selectedCustomers.isEmpty()) return@withTransaction 0

            val normalizedNames = selectedCustomers
                .map { Formatters.normalizeName(it.fullName) }
                .toSet()

            val matchingDebtIds = debtDao.getAllDebtsOnce()
                .filter { Formatters.normalizeName(it.customerName) in normalizedNames }
                .map { it.id }
            if (matchingDebtIds.isNotEmpty()) {
                debtDao.deleteDebtsByIds(matchingDebtIds)
            }

            transferDao.detachCustomersFromTransfers(customerIds)
            accountingDao.deleteReversedTransactionsForCustomers(customerIds)
            accountingDao.deleteTransactionsForCustomers(customerIds)
            customerDao.deleteCustomersByIds(customerIds)

            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "CUSTOMERS_BATCH_DELETE",
                    entityType = "CUSTOMER",
                    entityId = null,
                    details = "حذف جماعي لـ ${selectedCustomers.size} عميل و ${matchingDebtIds.size} سجل دين"
                )
            )
            selectedCustomers.size
        }
    }

    suspend fun deleteDebtsByCustomerNames(names: List<String>): Int {
        if (names.isEmpty()) return 0
        val normalized = names.map { Formatters.normalizeName(it) }.toSet()
        val matchingDebtIds = debtDao.getAllDebtsOnce()
            .filter { Formatters.normalizeName(it.customerName) in normalized }
            .map { it.id }
        if (matchingDebtIds.isNotEmpty()) {
            debtDao.deleteDebtsByIds(matchingDebtIds)
        }
        return matchingDebtIds.size
    }

    suspend fun addFinancialTransaction(
        customerId: Long,
        type: TransactionType,
        amount: Double,
        title: String,
        notes: String,
        transactionDate: Long,
        dueDate: Long? = null,
        idempotencyKey: String,
        allowOverpaymentConfirmed: Boolean = false
    ): Result<Long> = runCatching {
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        require(type != TransactionType.REVERSAL) { "استخدم إجراء العكس المحاسبي لإنشاء قيد عكسي" }

        val customer = customerDao.getCustomerById(customerId)
            ?: throw IllegalArgumentException("العميل غير موجود")

        val settings = getSettingsOnce()
        val signedImpact = if (type.isDebitSide) amount else -amount

        db.withTransaction {
            // Idempotency / double-click guard
            val existing = accountingDao.getByIdempotencyKey(idempotencyKey)
            if (existing != null) {
                return@withTransaction existing.id
            }

            if (!type.isDebitSide) {
                val currentBalance = accountingDao.getCustomerBalanceOnce(customerId)
                if (amount > currentBalance + 0.001) {
                    if (!settings.allowCustomerCreditBalance) {
                        throw IllegalStateException("المبلغ المدفوع يتجاوز رصيد العميل الحالي (${Formatters.formatAmount(currentBalance, settings.defaultCurrency)}) وإعدادات الرصيد الدائن معطلة")
                    }
                    if (settings.requireConfirmationForOverpayment && !allowOverpaymentConfirmed) {
                        throw OverpaymentConfirmationRequiredException(
                            currentBalance = currentBalance,
                            paymentAmount = amount,
                            excessAmount = amount - currentBalance.coerceAtLeast(0.0)
                        )
                    }
                }
            }

            val txId = accountingDao.insertTransactionIgnore(
                TransactionEntity(
                    customerId = customerId,
                    type = type,
                    amount = amount,
                    signedImpact = signedImpact,
                    currency = settings.defaultCurrency,
                    title = title.trim().ifBlank { type.labelAr },
                    notes = notes.trim(),
                    transactionDate = transactionDate,
                    dueDate = dueDate,
                    idempotencyKey = idempotencyKey,
                    createdAt = System.currentTimeMillis()
                )
            )
            if (txId == -1L) {
                val retryFound = accountingDao.getByIdempotencyKey(idempotencyKey)
                    ?: throw IllegalStateException("تم تسجيل هذه العملية مسبقاً")
                return@withTransaction retryFound.id
            }

            if (type == TransactionType.DEBT) {
                debtDao.insertDebt(
                    Debt(
                        customerName = customer.fullName,
                        amount = amount,
                        dueDate = dueDate,
                        status = DebtStatuses.PENDING
                    )
                )
            } else if (type == TransactionType.PAYMENT) {
                paymentDao.insertPayment(
                    Payment(
                        debtId = null,
                        customerId = customerId,
                        customerName = customer.fullName,
                        amount = amount,
                        paymentDate = transactionDate,
                        paymentMethod = title.trim().ifBlank { "سداد" },
                        notes = notes.trim()
                    )
                )
            }

            customerDao.updateCustomer(customer.copy(updatedAt = System.currentTimeMillis()))
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "TRANSACTION_${type.name}",
                    entityType = "TRANSACTION",
                    entityId = txId,
                    details = "${type.labelAr} بمبلغ ${Formatters.formatAmount(amount, settings.defaultCurrency)} للعميل ${customer.fullName}"
                )
            )
            txId
        }
    }

    suspend fun reverseTransaction(transactionId: Long, reason: String): Result<Long> = runCatching {
        db.withTransaction {
            val original = accountingDao.getTransactionById(transactionId)
                ?: throw IllegalArgumentException("المعاملة غير موجودة")
            require(!original.isReversed) { "تم عكس هذه المعاملة مسبقاً" }
            require(original.type != TransactionType.REVERSAL) { "لا يمكن عكس قيد عكسي" }

            val customer = customerDao.getCustomerById(original.customerId)
                ?: throw IllegalArgumentException("العميل غير موجود")

            val reversalId = accountingDao.insertTransactionIgnore(
                TransactionEntity(
                    customerId = original.customerId,
                    type = TransactionType.REVERSAL,
                    amount = original.amount,
                    signedImpact = -original.signedImpact,
                    currency = original.currency,
                    title = "عكس: ${original.title}",
                    notes = reason.trim().ifBlank { "قيد عكسي للمعاملة #${original.id}" },
                    transactionDate = System.currentTimeMillis(),
                    reversesTransactionId = original.id,
                    idempotencyKey = "reversal_of_${original.id}",
                    createdAt = System.currentTimeMillis()
                )
            )
            require(reversalId > 0) { "تعذر إنشاء القيد العكسي أو تم إنشاؤه مسبقاً" }

            accountingDao.markReversed(original.id)

            // If this transaction was linked to a transfer, mark transfer REVERSED and clear allocations
            original.linkedTransferId?.let { transferId ->
                val tr = transferDao.getTransferById(transferId)
                if (tr != null) {
                    transferDao.updateTransfer(
                        tr.copy(
                            status = TransferStatus.REVERSED,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    transferDao.deleteAllocationsForTransfer(transferId)
                }
            }

            customerDao.updateCustomer(customer.copy(updatedAt = System.currentTimeMillis()))
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "TRANSACTION_REVERSAL",
                    entityType = "TRANSACTION",
                    entityId = reversalId,
                    details = "عكس معاملة #${original.id} (${original.title}) بمبلغ ${original.amount} للعميل ${customer.fullName}"
                )
            )
            reversalId
        }
    }

    suspend fun createIncomingTransfer(
        companyId: Long?,
        companyName: String,
        referenceNumber: String,
        senderName: String,
        senderPhone: String,
        receiverName: String,
        receiverPhone: String,
        originalAmount: Double,
        transferFees: Double,
        transferDate: Long,
        receiptNumber: String,
        notes: String,
        preSelectedCustomerId: Long? = null
    ): Result<TransferEntity> = runCatching {
        val cleanCompany = companyName.trim()
        val cleanRef = referenceNumber.trim()
        require(cleanCompany.isNotBlank()) { "يرجى تحديد شركة التحويل" }
        require(cleanRef.isNotBlank()) { "رقم المرجع مطلوب" }
        require(originalAmount > 0.0) { "مبلغ الحوالة يجب أن يكون أكبر من صفر" }
        require(transferFees >= 0.0) { "الرسوم لا يمكن أن تكون سالبة" }

        val normCompany = Formatters.normalizeCompanyKey(cleanCompany)
        val normRef = Formatters.normalizeReference(cleanRef)
        val existingDup = transferDao.findDuplicateTransfer(normCompany, normRef)
        if (existingDup != null) {
            throw DuplicateTransferException(existingDup)
        }

        val settings = getSettingsOnce()
        val netAmount = (originalAmount - transferFees).coerceAtLeast(0.0)
        val customerPaymentAmount = if (settings.deductTransferFeesFromCustomer) {
            netAmount
        } else {
            originalAmount
        }

        val allCust = customerDao.getCustomersWithBalanceOnce()
        val tempTransfer = TransferEntity(
            companyId = companyId,
            companyName = cleanCompany,
            referenceNumber = cleanRef,
            normalizedCompanyKey = normCompany,
            normalizedReferenceKey = normRef,
            senderName = senderName.trim(),
            senderPhone = senderPhone.trim(),
            receiverName = receiverName.trim(),
            receiverPhone = receiverPhone.trim(),
            customerId = preSelectedCustomerId,
            originalAmount = originalAmount,
            currency = settings.defaultCurrency,
            transferFees = transferFees,
            netAmount = netAmount,
            customerPaymentAmount = customerPaymentAmount,
            transferDate = transferDate,
            receiptNumber = receiptNumber.trim(),
            notes = notes.trim(),
            status = TransferStatus.NEW
        )

        val bestCandidate = if (preSelectedCustomerId != null) {
            null
        } else {
            TransferMatcher.findMatches(tempTransfer, allCust).firstOrNull()
        }

        val matchedCustId = preSelectedCustomerId ?: bestCandidate?.customer?.customer?.id
        val confidence = if (preSelectedCustomerId != null) 100 else (bestCandidate?.confidenceScore ?: 0)
        val initialStatus = when {
            preSelectedCustomerId != null -> TransferStatus.AWAITING_CONFIRMATION
            bestCandidate != null && bestCandidate.confidenceScore >= 80 -> TransferStatus.AWAITING_CONFIRMATION
            else -> TransferStatus.PENDING_MATCHING
        }

        val toInsert = tempTransfer.copy(
            customerId = matchedCustId,
            matchConfidence = confidence,
            status = initialStatus
        )

        db.withTransaction {
            val id = transferDao.insertTransfer(toInsert)
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "TRANSFER_CREATE",
                    entityType = "TRANSFER",
                    entityId = id,
                    details = "تسجيل حوالة واردة ($cleanCompany - مرجع: $cleanRef) بمبلغ $originalAmount (الحالة: ${initialStatus.labelAr})"
                )
            )
            toInsert.copy(id = id)
        }
    }

    /**
     * CRITICAL ATOMIC ENGINE (Sections 8, 9, 10, 11, 12):
     * Approves, validates, checks duplicates, allocates, and posts EXACTLY ONE
     * Payment transaction to the customer's account without ever creating duplicates.
     */
    suspend fun approveAndPostTransfer(
        transferId: Long,
        customerId: Long,
        allocationMode: TransferAllocationMode = TransferAllocationMode.AUTO_FIFO,
        manualAllocations: List<ManualAllocationInput> = emptyList(),
        overpaymentConfirmed: Boolean = false
    ): TransferApprovalResult {
        return db.withTransaction {
            val transfer = transferDao.getTransferById(transferId)
                ?: return@withTransaction TransferApprovalResult.Rejected("الحوالة غير موجودة")

            // 1. Strict idempotency / duplicate protection: never create a second payment
            if (transfer.status == TransferStatus.POSTED_TO_ACCOUNT || transfer.linkedPaymentTransactionId != null) {
                return@withTransaction TransferApprovalResult.Rejected(
                    "هذه الحوالة مرحلة مسبقاً لحساب العميل ولا يمكن إنشاء دفعة ثانية لها"
                )
            }
            if (transfer.status in listOf(TransferStatus.REJECTED, TransferStatus.DUPLICATE, TransferStatus.CANCELLED, TransferStatus.REVERSED)) {
                return@withTransaction TransferApprovalResult.Rejected(
                    "لا يمكن اعتماد حوالة حالتها: ${transfer.status.labelAr}"
                )
            }

            // 2. Check duplicate company + reference across other posted transfers
            val dupCheck = transferDao.findDuplicateTransfer(
                transfer.normalizedCompanyKey,
                transfer.normalizedReferenceKey
            )
            if (dupCheck != null && dupCheck.id != transfer.id) {
                return@withTransaction TransferApprovalResult.Rejected(
                    "تم اكتشاف حوالة مكررة بنفس الشركة والمرجع (${transfer.referenceNumber})"
                )
            }

            val customer = customerDao.getCustomerById(customerId)
                ?: return@withTransaction TransferApprovalResult.Rejected("العميل المحدد غير موجود")

            val paymentAmount = transfer.customerPaymentAmount
            if (paymentAmount <= 0.0) {
                return@withTransaction TransferApprovalResult.Rejected("مبلغ السداد المعتمد يجب أن يكون أكبر من صفر")
            }

            val settings = getSettingsOnce()
            val currentBalance = accountingDao.getCustomerBalanceOnce(customerId)

            // 3. Overpayment / Customer Credit handling
            if (paymentAmount > currentBalance + 0.001) {
                if (!settings.allowCustomerCreditBalance) {
                    return@withTransaction TransferApprovalResult.Rejected(
                        "مبلغ الحوالة (${Formatters.formatAmount(paymentAmount, transfer.currency)}) يتجاوز مديونية العميل (${Formatters.formatAmount(currentBalance, transfer.currency)}) والرصيد الدائن معطل في الإعدادات"
                    )
                }
                if (settings.requireConfirmationForOverpayment && !overpaymentConfirmed) {
                    val excess = paymentAmount - currentBalance.coerceAtLeast(0.0)
                    return@withTransaction TransferApprovalResult.NeedsOverpaymentConfirmation(
                        currentBalance = currentBalance,
                        paymentAmount = paymentAmount,
                        excessAmount = excess
                    )
                }
            }

            // 4. Validate manual allocations before inserting payment
            if (allocationMode == TransferAllocationMode.MANUAL) {
                val sum = manualAllocations.sumOf { it.amount }
                if (abs(sum - paymentAmount) > 0.01) {
                    return@withTransaction TransferApprovalResult.Rejected(
                        "مجموع التخصيص اليدوي (${Formatters.formatPlainNumber(sum)}) يجب أن يساوي مبلغ الدفعة (${Formatters.formatPlainNumber(paymentAmount)})"
                    )
                }
            }

            // 5. Create EXACTLY ONE Payment transaction linked to this transfer
            val now = System.currentTimeMillis()
            val paymentIdempotencyKey = "transfer_payment_${transfer.id}"
            val existingPayment = accountingDao.getByIdempotencyKey(paymentIdempotencyKey)
            if (existingPayment != null) {
                return@withTransaction TransferApprovalResult.Rejected("تم قيد دفعة لهذه الحوالة مسبقاً")
            }

            val paymentTx = TransactionEntity(
                customerId = customerId,
                type = TransactionType.PAYMENT,
                amount = paymentAmount,
                signedImpact = -paymentAmount,
                currency = transfer.currency,
                title = "سداد عبر حوالة ${transfer.companyName}",
                notes = "مرجع الحوالة: ${transfer.referenceNumber} | المرسل: ${transfer.senderName}".trim(),
                transactionDate = transfer.transferDate,
                linkedTransferId = transfer.id,
                idempotencyKey = paymentIdempotencyKey,
                createdAt = now
            )
            val paymentId = accountingDao.insertTransactionIgnore(paymentTx)
            if (paymentId <= 0L) {
                return@withTransaction TransferApprovalResult.Rejected("تم منع إنشاء دفعة مكررة للحوالة")
            }

            // 6. Compute & persist Transfer Allocations (total ALWAYS equals paymentAmount)
            val allocations = mutableListOf<TransferAllocationEntity>()
            var excessCredit = 0.0

            when (allocationMode) {
                TransferAllocationMode.AUTO_FIFO -> {
                    var remainingToAllocate = paymentAmount
                    val openDebts = accountingDao.getUnreversedDebtsWithAllocations(customerId)
                    for (debt in openDebts) {
                        if (remainingToAllocate <= 0.001) break
                        val debtRemaining = debt.remainingUnallocated
                        if (debtRemaining > 0.001) {
                            val slice = min(remainingToAllocate, debtRemaining)
                            allocations.add(
                                TransferAllocationEntity(
                                    transferId = transfer.id,
                                    paymentTransactionId = paymentId,
                                    debtTransactionId = debt.transaction.id,
                                    allocatedAmount = slice,
                                    allocationType = AllocationType.AUTO_FIFO,
                                    createdAt = now
                                )
                            )
                            remainingToAllocate -= slice
                        }
                    }
                    if (remainingToAllocate > 0.001) {
                        excessCredit = remainingToAllocate
                        allocations.add(
                            TransferAllocationEntity(
                                transferId = transfer.id,
                                paymentTransactionId = paymentId,
                                debtTransactionId = null,
                                allocatedAmount = remainingToAllocate,
                                allocationType = if (currentBalance < paymentAmount) AllocationType.CUSTOMER_CREDIT else AllocationType.UNALLOCATED,
                                createdAt = now
                            )
                        )
                    }
                }
                TransferAllocationMode.MANUAL -> {
                    for (input in manualAllocations) {
                        if (input.amount > 0.001) {
                            allocations.add(
                                TransferAllocationEntity(
                                    transferId = transfer.id,
                                    paymentTransactionId = paymentId,
                                    debtTransactionId = input.debtTransactionId,
                                    allocatedAmount = input.amount,
                                    allocationType = AllocationType.MANUAL,
                                    createdAt = now
                                )
                            )
                        }
                    }
                }
                TransferAllocationMode.UNALLOCATED -> {
                    allocations.add(
                        TransferAllocationEntity(
                            transferId = transfer.id,
                            paymentTransactionId = paymentId,
                            debtTransactionId = null,
                            allocatedAmount = paymentAmount,
                            allocationType = AllocationType.UNALLOCATED,
                            createdAt = now
                        )
                    )
                }
            }

            if (allocations.isNotEmpty()) {
                transferDao.insertAllocations(allocations)
            }

            // 7. Update transfer status & link payment ID
            transferDao.markPosted(
                transferId = transfer.id,
                status = TransferStatus.POSTED_TO_ACCOUNT,
                paymentId = paymentId,
                customerId = customerId,
                updatedAt = now
            )

            // 8. Touch customer updatedAt + Audit Log
            customerDao.updateCustomer(customer.copy(updatedAt = now))
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "TRANSFER_APPROVE_POST",
                    entityType = "TRANSFER",
                    entityId = transfer.id,
                    details = "اعتماد وترحيل حوالة ${transfer.companyName} (${transfer.referenceNumber}) بمبلغ ${Formatters.formatAmount(paymentAmount, transfer.currency)} لحساب ${customer.fullName} (دفعة #$paymentId)"
                )
            )

            TransferApprovalResult.Posted(
                paymentTransactionId = paymentId,
                allocationsCount = allocations.size,
                excessCreditAmount = excessCredit
            )
        }
    }

    suspend fun updateTransferStatus(transferId: Long, newStatus: TransferStatus, customerId: Long? = null): Result<Unit> = runCatching {
        db.withTransaction {
            val tr = transferDao.getTransferById(transferId)
                ?: throw IllegalArgumentException("الحوالة غير موجودة")
            require(tr.status != TransferStatus.POSTED_TO_ACCOUNT) {
                "الحوالة مرحلة بالفعل؛ استخدم إجراء القيد العكسي بدلاً من تغيير الحالة"
            }
            val now = System.currentTimeMillis()
            transferDao.updateTransfer(
                tr.copy(
                    status = newStatus,
                    customerId = customerId ?: tr.customerId,
                    updatedAt = now
                )
            )
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "TRANSFER_STATUS_${newStatus.name}",
                    entityType = "TRANSFER",
                    entityId = transferId,
                    details = "تحديث حالة الحوالة (${tr.referenceNumber}) إلى ${newStatus.labelAr}"
                )
            )
        }
    }

    suspend fun reversePostedTransfer(transferId: Long, reason: String): Result<Long> = runCatching {
        val tr = transferDao.getTransferById(transferId)
            ?: throw IllegalArgumentException("الحوالة غير موجودة")
        val paymentId = tr.linkedPaymentTransactionId
            ?: throw IllegalStateException("هذه الحوالة غير مرتبطة بدفعة مالية")
        reverseTransaction(paymentId, reason.ifBlank { "عكس حوالة ${tr.companyName} (${tr.referenceNumber})" }).getOrThrow()
    }

    // Transfer Companies
    suspend fun addCustomTransferCompany(name: String, feePolicy: String = "COMPANY_SEPARATE"): Result<Long> = runCatching {
        val clean = name.trim()
        require(clean.isNotBlank()) { "اسم الشركة مطلوب" }
        val key = Formatters.normalizeCompanyKey(clean)
        val id = transferDao.insertCompanyIgnore(
            TransferCompanyEntity(
                name = clean,
                normalizedKey = key,
                isDefault = false,
                isActive = true,
                defaultFeePolicy = feePolicy
            )
        )
        require(id > 0) { "الشركة موجودة بالفعل" }
        id
    }

    suspend fun toggleCompanyActive(company: TransferCompanyEntity) {
        transferDao.updateCompany(company.copy(isActive = !company.isActive))
    }

    // SMS & Reminders
    suspend fun saveSmsTemplate(template: SmsTemplateEntity): Long {
        val id = opsDao.insertSmsTemplate(template.copy(updatedAt = System.currentTimeMillis()))
        return id
    }

    suspend fun setDefaultSmsTemplate(templateId: Long) {
        opsDao.setDefaultTemplate(templateId)
    }

    suspend fun deleteSmsTemplate(templateId: Long) {
        opsDao.deleteSmsTemplate(templateId)
    }

    suspend fun logSmsAction(
        customerId: Long?,
        customerName: String,
        phoneNumber: String,
        channel: String,
        messageBody: String,
        status: String
    ) {
        opsDao.insertSmsLog(
            SmsLogEntity(
                customerId = customerId,
                customerName = customerName,
                phoneNumber = phoneNumber,
                channel = channel,
                messageBody = messageBody,
                status = status
            )
        )
    }

    suspend fun addReminder(
        customerId: Long,
        title: String,
        message: String,
        dueDate: Long,
        channel: String
    ): Long {
        return opsDao.insertReminder(
            ReminderEntity(
                customerId = customerId,
                title = title.trim(),
                message = message.trim(),
                dueDate = dueDate,
                channel = channel,
                status = ReminderStatus.PENDING
            )
        )
    }

    suspend fun updateReminderStatus(id: Long, status: ReminderStatus) {
        opsDao.updateReminderStatus(id, status)
    }

    suspend fun deleteReminder(id: Long) {
        opsDao.deleteReminder(id)
    }

    suspend fun generateAutoRemindersForAllDebtors(
        scope: String = "ALL_DEBTORS",
        intervalDays: Int = 7,
        channel: String = "SMS",
        nowMillis: Long = System.currentTimeMillis()
    ): AutoReminderBatchResult = db.withTransaction {
        val settings = getSettingsOnce()
        val customers = customerDao.getCustomersWithBalanceOnce()
            .filter { it.customer.status == CustomerStatus.ACTIVE && it.netBalance > 0.01 }

        val allTx = accountingDao.getAllTransactionsOnce()
        val existingPendingCustomerIds = opsDao.getAllRemindersOnce()
            .filter { it.status == ReminderStatus.PENDING }
            .map { it.customerId }
            .toSet()

        val templates = opsDao.getAllSmsTemplatesOnce()
        val defaultBody = templates.firstOrNull { it.isDefault }?.body
            ?: "مرحباً {اسم_العميل}، نود تذكيركم بالرصيد المستحق لدى {اسم_المتجر} بقيمة {الرصيد}. للتواصل: {رقم_التواصل}."

        val safeInterval = intervalDays.coerceIn(1, 60)
        val todayEnd = nowMillis + safeInterval * 86_400_000L

        val overdueIds = allTx.filter {
            !it.isReversed && it.type.isDebitSide && it.dueDate != null && it.dueDate < nowMillis
        }.map { it.customerId }.toSet()

        val upcomingOrOverdueIds = allTx.filter {
            !it.isReversed && it.type.isDebitSide && it.dueDate != null && it.dueDate <= todayEnd
        }.map { it.customerId }.toSet()

        val eligibleCustomers = when (scope) {
            "OVERDUE_ONLY" -> customers.filter { it.customer.id in overdueIds }
            "UPCOMING_AND_OVERDUE" -> customers.filter { it.customer.id in upcomingOrOverdueIds }
            else -> customers
        }

        var created = 0
        var skipped = 0
        val dueAt = nowMillis + safeInterval * 86_400_000L

        for (cwb in eligibleCustomers) {
            if (cwb.customer.id in existingPendingCustomerIds) {
                skipped++
                continue
            }
            val msg = SmsHelper.renderTemplate(defaultBody, cwb, settings)
            val titleTag = if (cwb.customer.id in overdueIds) {
                "[تذكير تلقائي - متأخر] متابعة رصيد ${cwb.customer.fullName}"
            } else {
                "[تذكير تلقائي] سداد رصيد ${cwb.customer.fullName}"
            }
            opsDao.insertReminder(
                ReminderEntity(
                    customerId = cwb.customer.id,
                    title = titleTag,
                    message = msg,
                    dueDate = dueAt,
                    channel = channel,
                    status = ReminderStatus.PENDING,
                    createdAt = nowMillis
                )
            )
            created++
        }

        opsDao.insertAuditLog(
            AuditLogEntity(
                action = "AUTO_REMINDER_BATCH",
                entityType = "REMINDER",
                entityId = null,
                details = "توليد $created تذكير تلقائي ($scope) لكل $safeInterval يوم عبر $channel (تم تخطي $skipped لديهم تذكير نشط)"
            )
        )

        AutoReminderBatchResult(
            createdCount = created,
            skippedExistingCount = skipped,
            totalEligibleCustomers = eligibleCustomers.size
        )
    }

    suspend fun importAllYemenFinanceProviders(
        category: YemenProviderCategory? = null
    ): Int = db.withTransaction {
        val existingKeys = transferDao.getAllCompaniesOnce()
            .map { it.normalizedKey }
            .toSet()
        val targets = YemenFinanceDirectory.allProviders.filter {
            category == null || it.category == category
        }
        var added = 0
        targets.forEach { provider ->
            if (provider.normalizedKey !in existingKeys) {
                val id = transferDao.insertCompanyIgnore(provider.toTransferCompanyEntity(isActive = true))
                if (id > 0L) added++
            }
        }
        if (added > 0) {
            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "YEMEN_FINANCE_IMPORT",
                    entityType = "TRANSFER_COMPANY",
                    details = "تفعيل واستيراد $added بنك/شركة صرافة/محفظة يمنية"
                )
            )
        }
        added
    }

    suspend fun enableYemenProvider(provider: YemenFinancialProvider): TransferCompanyEntity = db.withTransaction {
        val existing = transferDao.getAllCompaniesOnce()
            .firstOrNull { it.normalizedKey == provider.normalizedKey }
        if (existing != null) {
            if (!existing.isActive) {
                val updated = existing.copy(isActive = true)
                transferDao.updateCompany(updated)
                return@withTransaction updated
            }
            return@withTransaction existing
        }
        val entity = provider.toTransferCompanyEntity(isActive = true)
        val insertedId = transferDao.insertCompanyIgnore(entity)
        val resolvedId = if (insertedId > 0L) insertedId else {
            transferDao.getAllCompaniesOnce().firstOrNull { it.normalizedKey == provider.normalizedKey }?.id ?: 0L
        }
        entity.copy(id = resolvedId)
    }

    suspend fun recordPartialPayment(
        debtId: Long?,
        customerId: Long?,
        customerName: String,
        amount: Double,
        paymentDate: Long = System.currentTimeMillis(),
        paymentMethod: String = "نقدي",
        notes: String = ""
    ): Result<Long> = runCatching {
        require(customerName.isNotBlank()) { "اسم العميل مطلوب" }
        require(amount > 0.0) { "مبلغ الدفعة يجب أن يكون أكبر من صفر" }
        val cleanName = customerName.trim()

        db.withTransaction {
            val resolvedCustomerId = customerId ?: customerDao.getAllCustomersOnce()
                .firstOrNull { Formatters.normalizeName(it.fullName) == Formatters.normalizeName(cleanName) }
                ?.id

            val paymentId = paymentDao.insertPayment(
                Payment(
                    debtId = debtId,
                    customerId = resolvedCustomerId,
                    customerName = cleanName,
                    amount = amount,
                    paymentDate = paymentDate,
                    paymentMethod = paymentMethod.trim().ifBlank { "نقدي" },
                    notes = notes.trim()
                )
            )

            // Update linked Debt or customer's open Debts
            if (debtId != null) {
                val targetDebt = debtDao.getDebtById(debtId)
                if (targetDebt != null) {
                    val paidForDebt = paymentDao.getPaymentsForDebtOnce(debtId).sumOf { it.amount }
                    val newStatus = if (paidForDebt + 0.001 >= targetDebt.amount) {
                        DebtStatuses.PAID
                    } else {
                        DebtStatuses.PARTIAL
                    }
                    debtDao.updateDebtStatus(debtId, newStatus)
                }
            } else {
                val normTarget = Formatters.normalizeName(cleanName)
                val openDebt = debtDao.getAllDebtsOnce()
                    .filter { it.status != DebtStatuses.PAID && Formatters.normalizeName(it.customerName) == normTarget }
                    .minByOrNull { it.dueDate ?: Long.MAX_VALUE }
                if (openDebt != null) {
                    val paidForCust = paymentDao.getAllPaymentsOnce()
                        .filter { Formatters.normalizeName(it.customerName) == normTarget }
                        .sumOf { it.amount }
                    val newStatus = if (paidForCust + 0.001 >= openDebt.amount) {
                        DebtStatuses.PAID
                    } else {
                        DebtStatuses.PARTIAL
                    }
                    debtDao.updateDebtStatus(openDebt.id, newStatus)
                }
            }

            if (resolvedCustomerId != null) {
                val settings = getSettingsOnce()
                val cust = customerDao.getCustomerById(resolvedCustomerId)
                if (cust != null) {
                    accountingDao.insertTransactionIgnore(
                        TransactionEntity(
                            customerId = resolvedCustomerId,
                            type = TransactionType.PAYMENT,
                            amount = amount,
                            signedImpact = -amount,
                            currency = settings.defaultCurrency,
                            title = "دفعة جزئية - ${paymentMethod.ifBlank { "نقدي" }}",
                            notes = notes.trim(),
                            transactionDate = paymentDate,
                            idempotencyKey = "partial_pay_${paymentId}_$paymentDate",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    customerDao.updateCustomer(cust.copy(updatedAt = System.currentTimeMillis()))
                }
            }

            opsDao.insertAuditLog(
                AuditLogEntity(
                    action = "PARTIAL_PAYMENT_RECORDED",
                    entityType = "PAYMENT",
                    entityId = paymentId,
                    details = "تسجيل دفعة جزئية بمبلغ ${Formatters.formatPlainNumber(amount)} للعميل $cleanName"
                )
            )
            paymentId
        }
    }

    suspend fun getCustomerTransactionsAscOnce(customerId: Long): List<TransactionWithCustomer> =
        accountingDao.getCustomerTransactionsAscOnce(customerId)

    suspend fun getCustomersWithBalanceOnce(): List<CustomerWithBalance> =
        customerDao.getCustomersWithBalanceOnce()

    suspend fun getAllCustomersOnce(): List<CustomerEntity> =
        customerDao.getAllCustomersOnce()
}

class OverpaymentConfirmationRequiredException(
    val currentBalance: Double,
    val paymentAmount: Double,
    val excessAmount: Double
) : Exception("المبلغ يتجاوز رصيد العميل ويتطلب تأكيداً لتسجيل الفائض كرصيد دائن")

class DuplicateTransferException(val existingTransfer: TransferEntity) :
    Exception("حوالة مكررة: يوجد مرجع مطابق (${existingTransfer.referenceNumber}) لشركة ${existingTransfer.companyName}")
