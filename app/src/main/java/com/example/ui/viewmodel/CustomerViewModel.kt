package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.dao.CustomerRecordDao
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.Customer
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.CustomerStatuses
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.ReminderStatus
import com.example.data.repository.AccountingRepository
import com.example.domain.Formatters
import com.example.domain.TransferMatcher
import com.example.notifications.DebtDeadlineNotifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class CustomerFilter(val label: String) {
    ACTIVE("النشطون"),
    DEBTORS("ديون نشطة"),
    SETTLED("مسددون"),
    OVERDUE("متأخرون"),
    CREDIT("رصيد دائن"),
    ARCHIVED("المؤرشفون"),
    DUPLICATES("تكرار محتمل")
}

enum class CustomerSort(val label: String) {
    HIGHEST_BALANCE("الأعلى رصيداً"),
    NAME("الاسم"),
    RECENT("الأحدث")
}

private data class CustomerSelectionState(
    val isSelectionMode: Boolean = false,
    val selectedLedgerCustomerIds: Set<Long> = emptySet(),
    val selectedDirectoryCustomerIds: Set<Long> = emptySet(),
    val statusMessage: String? = null
)

data class CustomerUiState(
    val customers: List<CustomerWithBalance> = emptyList(),
    val filteredCustomers: List<CustomerWithBalance> = emptyList(),
    val directoryRecords: List<Customer> = emptyList(),
    val filteredDirectoryRecords: List<Customer> = emptyList(),
    val searchQuery: String = "",
    val filter: CustomerFilter = CustomerFilter.ACTIVE,
    val sort: CustomerSort = CustomerSort.HIGHEST_BALANCE,
    val duplicateIds: Set<Long> = emptySet(),
    val overdueCustomerIds: Set<Long> = emptySet(),
    val currency: String = "ريال",
    val isSelectionMode: Boolean = false,
    val selectedLedgerCustomerIds: Set<Long> = emptySet(),
    val selectedDirectoryCustomerIds: Set<Long> = emptySet(),
    val statusMessage: String? = null
) {
    val selectedCount: Int
        get() = selectedLedgerCustomerIds.size + selectedDirectoryCustomerIds.size
}

