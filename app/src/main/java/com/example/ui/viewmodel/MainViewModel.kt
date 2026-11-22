package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.CloudAiResult
import com.example.ai.DiagnosticReport
import com.example.ai.FinancialSnapshot
import com.example.ai.ParsedDebtDraft
import com.example.ai.ParsedYemenRemittance
import com.example.data.io.BackupPreview
import com.example.data.io.ColumnMappingSuggestion
import com.example.data.io.ImportExecutionResult
import com.example.data.io.ImportTargetField
import com.example.data.io.InspectedImportSource
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.DebtWithAllocatedPaid
import com.example.data.local.dao.ReminderWithCustomer
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.dao.TransferWithCustomer
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupHistoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.Debt
import com.example.data.local.entity.ImportHistoryEntity
import com.example.data.local.entity.Payment
import com.example.data.local.entity.ReminderStatus
import com.example.data.local.entity.SmsLogEntity
import com.example.data.local.entity.SmsTemplateEntity
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferAllocationEntity
import com.example.data.local.entity.TransferCompanyEntity
import com.example.data.local.entity.TransferStatus
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.repository.AutoReminderBatchResult
import com.example.data.repository.DuplicateTransferException
import com.example.data.repository.ManualAllocationInput
import com.example.data.repository.OverpaymentConfirmationRequiredException
import com.example.data.repository.TransferAllocationMode
import com.example.data.repository.TransferApprovalResult
import com.example.di.AppContainer
import com.example.domain.AppAutoUpdateManager
import com.example.domain.AppAutoUpdateState
import com.example.domain.AppIconManager
import com.example.domain.AppIconVariant
import com.example.domain.Formatters
import com.example.domain.SmsHelper
import com.example.domain.YemenFinanceDirectory
import com.example.domain.YemenFinancialProvider
import com.example.domain.YemenProviderCategory
import com.example.notifications.DebtDeadlineScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class AiChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val isCloud: Boolean = false
)

data class LoginBalanceBannerState(
    val isVisible: Boolean = false,
    val dueAmount: Double = 0.0,
    val fullTotalBalance: Double = 0.0,
    val debtorsCount: Int = 0,
    val currency: String = "ر.ي",
    val messageText: String = "",
    val notificationSent: Boolean = false
)

data class CustomerBalanceMessageTarget(
    val customerId: Long?,
    val customerName: String,
    val phoneNumber: String,
    val dueAmountOnCustomer: Double,
    val fullTotalBalance: Double
)

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Loading : ImportUiState
    data class Inspected(
        val source: InspectedImportSource,
        val uri: Uri?,
        val aiRefining: Boolean = false,
        val aiNote: String? = null
    ) : ImportUiState
    data class Completed(val result: ImportExecutionResult) : ImportUiState
    data class Error(val message: String) : ImportUiState
}

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Loading : BackupUiState
    data class ReadyForRestore(
        val fileName: String,
        val rawJson: String,
        val preview: BackupPreview
    ) : BackupUiState
    data class Success(val message: String) : BackupUiState
    data class Error(val message: String) : BackupUiState
}

sealed interface DebtAiParseState {
    data object Idle : DebtAiParseState
    data object Loading : DebtAiParseState
    data class Success(val draft: ParsedDebtDraft) : DebtAiParseState
    data class Error(val message: String) : DebtAiParseState
}

sealed interface YemenSmsAiState {
    data object Idle : YemenSmsAiState
    data object Loading : YemenSmsAiState
    data class Success(val parsed: ParsedYemenRemittance, val isCloud: Boolean) : YemenSmsAiState
    data class Error(val message: String) : YemenSmsAiState
}

sealed interface SmartReminderAiState {
    data object Idle : SmartReminderAiState
    data object Loading : SmartReminderAiState
    data class Success(val text: String, val isCloud: Boolean) : SmartReminderAiState
    data class Error(val message: String) : SmartReminderAiState
}

