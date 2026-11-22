package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.dao.DebtDao
import com.example.data.local.dao.PaymentDao
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.Payment
import com.example.domain.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CustomerDebtSummary(
    val customerName: String,
    val totalDebt: Double,
    val totalPaid: Double,
    val remainingDebt: Double,
    val debtCount: Int,
    val overdueCount: Int
)

data class DebtDashboardUiState(
    val debts: List<Debt> = emptyList(),
    val filteredDebts: List<Debt> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val customerSummaries: List<CustomerDebtSummary> = emptyList(),
    val selectedStatusFilter: String? = null,
    val searchQuery: String = "",
    val totalPendingAmount: Double = 0.0,
    val totalPaidAmount: Double = 0.0,
    val totalPartialPaymentsAmount: Double = 0.0,
    val globalOutstandingDebt: Double = 0.0,
    val pendingCount: Int = 0,
    val paidCount: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val lastActionMessage: String? = null
)

private data class DebtOperationMeta(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val lastActionMessage: String? = null
)

class DebtViewModel(
    private val debtDao: DebtDao,
    private val paymentDao: PaymentDao? = null
) : ViewModel() {

    private val _selectedStatusFilter = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _opMeta = MutableStateFlow(DebtOperationMeta())

    val debts: StateFlow<List<Debt>> = debtDao.observeAllDebts().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val payments: StateFlow<List<Payment>> = (paymentDao?.observeAllPayments() ?: flowOf(emptyList())).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _fetchedSnapshotCount = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<DebtDashboardUiState> = combine(
        combine(
            debtDao.observeAllDebts(),
            paymentDao?.observeAllPayments() ?: flowOf(emptyList()),
            debtDao.observeTotalOutstandingDebtAmount(DebtStatuses.PAID)
        ) { allDebts, allPayments, _ -> allDebts to allPayments },
        _selectedStatusFilter,
        _searchQuery,
        _opMeta
    ) { (allDebts, allPayments), statusFilter, query, opMeta ->
        val now = System.currentTimeMillis()
        val trimmedQuery = query.trim()
        val filtered = allDebts.filter { debt ->
            val matchesStatus = when (statusFilter) {
                null -> true
                DebtStatuses.PENDING -> debt.status != DebtStatuses.PAID
                DebtStatuses.PAID -> debt.status == DebtStatuses.PAID
                else -> debt.status == statusFilter
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                debt.customerName.contains(trimmedQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }

        // Aggregate total debt & payments per customer (normalized customerName)
        val debtsByNormName = allDebts.groupBy { Formatters.normalizeName(it.customerName) }
        val paymentsByNormName = allPayments.groupBy { Formatters.normalizeName(it.customerName) }
        val allNormCustomers = (debtsByNormName.keys + paymentsByNormName.keys).filter { it.isNotBlank() }

        val customerSummaries = allNormCustomers.map { normName ->
            val custDebts = debtsByNormName[normName].orEmpty()
            val custPayments = paymentsByNormName[normName].orEmpty()
            val displayName = custDebts.firstOrNull()?.customerName
                ?: custPayments.firstOrNull()?.customerName
                ?: normName

            val totalDebt = custDebts.sumOf { it.amount }
            val paidViaStatus = custDebts.filter { it.status == DebtStatuses.PAID }.sumOf { it.amount }
            val partialPaymentsSum = custPayments.sumOf { p ->
                val linkedDebt = p.debtId?.let { did -> custDebts.firstOrNull { it.id == did } }
                if (linkedDebt != null && linkedDebt.status == DebtStatuses.PAID) 0.0 else p.amount
            }
            val effectivePaid = (paidViaStatus + partialPaymentsSum).coerceAtMost(totalDebt)
            val remaining = (totalDebt - effectivePaid).coerceAtLeast(0.0)
            val overdue = custDebts.count {
                it.status != DebtStatuses.PAID &&
                    ((it.dueDate != null && it.dueDate < now) || it.status == DebtStatuses.OVERDUE)
            }
            CustomerDebtSummary(
                customerName = displayName,
                totalDebt = totalDebt,
                totalPaid = effectivePaid,
                remainingDebt = remaining,
                debtCount = custDebts.size,
                overdueCount = overdue
            )
        }.sortedByDescending { it.remainingDebt }

        val globalOutstanding = customerSummaries.sumOf { it.remainingDebt }
        val paidDebts = allDebts.filter { it.status == DebtStatuses.PAID }
        val pendingDebts = allDebts.filter { it.status != DebtStatuses.PAID }
        val totalPartialSum = allPayments.sumOf { it.amount }

        DebtDashboardUiState(
            debts = allDebts,
            filteredDebts = filtered,
            payments = allPayments,
            customerSummaries = customerSummaries,
            selectedStatusFilter = statusFilter,
            searchQuery = query,
            totalPendingAmount = globalOutstanding,
            totalPaidAmount = paidDebts.sumOf { it.amount } + customerSummaries.sumOf {
                (it.totalPaid - paidDebts.filter { d ->
                    Formatters.normalizeName(d.customerName) == Formatters.normalizeName(it.customerName)
                }.sumOf { d -> d.amount }).coerceAtLeast(0.0)
            },
            totalPartialPaymentsAmount = totalPartialSum,
            globalOutstandingDebt = globalOutstanding,
            pendingCount = pendingDebts.size,
            paidCount = paidDebts.size,
            isLoading = opMeta.isLoading,
            errorMessage = opMeta.errorMessage,
            lastActionMessage = opMeta.lastActionMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DebtDashboardUiState()
    )

    fun fetchDebts(onResult: ((List<Debt>) -> Unit)? = null) {
        viewModelScope.launch {
            _opMeta.value = _opMeta.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                debtDao.getAllDebtsOnce()
            }.onSuccess { fetched ->
                _fetchedSnapshotCount.value = fetched.size
                _opMeta.value = _opMeta.value.copy(
                    isLoading = false,
                    errorMessage = null,
                    lastActionMessage = "تم جلب ${fetched.size} سجل دين من قاعدة البيانات"
                )
                onResult?.invoke(fetched)
            }.onFailure { err ->
                _opMeta.value = _opMeta.value.copy(
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "تعذر جلب سجلات الديون من قاعدة البيانات"
                )
            }
        }
    }

    fun getDebtById(debtId: Long, onResult: (Debt?) -> Unit) {
        viewModelScope.launch {
            onResult(runCatching { debtDao.getDebtById(debtId) }.getOrNull())
        }
    }

    fun setStatusFilter(status: String?) {
        _selectedStatusFilter.value = status
    }

    fun cycleStatusFilter() {
        _selectedStatusFilter.value = when (_selectedStatusFilter.value) {
            null -> DebtStatuses.PENDING
            DebtStatuses.PENDING -> DebtStatuses.PAID
            else -> null
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearMessages() {
        _opMeta.value = _opMeta.value.copy(errorMessage = null, lastActionMessage = null)
    }

    fun addDebt(
        customerName: String,
        amount: Double,
        dueDate: Long? = null,
        status: String = DebtStatuses.PENDING
    ) {
        val cleanName = customerName.trim()
        if (cleanName.isBlank()) {
            _opMeta.value = _opMeta.value.copy(errorMessage = "يرجى إدخال اسم العميل")
            return
        }
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
            _opMeta.value = _opMeta.value.copy(errorMessage = "يرجى إدخال مبلغ صحيح أكبر من صفر")
            return
        }
        viewModelScope.launch {
            _opMeta.value = _opMeta.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                debtDao.insertDebt(
                    Debt(
                        customerName = cleanName,
                        amount = amount,
                        dueDate = dueDate,
                        status = status
                    )
                )
            }.onSuccess {
                _opMeta.value = _opMeta.value.copy(
                    isLoading = false,
                    lastActionMessage = "تمت إضافة سجل الدين للعميل ($cleanName)"
                )
            }.onFailure { err ->
                _opMeta.value = _opMeta.value.copy(
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "تعذر حفظ سجل الدين"
                )
            }
        }
    }

    fun updateDebt(debt: Debt) {
        if (debt.customerName.isBlank() || debt.amount <= 0.0) {
            _opMeta.value = _opMeta.value.copy(errorMessage = "بيانات الدين غير مكتملة")
            return
        }
        viewModelScope.launch {
            runCatching {
                debtDao.updateDebt(debt.copy(customerName = debt.customerName.trim()))
            }.onSuccess {
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = null,
                    lastActionMessage = "تم تحديث سجل الدين #${debt.id}"
                )
            }.onFailure { err ->
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = err.localizedMessage ?: "تعذر تحديث سجل الدين"
                )
            }
        }
    }

    fun recordPartialPayment(
        debt: Debt,
        amount: Double,
        paymentMethod: String = "نقدي",
        notes: String = "",
        customerId: Long? = null,
        paymentDate: Long = System.currentTimeMillis()
    ) {
        if (amount <= 0.0) return
        val dao = paymentDao ?: return
        viewModelScope.launch {
            dao.insertPayment(
                Payment(
                    debtId = debt.id,
                    customerId = customerId,
                    customerName = debt.customerName,
                    amount = amount,
                    paymentDate = paymentDate,
                    paymentMethod = paymentMethod.trim().ifBlank { "نقدي" },
                    notes = notes.trim()
                )
            )
            val paidForDebt = dao.getPaymentsForDebtOnce(debt.id).sumOf { it.amount }
            val newStatus = if (paidForDebt + 0.001 >= debt.amount) {
                DebtStatuses.PAID
            } else {
                DebtStatuses.PARTIAL
            }
            debtDao.updateDebt(debt.copy(status = newStatus))
        }
    }

    fun recordCustomerPartialPayment(
        customerName: String,
        amount: Double,
        paymentMethod: String = "نقدي",
        notes: String = "",
        customerId: Long? = null,
        debtId: Long? = null,
        paymentDate: Long = System.currentTimeMillis()
    ) {
        if (customerName.isBlank() || amount <= 0.0) return
        val dao = paymentDao ?: return
        val cleanName = customerName.trim()
        viewModelScope.launch {
            dao.insertPayment(
                Payment(
                    debtId = debtId,
                    customerId = customerId,
                    customerName = cleanName,
                    amount = amount,
                    paymentDate = paymentDate,
                    paymentMethod = paymentMethod.trim().ifBlank { "نقدي" },
                    notes = notes.trim()
                )
            )
            val normName = Formatters.normalizeName(cleanName)
            val targetDebt = if (debtId != null) {
                debtDao.getDebtById(debtId)
            } else {
                debtDao.getAllDebtsOnce()
                    .filter { it.status != DebtStatuses.PAID && Formatters.normalizeName(it.customerName) == normName }
                    .minByOrNull { it.dueDate ?: Long.MAX_VALUE }
            }
            if (targetDebt != null) {
                val paidForDebt = if (debtId != null) {
                    dao.getPaymentsForDebtOnce(targetDebt.id).sumOf { it.amount }
                } else {
                    dao.getPaymentsForCustomerOnce(targetDebt.customerName).sumOf { it.amount }
                }
                val nextStatus = if (paidForDebt + 0.001 >= targetDebt.amount) {
                    DebtStatuses.PAID
                } else {
                    DebtStatuses.PARTIAL
                }
                debtDao.updateDebt(targetDebt.copy(status = nextStatus))
            }
        }
    }

    fun updateDebtStatus(debt: Debt, newStatus: String) {
        viewModelScope.launch {
            debtDao.updateDebt(debt.copy(status = newStatus))
        }
    }

    fun deleteDebt(debt: Debt) {
        deleteDebt(debt.id)
    }

    fun deleteDebt(debtId: Long) {
        viewModelScope.launch {
            runCatching {
                debtDao.deleteDebtById(debtId)
            }.onSuccess {
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = null,
                    lastActionMessage = "تم حذف سجل الدين رقم #$debtId"
                )
            }.onFailure { err ->
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = err.localizedMessage ?: "تعذر حذف سجل الدين"
                )
            }
        }
    }

    fun deleteDebtsByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                debtDao.deleteDebtsByIds(ids)
            }.onSuccess {
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = null,
                    lastActionMessage = "تم حذف ${ids.size} سجلات دين"
                )
            }.onFailure { err ->
                _opMeta.value = _opMeta.value.copy(
                    errorMessage = err.localizedMessage ?: "تعذر حذف السجلات المحددة"
                )
            }
        }
    }

    fun markDebtsPaid(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            debtDao.updateDebtsStatus(ids, DebtStatuses.PAID)
        }
    }
}

class DebtViewModelFactory(
    private val debtDao: DebtDao,
    private val paymentDao: PaymentDao? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DebtViewModel::class.java)) {
            return DebtViewModel(debtDao, paymentDao) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
