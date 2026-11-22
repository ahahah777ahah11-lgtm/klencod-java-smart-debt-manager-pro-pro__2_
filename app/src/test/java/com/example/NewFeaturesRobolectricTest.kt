package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.data.io.DatabaseImporter
import com.example.data.io.DebtReportExporter
import com.example.data.io.ImportAutoFixer
import com.example.data.io.ImportSourceProfile
import com.example.data.io.ImportTargetField
import com.example.data.io.StatementExporter
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.Payment
import com.example.data.local.entity.TransactionType
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.domain.AppAutoUpdateManager
import com.example.domain.AppAutoUpdateWorker
import com.example.domain.MessageTemplatesCatalog
import com.example.domain.TemplateCategories
import com.example.notifications.DebtOverdueWorker
import com.example.ui.components.CustomerMonthlyTrendsCard
import com.example.ui.components.PhysicalQuickAccessPanel
import com.example.ui.components.TopCustomersDebtPieChartCard
import com.example.ui.components.computeMonthlyDebtPaymentPoints
import com.example.ui.components.computeTopCustomersDebtPieArcs
import com.example.ui.screens.AppPermissionsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SmsTemplatesScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CustomerDebtSummary
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewFeaturesRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var smartDb: SmartDebtDatabase? = null
    private var appDb: AppDatabase? = null

    @After
    fun tearDown() {
        smartDb?.close()
        appDb?.close()
    }

    @Test
    fun appDatabase_downgradeFrom4To3_recoversWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_downgrade_4_to_3.db"
        context.deleteDatabase(dbName)

        // Simulate an older APK database file with user_version = 4 on disk
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `customerName` TEXT NOT NULL, `amount` REAL NOT NULL, `dueDate` INTEGER, `status` TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val downgradedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            downgradedDb.debtDao().insertDebt(Debt(customerName = "عميل اختبار", amount = 500.0))
            assertEquals(1, downgradedDb.debtDao().getAllDebtsOnce().size)
        }
        downgradedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun partialPayments_andDebtViewModelAggregation_trackPartialStatusAndGlobalTotal() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val repo = AccountingRepository(localSmartDb)

        val cid = repo.createCustomer("C-PART1", "خالد السعيد", "770001122", "", "", "", 0.0).getOrThrow()
        val debtId = repo.insertDebt(
            Debt(customerName = "خالد السعيد", amount = 1_000.0, status = DebtStatuses.PENDING)
        )
        repo.insertDebt(
            Debt(customerName = "ياسر المنصور", amount = 500.0, status = DebtStatuses.PENDING)
        )

        repo.recordPartialPayment(
            debtId = debtId,
            customerId = cid,
            customerName = "خالد السعيد",
            amount = 400.0,
            paymentMethod = "نقدي",
            notes = "دفعة أولى"
        ).getOrThrow()

        val updatedDebt = repo.getDebtById(debtId)!!
        assertEquals(DebtStatuses.PARTIAL, updatedDebt.status)

        val vm = DebtViewModel(localSmartDb.debtDao(), localSmartDb.paymentDao())
        val state = vm.uiState.first { it.debts.size == 2 && it.payments.size == 1 }
        assertEquals(1_100.0, state.globalOutstandingDebt, 0.01)

        val khaledSummary = state.customerSummaries.first { it.customerName == "خالد السعيد" }
        assertEquals(1_000.0, khaledSummary.totalDebt, 0.01)
        assertEquals(400.0, khaledSummary.totalPaid, 0.01)
        assertEquals(600.0, khaledSummary.remainingDebt, 0.01)
    }

    @Test
    fun debtOverdueWorker_evaluatesDebtsWithWorkManagerAndReturnsAlertCount() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val worker = TestListenableWorkerBuilder<DebtOverdueWorker>(app).build()
        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)
    }

    @Test
    fun customerFinancialReport_buildsDocumentAndExportsNonEmptyPdf() {
        val now = System.currentTimeMillis()
        val debts = listOf(
            Debt(id = 1L, customerName = "أحمد علي", amount = 2_000.0, dueDate = now - 86_400_000L, status = DebtStatuses.PARTIAL)
        )
        val payments = listOf(
            Payment(id = 1L, debtId = 1L, customerName = "أحمد علي", amount = 750.0, paymentDate = now, paymentMethod = "حوالة بنكية", notes = "سند 12")
        )
        val doc = DebtReportExporter.buildCustomerFinancialReportDocument(
            customerName = "أحمد علي",
            accountNumber = "ACC-101",
            phone = "777888999",
            debts = debts,
            payments = payments,
            currency = "ر.ي",
            storeName = "متجر الخير",
            nowMillis = now
        )
        assertTrue(doc.title.contains("أحمد علي"))
        assertEquals(2, doc.rows.size)
        assertTrue(doc.summaryLines.any { it.contains("1,250") || it.contains("1250") })

        val baos = ByteArrayOutputStream()
        StatementExporter.exportPdf(baos, doc)
        assertTrue(baos.size() > 100)
    }

    @Test
    fun customerMonthlyTrendsChart_computesPointsAndRendersCanvas() {
        val now = System.currentTimeMillis()
        val debts = listOf(
            Debt(id = 1L, customerName = "طارق", amount = 3_000.0, dueDate = now, status = DebtStatuses.PARTIAL)
        )
        val payments = listOf(
            Payment(id = 1L, debtId = 1L, customerName = "طارق", amount = 1_200.0, paymentDate = now)
        )
        val points = computeMonthlyDebtPaymentPoints(
            customerKey = "طارق",
            debts = debts,
            payments = payments,
            transactions = emptyList(),
            monthsCount = 6,
            nowMillis = now
        )
        assertEquals(6, points.size)
        assertEquals(3_000.0, points.last().totalDebts, 0.01)
        assertEquals(1_200.0, points.last().totalPayments, 0.01)

        composeTestRule.setContent {
            SmartDebtTheme {
                CustomerMonthlyTrendsCard(
                    customers = emptyList(),
                    debts = debts,
                    payments = payments,
                    transactions = emptyList(),
                    currency = "ر.ي",
                    selectedCustomerKey = "طارق",
                    onSelectCustomerKey = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("customer_monthly_trends_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customer_monthly_trends_canvas").assertIsDisplayed()
    }

    @Test
    fun messageTemplatesCatalog_andSmsTemplatesScreen_filterVariedCategories() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb
        runBlocking { SmartDebtDatabase.seedReferenceConfiguration(localSmartDb) }

        val templates = MessageTemplatesCatalog.variedDefaultTemplates
        assertTrue(templates.any { it.category == TemplateCategories.FRIENDLY })
        assertTrue(templates.any { it.category == TemplateCategories.BALANCE })
        assertTrue(templates.any { it.category == TemplateCategories.OVERDUE })
        assertTrue(templates.any { it.category == TemplateCategories.PAYMENT_CONFIRMATION })
        assertTrue(templates.any { it.category == TemplateCategories.DISTINCTIVE })

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val vm = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                SmsTemplatesScreen(viewModel = vm, onBack = {})
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("تذكير ودي بالرصيد", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("templates_screen_category_chip_${TemplateCategories.BALANCE}").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("إشعار رصيد الحساب الحالي", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("تذكير ودي بالرصيد", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun physicalQuickAccessPanel_displaysAllFourPhysicalButtons() {
        composeTestRule.setContent {
            SmartDebtTheme {
                PhysicalQuickAccessPanel(
                    onContactPicked = {},
                    onPhotoPicked = {},
                    onFilePicked = {},
                    onLocationPicked = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("physical_btn_contact").assertIsDisplayed()
        composeTestRule.onNodeWithTag("physical_btn_photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("physical_btn_file").assertIsDisplayed()
        composeTestRule.onNodeWithTag("physical_btn_location").assertIsDisplayed()
    }

    @Test
    fun googleDriveSyncManager_linksCreatesBackupSnapshotAndUnlinks() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb

        GoogleDriveSyncManager.unlinkAccount(app)
        val linked = GoogleDriveSyncManager.linkAccount(app, "shop@gmail.com", "متجر الأمل", enableDailyAutoSync = true)
        assertTrue(linked.isLinked)
        assertEquals("shop@gmail.com", linked.accountEmail)
        assertTrue(linked.dailyAutoSyncEnabled)

        val snap = GoogleDriveSyncManager.performDriveBackupSync(app, localSmartDb).getOrThrow()
        assertTrue(File(snap.filePath).exists())

        val unlinked = GoogleDriveSyncManager.unlinkAccount(app)
        assertFalse(unlinked.isLinked)
        assertFalse(unlinked.dailyAutoSyncEnabled)
    }

    @Test
    fun debtViewModel_addFetchUpdateDeleteAndValidateDebts_updatesRoomState() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val vm = DebtViewModel(localSmartDb.debtDao(), localSmartDb.paymentDao())

        // Validation failure on empty name / invalid amount
        vm.addDebt(customerName = "   ", amount = 100.0)
        val invalidNameState = vm.uiState.first { it.errorMessage != null }
        assertTrue(invalidNameState.errorMessage!!.contains("اسم العميل"))

        vm.clearMessages()
        vm.addDebt(customerName = "سالم الحداد", amount = 0.0)
        val invalidAmountState = vm.uiState.first { it.errorMessage != null }
        assertTrue(invalidAmountState.errorMessage!!.contains("أكبر من صفر"))

        // Valid add + fetchDebts
        vm.clearMessages()
        vm.addDebt(customerName = "سالم الحداد", amount = 1_500.0, status = DebtStatuses.PENDING)
        vm.addDebt(customerName = "عمر باوزير", amount = 800.0, status = DebtStatuses.PENDING)
        val loadedState = vm.uiState.first { it.debts.size == 2 }
        assertEquals(2_300.0, loadedState.globalOutstandingDebt, 0.01)

        var fetchedCount = 0
        vm.fetchDebts { list -> fetchedCount = list.size }
        val fetchMsgState = vm.uiState.first { it.lastActionMessage?.contains("تم جلب") == true }
        assertEquals(2, fetchedCount)
        assertNotNull(fetchMsgState.lastActionMessage)

        // Update + delete single + batch delete
        val firstDebt = loadedState.debts.first { it.customerName == "سالم الحداد" }
        vm.updateDebt(firstDebt.copy(amount = 2_000.0))
        val updatedState = vm.uiState.first { s ->
            s.debts.any { it.id == firstDebt.id && it.amount == 2_000.0 }
        }
        assertEquals(2_800.0, updatedState.globalOutstandingDebt, 0.01)

        vm.deleteDebt(firstDebt.id)
        val afterSingleDelete = vm.uiState.first { it.debts.size == 1 }
        assertEquals("عمر باوزير", afterSingleDelete.debts.first().customerName)

        vm.deleteDebtsByIds(listOf(afterSingleDelete.debts.first().id))
        val afterBatchDelete = vm.uiState.first { it.debts.isEmpty() }
        assertEquals(0.0, afterBatchDelete.globalOutstandingDebt, 0.01)
    }

    @Test
    fun appPermissionsScreen_displaysPermissionCardsAndActionButtons() {
        composeTestRule.setContent {
            SmartDebtTheme {
                AppPermissionsScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_permissions_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permission_card_notifications").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permission_card_contacts").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_permissions_screen")
            .performScrollToNode(hasTestTag("permission_card_location"))
        composeTestRule.onNodeWithTag("permission_card_location").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_permissions_screen")
            .performScrollToNode(hasTestTag("permissions_request_all_btn"))
        composeTestRule.onNodeWithTag("permissions_request_all_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permissions_open_system_settings_btn").assertIsDisplayed()
    }

    @Test
    fun importer_autoFixesMalformedRequirementsCsvSwapsArabicDigitsAndNegativeDebt() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val importer = DatabaseImporter(localSmartDb)

        // Intentionally messy Requirements export: UTF-8 BOM, semicolon delimiter, swapped name/phone, Arabic digits + currency, negative debt
        val csvWithErrors = "\uFEFFتقرير المتطلبات المالي\n" +
            "requester;phone;requirement_title;required_amount\n" +
            "00967771234567;أمين المقطري;تجهيز نظام;١٬٥٠٠ ر.ي\n" +
            "772233445;أمين المقطري;دفعة مستردة;-300\n" +
            ";;;\n"

        val inspected = importer.inspectBytes(
            cacheDir = app.cacheDir,
            bytes = csvWithErrors.toByteArray(Charsets.UTF_8),
            fileName = "requirements_export.csv",
            ext = "csv"
        )

        assertEquals(ImportSourceProfile.REQUIREMENTS, inspected.detectedSourceProfile)
        assertTrue(inspected.autoFixes.isNotEmpty())
        assertEquals(2, inspected.rows.size)
        // Column swap fixed: phone col mapped to FULL_NAME because values are Arabic names, requester mapped to PHONE because values are phone digits
        assertEquals(ImportTargetField.PHONE, inspected.mappings.first { it.originalColumn == "requester" }.suggestedField)
        assertEquals(ImportTargetField.FULL_NAME, inspected.mappings.first { it.originalColumn == "phone" }.suggestedField)

        val res = importer.executeImport(inspected, inspected.mappings).getOrThrow()
        assertEquals(1, res.importedCustomers)
        assertEquals(2, res.importedTransactions)
        assertTrue(res.fixedErrorsCount > 0)

        val importedCust = localSmartDb.customerDao().getCustomerByPhone("771234567")!!
        // 1500 debt - 300 auto-converted payment = 1200 net balance
        assertEquals(1_200.0, localSmartDb.accountingDao().getCustomerBalanceOnce(importedCust.id), 0.01)
    }

    @Test
    fun importer_joinsSmartTaskManagerSqliteTablesAndAppAutoUpdaterFixesOverdueDebts() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb

        // Create external Smart Task Manager SQLite database with parent assignees + child tasks
        val extFile = File(app.cacheDir, "smart_task_manager.db")
        extFile.delete()
        val extDb = SQLiteDatabase.openOrCreateDatabase(extFile, null)
        extDb.execSQL("CREATE TABLE assignees (id INTEGER PRIMARY KEY, name TEXT, mobile TEXT)")
        extDb.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY, assignee_id INTEGER, task_title TEXT, budget TEXT, due_date TEXT, status TEXT)")
        extDb.execSQL("INSERT INTO assignees VALUES (10, '  نبيل   الصياد ', '+967 770-998-811')")
        extDb.execSQL("INSERT INTO tasks VALUES (1, 10, 'توريد أجهزة', '2,500 SAR', '2020-01-15', 'pending')")
        extDb.close()
        val bytes = extFile.readBytes()
        extFile.delete()

        val importer = DatabaseImporter(localSmartDb)
        val inspected = importer.inspectBytes(app.cacheDir, bytes, "smart_task_manager.db", "db")
        assertEquals(ImportSourceProfile.SMART_TASK_MANAGER, inspected.detectedSourceProfile)
        assertEquals("tasks", inspected.selectedTable)
        assertTrue(inspected.headers.contains("customer_name"))

        val execRes = importer.executeImport(inspected, inspected.mappings).getOrThrow()
        assertEquals(1, execRes.importedCustomers)
        assertEquals(1, execRes.importedTransactions)
        assertEquals(1, execRes.importedDebtsCount)

        // Now test AppAutoUpdateManager + AppAutoUpdateWorker
        val updateReport = AppAutoUpdateManager.runAutomaticUpdateCycle(app, localSmartDb, reason = "TEST").getOrThrow()
        assertTrue(updateReport.addedProvidersCount > 0 || updateReport.addedTemplatesCount > 0)
        assertEquals(1, localSmartDb.debtDao().getAllDebtsOnce().size)
        assertEquals(DebtStatuses.OVERDUE, localSmartDb.debtDao().getAllDebtsOnce().first().status)

        val worker = TestListenableWorkerBuilder<AppAutoUpdateWorker>(app).build()
        assertTrue(worker.doWork() is ListenableWorker.Result.Success)
    }

    @Test
    fun dashboardScreen_displaysCustomersBalancePhone_selectsCustomersSendsMessagesAndShowsLoginMessage() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb
        SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)

        val repo = AccountingRepository(localSmartDb)
        val c1 = repo.createCustomer("C-DASH1", "زيد العامري", "771112233", "", "", "", 1_500.0).getOrThrow()
        val c2 = repo.createCustomer("C-DASH2", "فؤاد الصبري", "774445566", "", "", "", 2_500.0).getOrThrow()

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val mainVm = MainViewModel(container)
        val debtVm = DebtViewModel(localSmartDb.debtDao(), localSmartDb.paymentDao())

        composeTestRule.setContent {
            SmartDebtTheme {
                DashboardScreen(
                    viewModel = mainVm,
                    debtViewModel = debtVm,
                    onNavigateAddDebt = {},
                    onNavigateAddPayment = {},
                    onNavigateAddCustomer = {},
                    onNavigateTransfers = {},
                    onNavigateSms = {},
                    onNavigateImport = {},
                    onNavigateCustomers = {},
                    onNavigateTransactions = {},
                    onNavigateReports = {},
                    onNavigateAiAssistant = {},
                    onNavigateCustomerDetails = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("زيد العامري", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Login balance message with amount & full total balance
        composeTestRule.onNodeWithTag("dashboard_login_balance_message_card").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithText("الرصيد الإجمالي الكامل", substring = true).fetchSemanticsNodes().isNotEmpty())

        // Main screen shows customer names, phone numbers, and balances
        composeTestRule.onNodeWithTag("dashboard_customer_name_c_$c1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_customer_phone_c_$c1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_customer_balance_c_$c1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_customer_name_c_$c2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_customer_phone_c_$c2").assertIsDisplayed()

        // Toggle Select Customers, check one, and send message
        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_select_customers_btn"))
        composeTestRule.onNodeWithTag("dashboard_select_customers_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_customer_checkbox_c_$c2").performClick()
        composeTestRule.onNodeWithTag("dashboard_send_balance_messages_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("batch_balance_message_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("batch_balance_send_all_confirm_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            runBlocking { localSmartDb.operationsDao().observeSmsLogs().first().isNotEmpty() }
        }
        val logs = localSmartDb.operationsDao().observeSmsLogs().first()
        assertEquals(1, logs.size)
        assertEquals("فؤاد الصبري", logs.first().customerName)
        assertEquals("774445566", logs.first().phoneNumber)
        assertTrue(logs.first().messageBody.contains("الرصيد الإجمالي الكامل"))
    }

    @Test
    fun importer_fixesLedgerProZipWalAndCrDrSidesFromSmartAccountsManagerDb() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb

        // Build realistic Ledger Pro / Smart Accounts Manager SQLite DB
        val rawDbFile = File(app.cacheDir, "ledger_pro_source.db")
        rawDbFile.delete()
        val extDb = SQLiteDatabase.openOrCreateDatabase(rawDbFile, null)
        extDb.execSQL("CREATE TABLE tbl_accounts (id INTEGER PRIMARY KEY, party_name TEXT, mobile TEXT, opening_balance TEXT)")
        extDb.execSQL("CREATE TABLE tbl_ledger (id INTEGER PRIMARY KEY, party_id INTEGER, particulars TEXT, amount TEXT, cr_dr TEXT, entry_date TEXT, is_deleted INTEGER DEFAULT 0)")
        extDb.execSQL("INSERT INTO tbl_accounts VALUES (1, 'عادل الحمادي', '+967 773-112-233', '0')")
        extDb.execSQL("INSERT INTO tbl_accounts VALUES (2, 'ناجي السقاف', '775556677', '900 ر.ي')")
        extDb.execSQL("INSERT INTO tbl_ledger VALUES (1, 1, 'فاتورة مبيعات 10', '2,000 ر.ي', 'DR', '2026-11-22T10:30:00Z', 0)")
        extDb.execSQL("INSERT INTO tbl_ledger VALUES (2, 1, 'دفعة نقدية', '٥٠٠', 'CR', '1732200000000000', 0)")
        extDb.execSQL("INSERT INTO tbl_ledger VALUES (3, 1, 'قيد محذوف', '9999', 'DR', '2026-11-22', 1)")
        extDb.close()

        val dbBytes = rawDbFile.readBytes().copyOf()
        rawDbFile.delete()
        // Simulate WAL header flags (byte 18 & 19 == 2) without a -wal sidecar
        if (dbBytes.size >= 20) {
            dbBytes[18] = 2.toByte()
            dbBytes[19] = 2.toByte()
        }

        // Wrap into ZIP archive pretending to be a .bak/.zip backup from Smart Accounts Manager
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            zip.putNextEntry(ZipEntry("smart_accounts_ledger_pro.db"))
            zip.write(dbBytes)
            zip.closeEntry()
        }

        val importer = DatabaseImporter(localSmartDb)
        val inspected = importer.inspectBytes(app.cacheDir, zipOut.toByteArray(), "ledger_pro_backup.bak", "bak")

        assertEquals(ImportSourceProfile.LEDGER_PRO, inspected.detectedSourceProfile)
        assertEquals("tbl_ledger", inspected.selectedTable)
        // 2 active ledger rows + 1 standalone account opening balance row = 3 rows; deleted row filtered out
        assertEquals(3, inspected.rows.size)
        assertTrue(inspected.mappings.any { it.suggestedField == ImportTargetField.ENTRY_SIDE })
        assertTrue(inspected.autoFixes.any { it.issueTypeAr.contains("WAL") })
        assertTrue(inspected.autoFixes.any { it.issueTypeAr.contains("مضغوطة") })

        val execRes = importer.executeImport(inspected, inspected.mappings).getOrThrow()
        assertEquals(2, execRes.importedCustomers)
        assertEquals(3, execRes.importedTransactions)

        val adel = localSmartDb.customerDao().getCustomerByPhone("773112233")!!
        val naji = localSmartDb.customerDao().getCustomerByPhone("775556677")!!
        // Adel: 2000 DR - 500 CR = 1500 net balance; Naji: 900 opening balance
        assertEquals(1_500.0, localSmartDb.accountingDao().getCustomerBalanceOnce(adel.id), 0.01)
        assertEquals(900.0, localSmartDb.accountingDao().getCustomerBalanceOnce(naji.id), 0.01)
    }

    @Test
    fun topCustomersDebtPieChart_computesAnglesTopFiveWithOthersAndRendersInteractiveLegend() {
        fun sampleCwb(id: Long, name: String, bal: Double) = CustomerWithBalance(
            customer = CustomerEntity(id = id, accountNumber = "A$id", fullName = name, phoneNumber = "770$id"),
            openingBalance = bal,
            totalDebts = 0.0,
            totalDebitAdjustments = 0.0,
            totalPayments = 0.0,
            totalCreditAdjustments = 0.0,
            netBalance = bal,
            transactionCount = 1,
            lastTransactionDate = null
        )
        val customers = listOf(
            sampleCwb(1L, "شركة الأمل", 5_000.0),
            sampleCwb(2L, "أحمد ناصر", 2_000.0),
            sampleCwb(3L, "محمد غالب", 1_500.0),
            sampleCwb(4L, "سامي علي", 800.0),
            sampleCwb(5L, "وليد حسان", 400.0),
            sampleCwb(6L, "يوسف عمر", 200.0)
        )
        val extraSummary = listOf(
            CustomerDebtSummary(customerName = "باسم يحيى", totalDebt = 100.0, totalPaid = 0.0, remainingDebt = 100.0, debtCount = 1, overdueCount = 0),
            // Overlapping customer should not duplicate
            CustomerDebtSummary(customerName = "شركة الأمل", totalDebt = 5_000.0, totalPaid = 0.0, remainingDebt = 5_000.0, debtCount = 1, overdueCount = 0)
        )

        val arcs = computeTopCustomersDebtPieArcs(customers, extraSummary, topCount = 5)
        // Top 5 + "آخرون (2)" (200 + 100 = 300)
        assertEquals(6, arcs.size)
        assertEquals("شركة الأمل", arcs.first().label)
        assertEquals(50.0f, arcs.first().percentage, 0.1f)
        assertTrue(arcs.last().isOthersBucket)
        assertEquals(300.0, arcs.last().value, 0.01)
        assertEquals(100.0f, arcs.sumOf { it.percentage.toDouble() }.toFloat(), 0.2f)

        var openedId: Long? = null
        composeTestRule.setContent {
            SmartDebtTheme {
                TopCustomersDebtPieChartCard(
                    customers = customers,
                    customerSummaries = extraSummary,
                    currency = "ر.ي",
                    onOpenCustomerDetails = { openedId = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_debt_pie_chart_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_debt_pie_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debt_pie_legend_item_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debt_pie_open_customer_2").performClick()
        assertEquals(2L, openedId)
    }
}