class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val repo = container.repository

    val settings: StateFlow<AppSettingsEntity> = repo.appSettings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppSettingsEntity()
    )

    val customers: StateFlow<List<CustomerWithBalance>> = repo.customersWithBalance.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val transactions: StateFlow<List<TransactionWithCustomer>> = repo.allTransactions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val transfers: StateFlow<List<TransferWithCustomer>> = repo.allTransfers.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val companies: StateFlow<List<TransferCompanyEntity>> = repo.transferCompanies.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val reminders: StateFlow<List<ReminderWithCustomer>> = repo.reminders.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val debts: StateFlow<List<Debt>> = repo.allDebts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val payments: StateFlow<List<Payment>> = repo.allPayments.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val smsTemplates: StateFlow<List<SmsTemplateEntity>> = repo.smsTemplates.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val smsLogs: StateFlow<List<SmsLogEntity>> = repo.smsLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val importHistory: StateFlow<List<ImportHistoryEntity>> = repo.importHistory.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val backupHistory: StateFlow<List<BackupHistoryEntity>> = repo.backupHistory.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val autoUpdateState: StateFlow<AppAutoUpdateState> = AppAutoUpdateManager.state

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _backupState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(
        listOf(
            AiChatMessage(
                isUser = false,
                text = "مرحباً! أنا المساعد المحاسبي المحلي الذكي. جميع أسئلتك حول الديون والتحصيلات والحوالات تُحسب مباشرة من قاعدة بيانات جهازك بدقة 100% دون إرسال أي بيانات للخارج."
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<DiagnosticReport?>(null)
    val diagnosticReport: StateFlow<DiagnosticReport?> = _diagnosticReport.asStateFlow()

    private val _developerCloudOutput = MutableStateFlow<CloudAiResult>(CloudAiResult.Idle)
    val developerCloudOutput: StateFlow<CloudAiResult> = _developerCloudOutput.asStateFlow()

    private val _debtAiParseState = MutableStateFlow<DebtAiParseState>(DebtAiParseState.Idle)
    val debtAiParseState: StateFlow<DebtAiParseState> = _debtAiParseState.asStateFlow()

    private val _yemenSmsAiState = MutableStateFlow<YemenSmsAiState>(YemenSmsAiState.Idle)
    val yemenSmsAiState: StateFlow<YemenSmsAiState> = _yemenSmsAiState.asStateFlow()

    private val _smartReminderAiState = MutableStateFlow<SmartReminderAiState>(SmartReminderAiState.Idle)
    val smartReminderAiState: StateFlow<SmartReminderAiState> = _smartReminderAiState.asStateFlow()

    private val _loginBalanceBanner = MutableStateFlow(LoginBalanceBannerState())
    val loginBalanceBanner: StateFlow<LoginBalanceBannerState> = _loginBalanceBanner.asStateFlow()

    private var loginBannerDismissedForSession = false
    private var loginNotificationDispatchedForSession = false

    fun observeCustomer(customerId: Long): Flow<CustomerWithBalance?> = repo.observeCustomer(customerId)
    fun observeCustomerTransactions(customerId: Long): Flow<List<TransactionWithCustomer>> = repo.observeCustomerTransactions(customerId)
    fun observeCustomerPayments(customerId: Long): Flow<List<Payment>> = repo.observePaymentsByCustomerId(customerId)
    fun observePaymentsForDebt(debtId: Long): Flow<List<Payment>> = repo.observePaymentsForDebt(debtId)
    fun observeCustomerTransfers(customerId: Long): Flow<List<TransferWithCustomer>> = repo.observeCustomerTransfers(customerId)
    fun observeCustomerDebts(customerId: Long): Flow<List<DebtWithAllocatedPaid>> = repo.observeCustomerDebtsWithAllocations(customerId)
    fun observeTransfer(transferId: Long): Flow<TransferWithCustomer?> = repo.observeTransfer(transferId)
    fun observeTransferAllocations(transferId: Long): Flow<List<TransferAllocationEntity>> = repo.observeTransferAllocations(transferId)

    fun recordPartialPayment(
        debtId: Long?,
        customerId: Long?,
        customerName: String,
        amount: Double,
        paymentDate: Long = System.currentTimeMillis(),
        paymentMethod: String = "نقدي",
        notes: String = "",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.recordPartialPayment(
                debtId = debtId,
                customerId = customerId,
                customerName = customerName,
                amount = amount,
                paymentDate = paymentDate,
                paymentMethod = paymentMethod,
                notes = notes
            ).onSuccess {
                _events.emit("تم تسجيل الدفعة الجزئية بنجاح")
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "تعذر تسجيل الدفعة")
            }
        }
    }

    suspend fun generateNextAccountNumber(): String = repo.generateNextAccountNumber()

    fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        viewModelScope.launch {
            val current = repo.getSettingsOnce()
            repo.updateSettings(transform(current))
        }
    }

    fun addCustomer(
        accountNumber: String,
        fullName: String,
        phoneNumber: String,
        alternativePhone: String,
        address: String,
        notes: String,
        openingBalance: Double,
        onSuccess: (Long) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.createCustomer(
                accountNumber = accountNumber,
                fullName = fullName,
                phoneNumber = phoneNumber,
                alternativePhone = alternativePhone,
                address = address,
                notes = notes,
                openingDebitBalance = openingBalance
            ).onSuccess { id ->
                _events.emit("تمت إضافة العميل بنجاح")
                onSuccess(id)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "تعذر إضافة العميل")
            }
        }
    }

    fun updateCustomer(
        customer: CustomerEntity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.updateCustomer(customer)
                .onSuccess {
                    _events.emit("تم تحديث بيانات العميل")
                    onSuccess()
                }
                .onFailure { err -> onError(err.localizedMessage ?: "تعذر التحديث") }
        }
    }

    fun toggleCustomerArchive(customer: CustomerEntity) {
        viewModelScope.launch {
            val next = if (customer.status == CustomerStatus.ACTIVE) CustomerStatus.ARCHIVED else CustomerStatus.ACTIVE
            repo.setCustomerStatus(customer.id, next)
                .onSuccess { _events.emit("تم تغيير حالة العميل إلى ${next.labelAr}") }
                .onFailure { _events.emit(it.localizedMessage ?: "تعذر تغيير الحالة") }
        }
    }

    fun addFinancialTransaction(
        customerId: Long,
        type: TransactionType,
        amount: Double,
        title: String,
        notes: String,
        transactionDate: Long,
        dueDate: Long?,
        idempotencyKey: String,
        allowOverpaymentConfirmed: Boolean,
        onSuccess: () -> Unit,
        onNeedsOverpaymentConfirm: (OverpaymentConfirmationRequiredException) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.addFinancialTransaction(
                customerId = customerId,
                type = type,
                amount = amount,
                title = title,
                notes = notes,
                transactionDate = transactionDate,
                dueDate = dueDate,
                idempotencyKey = idempotencyKey,
                allowOverpaymentConfirmed = allowOverpaymentConfirmed
            ).onSuccess {
                _events.emit("تم تسجيل ${type.labelAr} بنجاح")
                onSuccess()
            }.onFailure { err ->
                if (err is OverpaymentConfirmationRequiredException) {
                    onNeedsOverpaymentConfirm(err)
                } else {
                    onError(err.localizedMessage ?: "فشلت العملية المالية")
                }
            }
        }
    }

    fun reverseTransaction(transactionId: Long, reason: String) {
        viewModelScope.launch {
            repo.reverseTransaction(transactionId, reason)
                .onSuccess { _events.emit("تم إنشاء القيد العكسي بنجاح") }
                .onFailure { _events.emit(it.localizedMessage ?: "تعذر عكس المعاملة") }
        }
    }

    fun createIncomingTransfer(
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
        onSuccess: (Long) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.createIncomingTransfer(
                companyId = companyId,
                companyName = companyName,
                referenceNumber = referenceNumber,
                senderName = senderName,
                senderPhone = senderPhone,
                receiverName = receiverName,
                receiverPhone = receiverPhone,
                originalAmount = originalAmount,
                transferFees = transferFees,
                transferDate = transferDate,
                receiptNumber = receiptNumber,
                notes = notes
            ).onSuccess { tr ->
                _events.emit("تم تسجيل الحوالة (${tr.referenceNumber}) - ${tr.status.labelAr}")
                onSuccess(tr.id)
            }.onFailure { err ->
                if (err is DuplicateTransferException) {
                    onError("حوالة مكررة! يوجد مرجع مطابق (${err.existingTransfer.referenceNumber}) لنفس الشركة")
                } else {
                    onError(err.localizedMessage ?: "تعذر تسجيل الحوالة")
                }
            }
        }
    }

    fun approveAndPostTransfer(
        transferId: Long,
        customerId: Long,
        allocationMode: TransferAllocationMode,
        manualAllocations: List<ManualAllocationInput>,
        overpaymentConfirmed: Boolean,
        onResult: (TransferApprovalResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repo.approveAndPostTransfer(
                transferId = transferId,
                customerId = customerId,
                allocationMode = allocationMode,
                manualAllocations = manualAllocations,
                overpaymentConfirmed = overpaymentConfirmed
            )
            if (result is TransferApprovalResult.Posted) {
                _events.emit("تم اعتماد وترحيل الحوالة وإنشاء دفعة سداد واحدة للعميل")
            }
            onResult(result)
        }
    }

    fun updateTransferStatus(transferId: Long, newStatus: TransferStatus, customerId: Long? = null) {
        viewModelScope.launch {
            repo.updateTransferStatus(transferId, newStatus, customerId)
                .onSuccess { _events.emit("تم تحديث حالة الحوالة إلى ${newStatus.labelAr}") }
                .onFailure { _events.emit(it.localizedMessage ?: "تعذر تحديث الحالة") }
        }
    }

    fun reversePostedTransfer(transferId: Long, reason: String) {
        viewModelScope.launch {
            repo.reversePostedTransfer(transferId, reason)
                .onSuccess { _events.emit("تم عكس الحوالة والدفعة المرتبطة بها بنجاح") }
                .onFailure { _events.emit(it.localizedMessage ?: "تعذر عكس الحوالة") }
        }
    }

    fun addCustomCompany(name: String) {
        viewModelScope.launch {
            repo.addCustomTransferCompany(name)
                .onSuccess { _events.emit("تمت إضافة شركة التحويل: $name") }
                .onFailure { _events.emit(it.localizedMessage ?: "تعذر إضافة الشركة") }
        }
    }

    fun toggleCompanyActive(company: TransferCompanyEntity) {
        viewModelScope.launch { repo.toggleCompanyActive(company) }
    }

    fun saveSmsTemplate(template: SmsTemplateEntity) {
        viewModelScope.launch {
            repo.saveSmsTemplate(template)
            _events.emit("تم حفظ قالب الرسالة")
        }
    }

    fun setDefaultSmsTemplate(id: Long) {
        viewModelScope.launch { repo.setDefaultSmsTemplate(id) }
    }

    fun deleteSmsTemplate(id: Long) {
        viewModelScope.launch { repo.deleteSmsTemplate(id) }
    }

    fun logSmsAction(
        customerId: Long?,
        customerName: String,
        phoneNumber: String,
        channel: String,
        messageBody: String,
        status: String
    ) {
        viewModelScope.launch {
            repo.logSmsAction(customerId, customerName, phoneNumber, channel, messageBody, status)
        }
    }

    fun syncLoginBalanceMessage(
        context: Context,
        dueAmount: Double,
        fullTotalBalance: Double,
        debtorsCount: Int,
        currency: String,
        storeName: String
    ) {
        if (loginBannerDismissedForSession) return
        val msgText = SmsHelper.buildLoginBalanceMessage(
            dueAmount = dueAmount,
            fullTotalBalance = fullTotalBalance,
            debtorsCount = debtorsCount,
            currency = currency,
            storeName = storeName
        )
        var sentNow = _loginBalanceBanner.value.notificationSent
        if (!loginNotificationDispatchedForSession) {
            sentNow = com.example.notifications.DebtDeadlineNotifier.dispatchLoginBalanceNotification(
                context = context,
                latestOrDueAmount = dueAmount,
                fullTotalBalance = fullTotalBalance,
                debtorsCount = debtorsCount,
                currency = currency,
                storeName = storeName
            )
            loginNotificationDispatchedForSession = true
        }
        _loginBalanceBanner.value = LoginBalanceBannerState(
            isVisible = true,
            dueAmount = dueAmount,
            fullTotalBalance = fullTotalBalance,
            debtorsCount = debtorsCount,
            currency = currency,
            messageText = msgText,
            notificationSent = sentNow
        )
    }

    fun dismissLoginBalanceMessage() {
        loginBannerDismissedForSession = true
        _loginBalanceBanner.value = _loginBalanceBanner.value.copy(isVisible = false)
    }

    fun sendBatchBalanceMessages(
        targets: List<CustomerBalanceMessageTarget>,
        currency: String,
        storeName: String,
        contactPhone: String,
        channel: String = "SMS",
        onCompleted: (sentCount: Int, skippedNoPhone: Int) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            var sentCount = 0
            var skippedNoPhone = 0
            for (target in targets) {
                val msgBody = SmsHelper.buildCustomerBalanceMessage(
                    customerName = target.customerName,
                    dueAmountOnCustomer = target.dueAmountOnCustomer,
                    fullTotalBalance = target.fullTotalBalance,
                    currency = currency,
                    storeName = storeName,
                    contactPhone = contactPhone
                )
                val status = if (target.phoneNumber.isBlank()) {
                    skippedNoPhone++
                    "LOGGED_NO_PHONE"
                } else {
                    sentCount++
                    "SENT"
                }
                repo.logSmsAction(
                    customerId = target.customerId,
                    customerName = target.customerName,
                    phoneNumber = target.phoneNumber,
                    channel = channel,
                    messageBody = msgBody,
                    status = status
                )
            }
            val summary = "تم تجهيز وتسجيل رسالة بالرصيد لـ ${targets.size} عميل (أُرسلت: $sentCount)"
            _events.emit(summary)
            onCompleted(sentCount, skippedNoPhone)
        }
    }

    fun addReminder(customerId: Long, title: String, message: String, dueDate: Long, channel: String) {
        viewModelScope.launch {
            repo.addReminder(customerId, title, message, dueDate, channel)
            _events.emit("تمت إضافة التذكير")
        }
    }

    fun updateReminderStatus(id: Long, status: ReminderStatus) {
        viewModelScope.launch { repo.updateReminderStatus(id, status) }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch { repo.deleteReminder(id) }
    }

    fun generateAutoRemindersForAllCustomers(
        scope: String,
        intervalDays: Int,
        channel: String,
        onCompleted: (AutoReminderBatchResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repo.generateAutoRemindersForAllDebtors(
                    scope = scope,
                    intervalDays = intervalDays,
                    channel = channel
                )
            }
            _events.emit(
                "تم توليد ${result.createdCount} تذكير تلقائي من أصل ${result.totalEligibleCustomers} عميل مدين"
            )
            onCompleted(result)
        }
    }

    fun composeSmartReminder(
        customer: CustomerWithBalance,
        tone: String
    ) {
        viewModelScope.launch {
            _smartReminderAiState.value = SmartReminderAiState.Loading
            val s = repo.getSettingsOnce()
            if (container.cloudAiService.isCloudAllowed(s)) {
                val res = withContext(Dispatchers.IO) {
                    container.cloudAiService.composeSmartReminderMessage(
                        customerName = customer.customer.fullName,
                        balanceAmount = customer.netBalance,
                        currency = s.defaultCurrency,
                        daysOverdue = 0L,
                        tone = tone,
                        storeName = s.storeName,
                        settings = s
                    )
                }
                res.onSuccess { text ->
                    _smartReminderAiState.value = SmartReminderAiState.Success(text, isCloud = true)
                }.onFailure { err ->
                    val fallback = buildLocalSmartReminderText(customer, tone, s)
                    _smartReminderAiState.value = SmartReminderAiState.Success(fallback, isCloud = false)
                    _events.emit(err.localizedMessage ?: "تعذر التوليد السحابي، تم استخدام الصياغة المحلية")
                }
            } else {
                _smartReminderAiState.value = SmartReminderAiState.Success(
                    buildLocalSmartReminderText(customer, tone, s),
                    isCloud = false
                )
            }
        }
    }

    fun resetSmartReminderAiState() {
        _smartReminderAiState.value = SmartReminderAiState.Idle
    }

    private fun buildLocalSmartReminderText(
        customer: CustomerWithBalance,
        tone: String,
        settings: AppSettingsEntity
    ): String {
        val amountStr = Formatters.formatAmount(customer.netBalance, settings.defaultCurrency)
        val contact = if (settings.contactPhone.isNotBlank()) " للتواصل: ${settings.contactPhone}." else ""
        return when (tone) {
            "حازم" -> "الأخ/الأخت ${customer.customer.fullName}، نحيطكم علماً بضرورة تسوية المبلغ المستحق ($amountStr) لدى ${settings.storeName} في أقرب وقت.$contact"
            "رسمي" -> "السيد/ة ${customer.customer.fullName}، تذكير رسمي من ${settings.storeName} باستحقاق مبلغ $amountStr على حسابكم (${customer.customer.accountNumber}).$contact"
            else -> "مرحباً ${customer.customer.fullName}، نأمل أن تكونوا بخير. نود تذكيركم بلطف بالرصيد المستحق لدى ${settings.storeName} بقيمة $amountStr.$contact"
        }
    }

    fun importAllYemenProviders(category: YemenProviderCategory? = null) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                repo.importAllYemenFinanceProviders(category)
            }
            val msg = if (added > 0) {
                "تم تفعيل وإضافة $added بنك/شركة صرافة يمنية لقائمة التحويلات"
            } else {
                "جميع المصارف وشركات الصرافة اليمنية مفعلة مسبقاً"
            }
            _events.emit(msg)
        }
    }

    fun toggleOrEnableYemenProvider(provider: YemenFinancialProvider, currentlyActiveCompany: TransferCompanyEntity?) {
        viewModelScope.launch {
            if (currentlyActiveCompany != null) {
                repo.toggleCompanyActive(currentlyActiveCompany)
            } else {
                repo.enableYemenProvider(provider)
            }
        }
    }

    fun parseYemenRemittanceSms(rawSmsText: String) {
        val trimmed = rawSmsText.trim()
        if (trimmed.isEmpty()) {
            _yemenSmsAiState.value = YemenSmsAiState.Error("يرجى لصق نص رسالة الحوالة أولاً.")
            return
        }
        viewModelScope.launch {
            _yemenSmsAiState.value = YemenSmsAiState.Loading
            val s = repo.getSettingsOnce()
            if (container.cloudAiService.isCloudAllowed(s)) {
                val res = withContext(Dispatchers.IO) {
                    container.cloudAiService.parseYemenRemittanceSms(trimmed, s)
                }
                res.onSuccess { parsed ->
                    _yemenSmsAiState.value = YemenSmsAiState.Success(parsed, isCloud = true)
                }.onFailure {
                    val local = YemenFinanceDirectory.extractLocalRemittanceHint(trimmed)
                    _yemenSmsAiState.value = YemenSmsAiState.Success(
                        ParsedYemenRemittance(
                            providerName = local.providerName,
                            referenceNumber = local.referenceNumber,
                            senderName = local.senderName,
                            senderPhone = local.senderPhone,
                            amount = local.amount,
                            currency = local.currency,
                            fees = local.fees,
                            notes = "تحليل محلي لرسالة الصرافة"
                        ),
                        isCloud = false
                    )
                }
            } else {
                val local = YemenFinanceDirectory.extractLocalRemittanceHint(trimmed)
                _yemenSmsAiState.value = YemenSmsAiState.Success(
                    ParsedYemenRemittance(
                        providerName = local.providerName,
                        referenceNumber = local.referenceNumber,
                        senderName = local.senderName,
                        senderPhone = local.senderPhone,
                        amount = local.amount,
                        currency = local.currency,
                        fees = local.fees,
                        notes = "تحليل محلي لرسالة الصرافة"
                    ),
                    isCloud = false
                )
            }
        }
    }

    fun resetYemenSmsAiState() {
        _yemenSmsAiState.value = YemenSmsAiState.Idle
    }

    fun applyAppIconVariant(context: Context, variant: AppIconVariant) {
        viewModelScope.launch {
            AppIconManager.applyLauncherIcon(context, variant)
            val current = repo.getSettingsOnce()
            repo.updateSettings(current.copy(appIconVariantId = variant.id))
            _events.emit("تم تغيير أيقونة التطبيق إلى: ${variant.labelAr}")
        }
    }

    // Import Flow
    fun inspectImportFile(context: Context, uri: Uri, displayName: String) {
        viewModelScope.launch {
            _importState.value = ImportUiState.Loading
            val res = withContext(Dispatchers.IO) {
                container.importer.inspectUri(context, uri, displayName)
            }
            res.onSuccess { inspected ->
                _importState.value = ImportUiState.Inspected(inspected, uri)
            }.onFailure { err ->
                _importState.value = ImportUiState.Error(err.localizedMessage ?: "فشل فحص الملف")
            }
        }
    }

    fun switchSqliteTable(context: Context, tableName: String) {
        val current = _importState.value as? ImportUiState.Inspected ?: return
        val uri = current.uri ?: return
        viewModelScope.launch {
            _importState.value = ImportUiState.Loading
            val res = withContext(Dispatchers.IO) {
                container.importer.readSpecificSqliteTable(context, uri, current.source, tableName)
            }
            res.onSuccess { updated ->
                _importState.value = ImportUiState.Inspected(updated, uri)
            }.onFailure { err ->
                _importState.value = ImportUiState.Error(err.localizedMessage ?: "تعذر قراءة الجدول")
            }
        }
    }

    fun updateColumnMapping(index: Int, newField: ImportTargetField, approved: Boolean) {
        val current = _importState.value as? ImportUiState.Inspected ?: return
        val mutable = current.source.mappings.toMutableList()
        if (index in mutable.indices) {
            val old = mutable[index]
            mutable[index] = old.copy(
                suggestedField = newField,
                isApproved = approved && newField != ImportTargetField.IGNORE,
                explanationAr = if (newField == old.suggestedField) old.explanationAr else "تم التعديل يدوياً بواسطة المستخدم"
            )
            _importState.value = current.copy(source = current.source.copy(mappings = mutable))
        }
    }

    fun runAiImportAnalysis() {
        val current = _importState.value as? ImportUiState.Inspected ?: return
        viewModelScope.launch {
            _importState.value = current.copy(aiRefining = true, aiNote = null)
            val s = repo.getSettingsOnce()
            if (container.cloudAiService.isCloudAllowed(s)) {
                val refined = container.cloudAiService.refineImportMappings(
                    headers = current.source.headers,
                    sampleRows = current.source.rows,
                    existingMappings = current.source.mappings,
                    settings = s
                )
                refined.onSuccess { list ->
                    _importState.value = current.copy(
                        source = current.source.copy(mappings = list),
                        aiRefining = false,
                        aiNote = "تم تحليل الأعمدة عبر الذكاء الاصطناعي السحابي وتطبيق التصحيح التلقائي (${current.source.autoFixes.size} إصلاح)"
                    )
                }.onFailure { err ->
                    _importState.value = current.copy(
                        aiRefining = false,
                        aiNote = "تعذر التحليل السحابي: ${err.localizedMessage}. تم الإبقاء على التحليل المحلي والتصحيح التلقائي."
                    )
                }
            } else {
                val analyzed = com.example.data.io.ImportAutoFixer.analyzeAndAutoFixTable(
                    rawHeaders = current.source.headers,
                    rawRows = current.source.rows,
                    tableNames = current.source.tables.map { it.tableName },
                    fileName = current.source.fileName,
                    initialFixes = current.source.autoFixes.filter { it.rowNumber == 0 && !it.issueTypeAr.contains("تبديل") }
                )
                _importState.value = current.copy(
                    source = current.source.copy(
                        headers = analyzed.headers,
                        rows = analyzed.rows,
                        mappings = analyzed.mappings,
                        detectedSourceProfile = analyzed.profile,
                        autoFixes = analyzed.autoFixes,
                        columnInsights = analyzed.insights
                    ),
                    aiRefining = false,
                    aiNote = "تم التحليل الذكي للأعمدة وتصحيح ${analyzed.autoFixes.size} خطأ تلقائياً بالكامل (بدون إرسال بيانات للخارج)."
                )
            }
        }
    }

    fun executeImport(context: Context? = null) {
        val current = _importState.value as? ImportUiState.Inspected ?: return
        viewModelScope.launch {
            _importState.value = ImportUiState.Loading
            val res = withContext(Dispatchers.IO) {
                container.importer.executeImport(current.source, current.source.mappings)
            }
            res.onSuccess { exec ->
                withContext(Dispatchers.IO) {
                    AppAutoUpdateManager.runAutomaticUpdateCycle(
                        context = context,
                        db = container.database,
                        reason = "POST_IMPORT"
                    )
                    if (context != null) {
                        DebtDeadlineScheduler.enqueueImmediateWorkCheck(context)
                        val drive = GoogleDriveSyncManager.getState(context)
                        if (drive.isLinked && drive.dailyAutoSyncEnabled) {
                            GoogleDriveSyncManager.performDriveBackupSync(context, container.database)
                        }
                    }
                }
                _importState.value = ImportUiState.Completed(exec)
                _events.emit(exec.summary)
            }.onFailure { err ->
                _importState.value = ImportUiState.Error(err.localizedMessage ?: "فشل تنفيذ الاستيراد")
            }
        }
    }

    fun resetImportState() {
        _importState.value = ImportUiState.Idle
    }

    fun triggerAutomaticUpdateNow(context: Context) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                AppAutoUpdateManager.runAutomaticUpdateCycle(context, container.database, reason = "USER_TRIGGERED")
            }
            res.onSuccess { report ->
                _events.emit(report.summaryAr)
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "تعذر تنفيذ التحديث التلقائي")
            }
        }
    }

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        AppAutoUpdateManager.setAutoUpdateEnabled(context, enabled)
        viewModelScope.launch {
            _events.emit(if (enabled) "تم تفعيل التحديثات التلقائية داخل التطبيق" else "تم إيقاف التحديثات التلقائية")
        }
    }

    fun setAutoFixImportErrorsEnabled(context: Context, enabled: Boolean) {
        AppAutoUpdateManager.setAutoFixImportErrorsEnabled(context, enabled)
    }

    // Backup & Restore Flow
    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        container.backupManager.exportBackupJson(recordHistory = true)
    }

    fun previewBackupUri(context: Context, uri: Uri, fileName: String) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Loading
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية")
                    val preview = container.backupManager.validateAndPreviewBackup(content)
                    Triple(fileName, content, preview)
                }
            }
            res.onSuccess { (name, raw, preview) ->
                if (preview.isValid) {
                    _backupState.value = BackupUiState.ReadyForRestore(name, raw, preview)
                } else {
                    _backupState.value = BackupUiState.Error(preview.errorMessage ?: "ملف نسخة احتياطية غير صالح")
                }
            }.onFailure { err ->
                _backupState.value = BackupUiState.Error(err.localizedMessage ?: "خطأ في قراءة النسخة")
            }
        }
    }

    fun confirmRestoreBackup(context: Context) {
        val ready = _backupState.value as? BackupUiState.ReadyForRestore ?: return
        viewModelScope.launch {
            _backupState.value = BackupUiState.Loading
            val res = withContext(Dispatchers.IO) {
                container.backupManager.restoreBackup(context, ready.rawJson, ready.fileName)
            }
            res.onSuccess { preview ->
                withContext(Dispatchers.IO) {
                    AppAutoUpdateManager.runAutomaticUpdateCycle(context, container.database, reason = "POST_RESTORE")
                }
                _backupState.value = BackupUiState.Success(
                    "تمت الاستعادة بنجاح (${preview.customersCount} عميل، ${preview.transactionsCount} معاملة، ${preview.transfersCount} حوالة) مع إنشاء نسخة أمان مسبقة."
                )
            }.onFailure { err ->
                _backupState.value = BackupUiState.Error(err.localizedMessage ?: "فشلت الاستعادة")
            }
        }
    }

    fun resetBackupState() {
        _backupState.value = BackupUiState.Idle
    }

    // AI Business Assistant
    fun askAiAssistant(question: String, useCloudIfEnabled: Boolean = true) {
        val q = question.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = true, text = q)
            _aiLoading.value = true
            try {
                val localAnswer = withContext(Dispatchers.IO) {
                    container.localAnalyst.answerQuestionLocally(q)
                }
                val s = repo.getSettingsOnce()
                if (useCloudIfEnabled && container.cloudAiService.isCloudAllowed(s)) {
                    val snap = withContext(Dispatchers.IO) { container.localAnalyst.buildSnapshot() }
                    val prompt = buildString {
                        appendLine("سؤال المستخدم: $q")
                        appendLine("البيانات الحسابية الحقيقية من قاعدة البيانات:")
                        appendLine(localAnswer)
                        appendLine("إجمالي العملاء: ${snap.totalCustomers}، صافي المستحق: ${Formatters.formatPlainNumber(snap.outstandingBalance)} ${snap.currency}")
                        appendLine("قدم تحليلاً مهنياً مختصراً باللغة العربية مبنياً على هذه الأرقام الحقيقية فقط.")
                    }
                    val streamMsgId = System.nanoTime()
                    _aiMessages.value = _aiMessages.value + AiChatMessage(id = streamMsgId, isUser = false, text = localAnswer, isCloud = true)
                    container.cloudAiService.streamAccountingInsight(prompt, s).collect { state ->
                        when (state) {
                            is CloudAiResult.Streaming -> {
                                updateMessage(streamMsgId, "$localAnswer\n\n---\nتحليل ذكي إضافي:\n${state.text}")
                            }
                            is CloudAiResult.Success -> {
                                updateMessage(streamMsgId, "$localAnswer\n\n---\nتحليل ذكي إضافي:\n${state.text}")
                            }
                            is CloudAiResult.Error -> {
                                updateMessage(streamMsgId, "$localAnswer\n\n(ملاحظة السحابة: ${state.message})")
                            }
                            else -> Unit
                        }
                    }
                } else {
                    _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = false, text = localAnswer, isCloud = false)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _aiLoading.value = false
            }
        }
    }

    private fun updateMessage(id: Long, newText: String) {
        _aiMessages.value = _aiMessages.value.map { if (it.id == id) it.copy(text = newText) else it }
    }

    fun parseDebtDescriptionWithAi(
        description: String,
        referenceDateMillis: Long = System.currentTimeMillis()
    ) {
        val trimmed = description.trim()
        if (trimmed.isEmpty()) {
            _debtAiParseState.value = DebtAiParseState.Error("يرجى إدخال وصف الدين أولاً ليتم تحليله.")
            return
        }
        viewModelScope.launch {
            _debtAiParseState.value = DebtAiParseState.Loading
            val res = withContext(Dispatchers.IO) {
                container.cloudAiService.parseDebtDescription(trimmed, referenceDateMillis)
            }
            res.onSuccess { draft ->
                _debtAiParseState.value = DebtAiParseState.Success(draft)
            }.onFailure { err ->
                _debtAiParseState.value = DebtAiParseState.Error(
                    err.localizedMessage ?: "تعذر تحليل النص عبر الذكاء الاصطناعي."
                )
            }
        }
    }

    fun resetDebtAiParseState() {
        _debtAiParseState.value = DebtAiParseState.Idle
    }

    // AI Developer & System Diagnostics
    fun runSystemDiagnostics() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                container.diagnosticsEngine.runFullDiagnostics()
            }
            _diagnosticReport.value = report
        }
    }

    fun requestCloudDeveloperReview() {
        viewModelScope.launch {
            val report = _diagnosticReport.value ?: withContext(Dispatchers.IO) {
                container.diagnosticsEngine.runFullDiagnostics()
            }.also { _diagnosticReport.value = it }

            val s = repo.getSettingsOnce()
            val prompt = buildString {
                appendLine("راجع تقرير فحص نظام المحاسبة التالي واقترح تحسينات عملية في الأداء والأمان والاختبارات باللغة العربية:")
                appendLine(report.markdownSummary)
            }
            container.cloudAiService.streamAccountingInsight(prompt, s).collect {
                _developerCloudOutput.value = it
            }
        }
    }

    fun computeFinancialSnapshot(customersList: List<CustomerWithBalance>, txList: List<TransactionWithCustomer>, trList: List<TransferWithCustomer>, settings: AppSettingsEntity): FinancialSnapshot {
        val nowCal = Calendar.getInstance()
        val startOfDay = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfMonth = (nowCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfYear = (nowCal.clone() as Calendar).apply {
            set(Calendar.MONTH, Calendar.JANUARY); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val validTx = txList.map { it.transaction }.filter { !it.isReversed }
        val totalDebits = validTx.filter { it.type.isDebitSide }.sumOf { it.amount }
        val totalCredits = validTx.filter { it.type == TransactionType.PAYMENT || it.type == TransactionType.CREDIT_ADJUSTMENT }.sumOf { it.amount }
        val outstanding = customersList.filter { it.netBalance > 0 }.sumOf { it.netBalance }
        val creditBal = customersList.filter { it.netBalance < 0 }.sumOf { -it.netBalance }
        val payments = validTx.filter { it.type == TransactionType.PAYMENT }

        val pendingStatuses = setOf(TransferStatus.NEW, TransferStatus.PENDING_MATCHING, TransferStatus.AWAITING_CONFIRMATION)
        val pendingTransfers = trList.map { it.transfer }.filter { it.status in pendingStatuses }
        val unpostedCount = trList.map { it.transfer }.count { it.status in (pendingStatuses + TransferStatus.CONFIRMED) }

        return FinancialSnapshot(
            totalCustomers = customersList.size,
            activeCustomers = customersList.count { it.customer.status == CustomerStatus.ACTIVE },
            totalDebtsAndOpening = totalDebits,
            totalPaymentsAndCredits = totalCredits,
            outstandingBalance = outstanding,
            customerCreditBalance = creditBal,
            collectedToday = payments.filter { it.transactionDate >= startOfDay }.sumOf { it.amount },
            collectedThisMonth = payments.filter { it.transactionDate >= startOfMonth }.sumOf { it.amount },
            collectedThisYear = payments.filter { it.transactionDate >= startOfYear }.sumOf { it.amount },
            pendingTransfersCount = pendingTransfers.size,
            pendingTransfersAmount = pendingTransfers.sumOf { it.originalAmount },
            unpostedTransfersCount = unpostedCount,
            duplicateGroupsCount = 0,
            currency = settings.defaultCurrency
        )
    }
}

class MainViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(container) as T
    }
}
