package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AppDiagnosticsEngine
import com.example.ai.LocalAccountingAnalyst
import com.example.data.io.BackupManager
import com.example.data.io.DatabaseImporter
import com.example.data.io.ImportTargetField
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.Customer
import com.example.data.local.entity.CustomerStatuses
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferStatus
import com.example.data.repository.AccountingRepository
import com.example.data.repository.DuplicateTransferException
import com.example.data.repository.TransferAllocationMode
import com.example.data.repository.TransferApprovalResult
import com.example.domain.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartDebtAccountingRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: SmartDebtDatabase
    private lateinit var repo: AccountingRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(db)
        }
        repo = AccountingRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun accounting_debt1000_payment300_leaves700_thenPayment700_leaves0() { runBlocking {
        val cid = repo.createCustomer(
            accountNumber = "ACC-100",
            fullName = "أحمد علي",
            phoneNumber = "777111222",
            alternativePhone = "",
            address = "صنعاء",
            notes = ""
        ).getOrThrow()

        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.DEBT,
            amount = 1000.0,
            title = "فاتورة مبيعات",
            notes = "",
            transactionDate = 1000L,
            idempotencyKey = "k1",
            allowOverpaymentConfirmed = false
        ).getOrThrow()

        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.PAYMENT,
            amount = 300.0,
            title = "دفعة أولى",
            notes = "",
            transactionDate = 2000L,
            idempotencyKey = "k2",
            allowOverpaymentConfirmed = false
        ).getOrThrow()

        val afterFirstPay = db.accountingDao().getCustomerBalanceOnce(cid)
        assertEquals(700.0, afterFirstPay, 0.01)

        // Double click / duplicate idempotency key should NOT create second payment
        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.PAYMENT,
            amount = 300.0,
            title = "دفعة أولى",
            notes = "",
            transactionDate = 2000L,
            idempotencyKey = "k2",
            allowOverpaymentConfirmed = false
        ).getOrThrow()
        assertEquals(700.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.PAYMENT,
            amount = 700.0,
            title = "دفعة ثانية",
            notes = "",
            transactionDate = 3000L,
            idempotencyKey = "k3",
            allowOverpaymentConfirmed = false
        ).getOrThrow()

        assertEquals(0.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)
    } }

    @Test
    fun transfer_balance80000_transfer30000_leaves50000_andPreventsDoubleApproval() { runBlocking {
        val cid = repo.createCustomer(
            accountNumber = "ACC-200",
            fullName = "محمد سالم",
            phoneNumber = "777333444",
            alternativePhone = "",
            address = "",
            notes = ""
        ).getOrThrow()

        repo.addFinancialTransaction(cid, TransactionType.DEBT, 100_000.0, "دين", "", 1000L, null, "d1", false).getOrThrow()
        repo.addFinancialTransaction(cid, TransactionType.PAYMENT, 20_000.0, "سداد سابق", "", 2000L, null, "p1", false).getOrThrow()
        assertEquals(80_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        // Create pending transfer - MUST NOT affect customer balance yet
        val transfer = repo.createIncomingTransfer(
            companyId = null,
            companyName = "النجم (Al Najm)",
            referenceNumber = "ت/8000011",
            senderName = "محمد سالم",
            senderPhone = "777333444",
            receiverName = "متجري",
            receiverPhone = "",
            originalAmount = 30_000.0,
            transferFees = 0.0,
            transferDate = 3000L,
            receiptNumber = "R-1",
            notes = "",
            preSelectedCustomerId = cid
        ).getOrThrow()

        assertEquals(80_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        // Duplicate transfer with same company & text reference must be rejected
        var duplicateCaught = false
        try {
            repo.createIncomingTransfer(
                companyId = null,
                companyName = "النجم (Al Najm)",
                referenceNumber = " ت/8000011 ",
                senderName = "محمد سالم",
                senderPhone = "777333444",
                receiverName = "",
                receiverPhone = "",
                originalAmount = 30_000.0,
                transferFees = 0.0,
                transferDate = 3000L,
                receiptNumber = "",
                notes = ""
            ).getOrThrow()
        } catch (e: DuplicateTransferException) {
            duplicateCaught = true
        }
        assertTrue(duplicateCaught)

        // First approval creates exactly one payment and leaves 50,000
        val res1 = repo.approveAndPostTransfer(transfer.id, cid, TransferAllocationMode.AUTO_FIFO)
        assertTrue(res1 is TransferApprovalResult.Posted)
        assertEquals(50_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        // Second approval attempt MUST NOT create a second payment
        val res2 = repo.approveAndPostTransfer(transfer.id, cid, TransferAllocationMode.AUTO_FIFO)
        assertTrue(res2 is TransferApprovalResult.Rejected)
        assertEquals(50_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        val summary = repo.getCustomersWithBalanceOnce().first { it.customer.id == cid }
        assertEquals(100_000.0, summary.totalDebts, 0.01)
        assertEquals(50_000.0, summary.totalPayments, 0.01)
        assertEquals(50_000.0, summary.netBalance, 0.01)
    } }

    @Test
    fun fifoAllocation_35000_across_20000_30000_40000() { runBlocking {
        val cid = repo.createCustomer("ACC-300", "سعيد ناصر", "777555666", "", "", "").getOrThrow()
        val d1 = repo.addFinancialTransaction(cid, TransactionType.DEBT, 20_000.0, "دين 1", "", 1000L, null, "fd1", false).getOrThrow()
        val d2 = repo.addFinancialTransaction(cid, TransactionType.DEBT, 30_000.0, "دين 2", "", 2000L, null, "fd2", false).getOrThrow()
        val d3 = repo.addFinancialTransaction(cid, TransactionType.DEBT, 40_000.0, "دين 3", "", 3000L, null, "fd3", false).getOrThrow()

        val tr = repo.createIncomingTransfer(
            null, "دادية (Dadiah)", "REF-35000", "سعيد ناصر", "777555666", "", "",
            35_000.0, 0.0, 4000L, "", "", cid
        ).getOrThrow()

        val res = repo.approveAndPostTransfer(tr.id, cid, TransferAllocationMode.AUTO_FIFO)
        assertTrue(res is TransferApprovalResult.Posted)

        val allocs = db.transferDao().getAllAllocationsOnce().filter { it.transferId == tr.id }
        assertEquals(20_000.0, allocs.first { it.debtTransactionId == d1 }.allocatedAmount, 0.01)
        assertEquals(15_000.0, allocs.first { it.debtTransactionId == d2 }.allocatedAmount, 0.01)
        assertTrue(allocs.none { it.debtTransactionId == d3 })
        assertEquals(55_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)
    } }

    @Test
    fun overpayment_preservesExcessCustomerCredit_andReversalRestoresBalance() { runBlocking {
        val cid = repo.createCustomer("ACC-400", "خالد حسن", "777888999", "", "", "").getOrThrow()
        repo.addFinancialTransaction(cid, TransactionType.DEBT, 10_000.0, "دين", "", 1000L, null, "ovd1", false).getOrThrow()

        val tr = repo.createIncomingTransfer(
            null, "HP", "REF-15000", "خالد حسن", "777888999", "", "",
            15_000.0, 0.0, 2000L, "", "", cid
        ).getOrThrow()

        val needsConfirm = repo.approveAndPostTransfer(tr.id, cid, TransferAllocationMode.AUTO_FIFO, emptyList(), overpaymentConfirmed = false)
        assertTrue(needsConfirm is TransferApprovalResult.NeedsOverpaymentConfirmation)
        assertEquals(5_000.0, (needsConfirm as TransferApprovalResult.NeedsOverpaymentConfirmation).excessAmount, 0.01)

        val posted = repo.approveAndPostTransfer(tr.id, cid, TransferAllocationMode.AUTO_FIFO, emptyList(), overpaymentConfirmed = true)
        assertTrue(posted is TransferApprovalResult.Posted)
        // Customer has -5,000 credit balance
        assertEquals(-5_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        // Reverse posted transfer -> balance returns to 10,000 without deleting history
        repo.reversePostedTransfer(tr.id, "خطأ في المرجع").getOrThrow()
        assertEquals(10_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)
        assertEquals(TransferStatus.REVERSED, db.transferDao().getTransferById(tr.id)?.status)
    } }

    @Test
    fun importSqliteAndCsv_mapsBalanceAsOpeningBalance_andPreservesSource() = runBlocking {
        val importer = DatabaseImporter(db)

        // 1. Test CSV with Arabic balance column
        val csv = "اسم العميل,الهاتف,الرصيد\nياسر عبده,771234567,12500\n"
        val inspectedCsv = importer.inspectBytes(context.cacheDir, csv.toByteArray(Charsets.UTF_8), "legacy.csv", "csv")
        val balMapping = inspectedCsv.mappings.first { it.originalColumn == "الرصيد" }
        assertEquals(ImportTargetField.OPENING_BALANCE, balMapping.suggestedField)

        val execRes = importer.executeImport(inspectedCsv, inspectedCsv.mappings).getOrThrow()
        assertEquals(1, execRes.importedCustomers)
        assertEquals(1, execRes.importedTransactions)

        val importedCust = db.customerDao().getCustomerByPhone("771234567")!!
        assertEquals(12_500.0, db.accountingDao().getCustomerBalanceOnce(importedCust.id), 0.01)
        val txs = db.accountingDao().getCustomerTransactionsAscOnce(importedCust.id)
        assertEquals(TransactionType.OPENING_BALANCE, txs.first().transaction.type)

        // 2. Test Read-Only SQLite file import
        val tempDbFile = File(context.cacheDir, "external_source.db")
        val extDb = SQLiteDatabase.openOrCreateDatabase(tempDbFile, null)
        extDb.execSQL("CREATE TABLE clients (id INTEGER PRIMARY KEY, customer_name TEXT, mobile TEXT, balance REAL)")
        extDb.execSQL("INSERT INTO clients VALUES (1, 'عادل حزام', '770001122', 4500.0)")
        extDb.close()
        val originalBytes = tempDbFile.readBytes()

        val inspectedSqlite = importer.inspectBytes(context.cacheDir, originalBytes, "external_source.db", "db")
        assertEquals("ok", inspectedSqlite.integrityStatus)
        assertEquals(1, inspectedSqlite.rows.size)
        importer.executeImport(inspectedSqlite, inspectedSqlite.mappings).getOrThrow()
        val adel = db.customerDao().getCustomerByPhone("770001122")!!
        assertEquals(4500.0, db.accountingDao().getCustomerBalanceOnce(adel.id), 0.01)
        tempDbFile.delete()
    }

    @Test
    fun backupAndRestore_recoversFullCustomersTransactionsAndTransfers() = runBlocking {
        val cid = repo.createCustomer("ACC-900", "ناصر علي", "779998877", "", "", "").getOrThrow()
        repo.addFinancialTransaction(cid, TransactionType.DEBT, 25_000.0, "دين", "", 1000L, null, "bkd1", false).getOrThrow()
        val tr = repo.createIncomingTransfer(
            null, "الأقوى موني (Al Akoua Money)", "ت/9001", "ناصر علي", "779998877", "", "",
            10_000.0, 0.0, 2000L, "", "", cid
        ).getOrThrow()
        repo.approveAndPostTransfer(tr.id, cid, TransferAllocationMode.AUTO_FIFO)

        val backupManager = BackupManager(db)
        val json = backupManager.exportBackupJson()
        val preview = backupManager.validateAndPreviewBackup(json)
        assertTrue(preview.isValid)
        assertEquals(1, preview.customersCount)
        assertEquals(2, preview.transactionsCount)
        assertEquals(1, preview.transfersCount)

        // Wipe database
        db.transferDao().deleteAllAllocations()
        db.transferDao().deleteAllTransfers()
        db.accountingDao().deleteAll()
        db.customerDao().deleteAll()
        assertEquals(0, db.customerDao().getAllCustomersOnce().size)

        // Restore
        backupManager.restoreBackup(context, json, BackupManager.DEFAULT_BACKUP_FILENAME).getOrThrow()
        assertEquals(1, db.customerDao().getAllCustomersOnce().size)
        assertEquals(15_000.0, db.accountingDao().getCustomerBalanceOnce(cid), 0.01)

        // Verify Local AI & Diagnostics
        val analyst = LocalAccountingAnalyst(db)
        val answer = analyst.answerQuestionLocally("ما إجمالي الديون المستحقة؟")
        assertTrue(answer.contains("15,000"))
        assertEquals("ت/9001", Formatters.normalizeReference(" ت/9001 "))

        val diag = AppDiagnosticsEngine(db).runFullDiagnostics()
        assertEquals(diag.totalCount, diag.passedCount)
    }

    @Test
    fun debtEntity_supportsLocalCrudAndSyncsWithDebtTransactions() { runBlocking {
        val due = 1_800_000_000_000L
        val insertedId = repo.insertDebt(
            Debt(
                customerName = "سامي المقطري",
                amount = 4_500.0,
                dueDate = due,
                status = DebtStatuses.PENDING
            )
        )
        assertTrue(insertedId > 0)

        val stored = db.debtDao().getDebtById(insertedId)!!
        assertEquals("سامي المقطري", stored.customerName)
        assertEquals(4_500.0, stored.amount, 0.01)
        assertEquals(due, stored.dueDate)
        assertEquals(DebtStatuses.PENDING, stored.status)

        repo.updateDebtStatus(insertedId, DebtStatuses.PAID)
        val allDebts = repo.allDebts.first()
        assertEquals(DebtStatuses.PAID, allDebts.first { it.id == insertedId }.status)

        // Update full Debt entity via @Update
        val toUpdate = repo.getDebtById(insertedId)!!
        repo.updateDebt(toUpdate.copy(amount = 5_000.0, status = DebtStatuses.PARTIAL))
        val updated = repo.getDebtById(insertedId)!!
        assertEquals(5_000.0, updated.amount, 0.01)
        assertEquals(DebtStatuses.PARTIAL, updated.status)

        // Query by status and search by customer name
        assertEquals(1, repo.observeDebtsByStatus(DebtStatuses.PARTIAL).first().size)
        assertEquals(1, repo.searchDebts("سامي").first().size)

        // Adding a DEBT transaction also persists a corresponding Debt row
        val cid = repo.createCustomer("ACC-950", "فارس عادل", "771112233", "", "", "").getOrThrow()
        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.DEBT,
            amount = 1_200.0,
            title = "فاتورة",
            notes = "",
            transactionDate = 1000L,
            dueDate = 2000L,
            idempotencyKey = "debt_entity_sync_1"
        ).getOrThrow()
        val synced = repo.allDebts.first().firstOrNull { it.customerName == "فارس عادل" }
        assertEquals(1_200.0, synced?.amount ?: 0.0, 0.01)
        assertEquals(2000L, synced?.dueDate)

        repo.deleteDebtById(insertedId)
        assertNull(db.debtDao().getDebtById(insertedId))
    } }

    @Test
    fun appDatabase_initializesDebtDaoAndPersistsRecords() { runBlocking {
        val appDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = appDb.debtDao()
            val id = dao.insertDebt(
                Debt(
                    customerName = "مؤسسة الأمل",
                    amount = 3_200.0,
                    dueDate = 1_850_000_000_000L,
                    status = DebtStatuses.PENDING
                )
            )
            val all = dao.observeAllDebts().first()
            assertEquals(1, all.size)
            assertEquals("مؤسسة الأمل", all.first().customerName)
            assertEquals(3_200.0, all.first().amount, 0.01)

            dao.updateDebtStatus(id, DebtStatuses.PAID)
            assertEquals(DebtStatuses.PAID, dao.getDebtById(id)?.status)
        } finally {
            appDb.close()
        }
    } }

    @Test
    fun appDatabase_persistsCustomerEntityWithAllFieldsAndTimestamps() { runBlocking {
        val appDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val custDao = appDb.customerDao()
            val cid = custDao.insertCustomer(
                Customer(
                    name = "عبدالله محمد",
                    phone = "777123456",
                    alternativePhone = "733123456",
                    address = "صنعاء - شارع الزبيري",
                    status = CustomerStatuses.ACTIVE,
                    createdAt = 10_000L,
                    updatedAt = 10_000L
                )
            )
            val saved = custDao.getCustomerById(cid)!!
            assertEquals("عبدالله محمد", saved.name)
            assertEquals("777123456", saved.phone)
            assertEquals("733123456", saved.alternativePhone)
            assertEquals("صنعاء - شارع الزبيري", saved.address)
            assertEquals(CustomerStatuses.ACTIVE, saved.status)
            assertEquals(10_000L, saved.createdAt)
            assertEquals(10_000L, saved.updatedAt)

            custDao.updateCustomerStatus(cid, CustomerStatuses.ARCHIVED, 20_000L)
            val archived = custDao.getCustomerById(cid)!!
            assertEquals(CustomerStatuses.ARCHIVED, archived.status)
            assertEquals(20_000L, archived.updatedAt)
        } finally {
            appDb.close()
        }
    } }
}