class CustomerViewModel(
    private val repository: AccountingRepository,
    private val customerRecordDao: CustomerRecordDao
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _filter = MutableStateFlow(CustomerFilter.ACTIVE)
    private val _sort = MutableStateFlow(CustomerSort.HIGHEST_BALANCE)
    private val _selectionState = MutableStateFlow(CustomerSelectionState())

    private val filterControlsFlow = combine(_searchQuery, _filter, _sort) { q, f, s ->
        Triple(q, f, s)
    }

    private val overdueSourcesFlow = combine(
        repository.allTransactions,
        repository.allDebts,
        repository.reminders,
        _selectionState
    ) { transactions, debts, reminders, selection ->
        Pair(Triple(transactions, debts, reminders), selection)
    }

    val uiState: StateFlow<CustomerUiState> = combine(
        repository.customersWithBalance,
        customerRecordDao.observeAllCustomers(),
        repository.appSettings,
        filterControlsFlow,
        overdueSourcesFlow
    ) { allCustomers, records, settings, (query, filter, sort), (overdueTriple, selection) ->
        val (transactions, debts, reminders) = overdueTriple
        val todayStart = DebtDeadlineNotifier.startOfDayMillis(System.currentTimeMillis())
        val customerById = allCustomers.associateBy { it.customer.id }
        val customerIdByNormName = allCustomers.associate {
            Formatters.normalizeName(it.customer.fullName) to it.customer.id
        }

        val overdueCustomerIds = buildSet {
            transactions.forEach { item ->
                val tx = item.transaction
                val due = tx.dueDate ?: return@forEach
                val cust = customerById[tx.customerId]
                if (!tx.isReversed && tx.type.isDebitSide && due < todayStart && (cust == null || cust.netBalance > 0.01)) {
                    add(tx.customerId)
                }
            }
            debts.forEach { debt ->
                val due = debt.dueDate ?: return@forEach
                if (debt.status != DebtStatuses.PAID && debt.amount > 0.01 && due < todayStart) {
                    customerIdByNormName[Formatters.normalizeName(debt.customerName)]?.let { cid ->
                        val cust = customerById[cid]
                        if (cust == null || cust.netBalance > 0.01) {
                            add(cid)
                        }
                    }
                }
            }
            reminders.forEach { item ->
                val rem = item.reminder
                val cust = customerById[rem.customerId]
                if (rem.status == ReminderStatus.PENDING && rem.dueDate < todayStart && (cust == null || cust.netBalance > 0.01)) {
                    add(rem.customerId)
                }
            }
        }

        val duplicateIds = TransferMatcher.detectDuplicateCustomers(allCustomers)
            .flatMap { listOf(it.primary.customer.id) + it.duplicates.map { d -> d.customer.id } }
            .toSet()

        val base = when (filter) {
            CustomerFilter.ACTIVE -> allCustomers.filter { it.customer.status == CustomerStatus.ACTIVE }
            CustomerFilter.DEBTORS -> allCustomers.filter { it.customer.status == CustomerStatus.ACTIVE && it.netBalance > 0.01 }
            CustomerFilter.SETTLED -> allCustomers.filter { it.customer.status == CustomerStatus.ACTIVE && abs(it.netBalance) <= 0.01 }
            CustomerFilter.OVERDUE -> allCustomers.filter { it.customer.status == CustomerStatus.ACTIVE && it.customer.id in overdueCustomerIds }
            CustomerFilter.CREDIT -> allCustomers.filter { it.customer.status == CustomerStatus.ACTIVE && it.netBalance < -0.01 }
            CustomerFilter.ARCHIVED -> allCustomers.filter { it.customer.status == CustomerStatus.ARCHIVED }
            CustomerFilter.DUPLICATES -> allCustomers.filter { it.customer.id in duplicateIds }
        }

        val normalizedQuery = Formatters.normalizeName(query)
        val trimmedQuery = query.trim()
        val normalizedPhoneQuery = Formatters.normalizePhone(query)

        val searched = if (trimmedQuery.isBlank()) base else {
            base.filter {
                Formatters.normalizeName(it.customer.fullName).contains(normalizedQuery) ||
                    it.customer.phoneNumber.contains(trimmedQuery) ||
                    it.customer.alternativePhone.contains(trimmedQuery) ||
                    (normalizedPhoneQuery.isNotEmpty() && (
                        Formatters.normalizePhone(it.customer.phoneNumber).contains(normalizedPhoneQuery) ||
                            Formatters.normalizePhone(it.customer.alternativePhone).contains(normalizedPhoneQuery)
                        )) ||
                    it.customer.accountNumber.contains(trimmedQuery, ignoreCase = true)
            }
        }

        val sorted = when (sort) {
            CustomerSort.HIGHEST_BALANCE -> searched.sortedByDescending { it.netBalance }
            CustomerSort.NAME -> searched.sortedBy { it.customer.fullName }
            CustomerSort.RECENT -> searched.sortedByDescending { it.customer.updatedAt }
        }

        // Filter standalone Customer directory records (if present in AppDatabase)
        val existingLedgerNames = allCustomers.map { Formatters.normalizeName(it.customer.fullName) }.toSet()
        val distinctRecords = records.filter {
            Formatters.normalizeName(it.name) !in existingLedgerNames
        }
        val overdueNormDebtNames = debts.filter {
            it.status != DebtStatuses.PAID && it.amount > 0.01 && (it.dueDate ?: Long.MAX_VALUE) < todayStart
        }.map { Formatters.normalizeName(it.customerName) }.toSet()
        val activeNormDebtNames = debts.filter {
            it.status != DebtStatuses.PAID && it.amount > 0.01
        }.map { Formatters.normalizeName(it.customerName) }.toSet()

        val filteredRecords = distinctRecords.filter { rec ->
            val normRecName = Formatters.normalizeName(rec.name)
            val matchesFilter = when (filter) {
                CustomerFilter.ARCHIVED -> rec.status == CustomerStatuses.ARCHIVED
                CustomerFilter.ACTIVE -> rec.status == CustomerStatuses.ACTIVE
                CustomerFilter.DEBTORS -> rec.status == CustomerStatuses.ACTIVE && normRecName in activeNormDebtNames
                CustomerFilter.OVERDUE -> rec.status == CustomerStatuses.ACTIVE && normRecName in overdueNormDebtNames
                CustomerFilter.SETTLED -> rec.status == CustomerStatuses.ACTIVE && normRecName !in activeNormDebtNames
                else -> false
            }
            val matchesQuery = trimmedQuery.isBlank() ||
                normRecName.contains(normalizedQuery) ||
                rec.phone.contains(trimmedQuery) ||
                rec.alternativePhone.contains(trimmedQuery) ||
                (normalizedPhoneQuery.isNotEmpty() && (
                    Formatters.normalizePhone(rec.phone).contains(normalizedPhoneQuery) ||
                        Formatters.normalizePhone(rec.alternativePhone).contains(normalizedPhoneQuery)
                    ))
            matchesFilter && matchesQuery
        }.let { list ->
            when (sort) {
                CustomerSort.NAME -> list.sortedBy { it.name }
                else -> list.sortedByDescending { it.updatedAt }
            }
        }

        val validLedgerIds = allCustomers.map { it.customer.id }.toSet()
        val validDirIds = distinctRecords.map { it.id }.toSet()

        CustomerUiState(
            customers = allCustomers,
            filteredCustomers = sorted,
            directoryRecords = distinctRecords,
            filteredDirectoryRecords = filteredRecords,
            searchQuery = query,
            filter = filter,
            sort = sort,
            duplicateIds = duplicateIds,
            overdueCustomerIds = overdueCustomerIds,
            currency = settings.defaultCurrency,
            isSelectionMode = selection.isSelectionMode,
            selectedLedgerCustomerIds = selection.selectedLedgerCustomerIds.intersect(validLedgerIds),
            selectedDirectoryCustomerIds = selection.selectedDirectoryCustomerIds.intersect(validDirIds),
            statusMessage = selection.statusMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CustomerUiState()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: CustomerFilter) {
        _filter.value = filter
    }

    fun setSort(sort: CustomerSort) {
        _sort.value = sort
    }

    fun toggleSelectionMode() {
        val current = _selectionState.value
        _selectionState.value = if (current.isSelectionMode) {
            current.copy(
                isSelectionMode = false,
                selectedLedgerCustomerIds = emptySet(),
                selectedDirectoryCustomerIds = emptySet()
            )
        } else {
            current.copy(isSelectionMode = true)
        }
    }

    fun exitSelectionMode() {
        _selectionState.value = _selectionState.value.copy(
            isSelectionMode = false,
            selectedLedgerCustomerIds = emptySet(),
            selectedDirectoryCustomerIds = emptySet()
        )
    }

    fun toggleLedgerCustomerSelection(customerId: Long) {
        val current = _selectionState.value
        val nextSet = if (customerId in current.selectedLedgerCustomerIds) {
            current.selectedLedgerCustomerIds - customerId
        } else {
            current.selectedLedgerCustomerIds + customerId
        }
        _selectionState.value = current.copy(
            isSelectionMode = true,
            selectedLedgerCustomerIds = nextSet
        )
    }

    fun toggleDirectoryCustomerSelection(recordId: Long) {
        val current = _selectionState.value
        val nextSet = if (recordId in current.selectedDirectoryCustomerIds) {
            current.selectedDirectoryCustomerIds - recordId
        } else {
            current.selectedDirectoryCustomerIds + recordId
        }
        _selectionState.value = current.copy(
            isSelectionMode = true,
            selectedDirectoryCustomerIds = nextSet
        )
    }

    fun selectAllVisible() {
        val state = uiState.value
        val visibleLedger = state.filteredCustomers.map { it.customer.id }.toSet()
        val visibleDir = state.filteredDirectoryRecords.map { it.id }.toSet()
        _selectionState.value = _selectionState.value.copy(
            isSelectionMode = true,
            selectedLedgerCustomerIds = visibleLedger,
            selectedDirectoryCustomerIds = visibleDir
        )
    }

    fun clearSelection() {
        _selectionState.value = _selectionState.value.copy(
            selectedLedgerCustomerIds = emptySet(),
            selectedDirectoryCustomerIds = emptySet()
        )
    }

    fun clearStatusMessage() {
        _selectionState.value = _selectionState.value.copy(statusMessage = null)
    }

    fun markSelectedDebtsAsPaid() {
        val ledgerIds = _selectionState.value.selectedLedgerCustomerIds.toList()
        val dirIds = _selectionState.value.selectedDirectoryCustomerIds.toList()
        if (ledgerIds.isEmpty() && dirIds.isEmpty()) return

        viewModelScope.launch {
            var totalAffected = 0
            if (ledgerIds.isNotEmpty()) {
                repository.markCustomersDebtsAsPaid(ledgerIds)
                    .onSuccess { count -> totalAffected += count }
            }
            if (dirIds.isNotEmpty()) {
                val dirRecords = customerRecordDao.getCustomersByIds(dirIds)
                totalAffected += repository.markDebtsPaidByCustomerNames(dirRecords.map { it.name })
            }
            _selectionState.value = CustomerSelectionState(
                isSelectionMode = false,
                selectedLedgerCustomerIds = emptySet(),
                selectedDirectoryCustomerIds = emptySet(),
                statusMessage = "تم تسجيل سداد الديون للعملاء المحددين بنجاح"
            )
        }
    }

    fun deleteSelectedCustomers() {
        val ledgerIds = _selectionState.value.selectedLedgerCustomerIds.toList()
        val dirIds = _selectionState.value.selectedDirectoryCustomerIds.toList()
        if (ledgerIds.isEmpty() && dirIds.isEmpty()) return

        viewModelScope.launch {
            var deletedCount = 0
            if (ledgerIds.isNotEmpty()) {
                repository.deleteCustomersAndDebts(ledgerIds)
                    .onSuccess { count -> deletedCount += count }
            }
            if (dirIds.isNotEmpty()) {
                val dirRecords = customerRecordDao.getCustomersByIds(dirIds)
                repository.deleteDebtsByCustomerNames(dirRecords.map { it.name })
                customerRecordDao.deleteCustomersByIds(dirIds)
                deletedCount += dirRecords.size
            }
            _selectionState.value = CustomerSelectionState(
                isSelectionMode = false,
                selectedLedgerCustomerIds = emptySet(),
                selectedDirectoryCustomerIds = emptySet(),
                statusMessage = "تم حذف $deletedCount عميل/دين محدد بنجاح"
            )
        }
    }

    fun addCustomerRecord(
        name: String,
        phone: String,
        alternativePhone: String = "",
        address: String = ""
    ) {
        if (name.isBlank()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            customerRecordDao.insertCustomer(
                Customer(
                    name = name.trim(),
                    phone = phone.trim(),
                    alternativePhone = alternativePhone.trim(),
                    address = address.trim(),
                    status = CustomerStatuses.ACTIVE,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }
}

class CustomerViewModelFactory(
    private val repository: AccountingRepository,
    private val customerRecordDao: CustomerRecordDao
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CustomerViewModel::class.java)) {
            return CustomerViewModel(repository, customerRecordDao) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
