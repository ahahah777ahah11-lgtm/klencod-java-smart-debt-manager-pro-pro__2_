package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.io.DebtReportExporter
import com.example.data.io.StatementExporter
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.data.remote.AuthSessionProvider
import com.example.data.remote.AuthUserSession
import com.example.data.remote.CloudCustomer
import com.example.data.remote.CloudDebt
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.CloudTransaction
import com.example.data.remote.UserSyncProfile
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.ui.navigation.AppNavigation
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncExportAndMultiSelectRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var smartDb: SmartDebtDatabase? = null
    private var appDb: AppDatabase? = null

    @After
    fun cleanup() {
        smartDb?.close()
        appDb?.close()
    }

    @Test
    fun appNavigation_launchesDashboardDirectlyWithoutLogin_andLinksGoogleDrive() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        val sessionFlow = MutableStateFlow<AuthUserSession?>(null)
        val fakeAuth = object : AuthSessionProvider {
            override val authStateFlow: Flow<AuthUserSession?> = sessionFlow
            override fun currentSession(): AuthUserSession? = sessionFlow.value
            override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUserSession> {
                val user = AuthUserSession("uid_google_1", "أحمد", "ahmed@gmail.com", null)
                sessionFlow.value = user
                return Result.success(user)
            }
            override suspend fun signOutFirebase() {
                sessionFlow.value = null
            }
        }
        val container = AppContainer(
            context = application,
            smartDbOverride = localSmartDb,
            appDbOverride = localAppDb,
            authProviderOverride = fakeAuth
        )
        val mainViewModel = MainViewModel(container)
        val cloudSyncViewModel = CloudSyncViewModel(container.cloudSyncRepository)

        composeTestRule.setContent {
            SmartDebtTheme {
                AppNavigation(
                    viewModel = mainViewModel,
                    cloudSyncViewModel = cloudSyncViewModel
                )
            }
        }

        // Launches straight into Dashboard without any Google Sign-In blocking gate
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onNodeWithTag("dashboard_total_outstanding_card")
                .let { runCatching { it.assertIsDisplayed() }.isSuccess }
        }

        // Navigate to Google Drive sync screen via the top cloud pill
        composeTestRule.onNodeWithTag("dashboard_cloud_sync_pill").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onNodeWithTag("cloud_sync_screen")
                .let { runCatching { it.assertIsDisplayed() }.isSuccess }
        }
        composeTestRule.onNodeWithTag("drive_choose_google_account_button").assertIsDisplayed()

        // Link Google Drive account via email and enable daily auto-sync
        cloudSyncViewModel.linkGoogleDriveWithEmail(application, "merchant@gmail.com", "متجر النور")
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onNodeWithTag("drive_linked_account_card")
                .let { runCatching { it.assertIsDisplayed() }.isSuccess }
        }
        composeTestRule.onNodeWithTag("drive_daily_auto_sync_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cloud_sync_screen")
            .performScrollToNode(hasTestTag("drive_sync_now_button"))
        composeTestRule.onNodeWithTag("drive_sync_now_button").assertIsDisplayed()
    }

    @Test
    fun cloudSyncModels_toWriteMap_omitsDocumentIdAndNullOptionals() {
        val profile = UserSyncProfile(id = "u1", displayName = "علي", email = "ali@example.com", storeName = "المتجر")
        val pMap = profile.toWriteMap()
        assertFalse(pMap.containsKey("id"))
        assertTrue(pMap.containsKey("lastSyncedAt"))
        assertTrue(pMap.containsKey("updatedAt"))

        val cust = CloudCustomer(id = "c1", accountNumber = "ACC-1", fullName = "سعيد")
        val cMap = cust.toWriteMap()
        assertFalse(cMap.containsKey("id"))
        assertEquals("ACTIVE", cMap["status"])

        val debtNoDue = CloudDebt(id = "d1", syncKey = "d_abc", customerName = "سعيد", amount = 500.0, dueDateMillis = null)
        val dMap = debtNoDue.toWriteMap()
        assertFalse(dMap.containsKey("id"))
        assertFalse(dMap.containsKey("dueDateMillis"))

        val txNoDue = CloudTransaction(
            id = "tx1",
            customerAccountNumber = "ACC-1",
            customerName = "سعيد",
            type = "DEBT",
            amount = 500.0,
            signedImpact = 500.0,
            title = "فاتورة",
            idempotencyKey = "k1",
            dueDateMillis = null
        )
        val tMap = txNoDue.toWriteMap()
        assertFalse(tMap.containsKey("id"))
        assertFalse(tMap.containsKey("dueDateMillis"))
        assertEquals(false, tMap["reversed"])
    }

    @Test
    fun debtReportExporter_generatesValidCsvAndPdf_andDashboardShowsExportButtons() {
        val debts = listOf(
            Debt(id = 1L, customerName = "خالد العمري", amount = 1200.0, dueDate = 1_800_000_000_000L, status = DebtStatuses.PENDING),
            Debt(id = 2L, customerName = "فهد السالم", amount = 800.0, dueDate = 1_790_000_000_000L, status = DebtStatuses.PAID)
        )
        val doc = DebtReportExporter.buildDebtReportDocument(
            debts = debts,
            currency = "ريال",
            storeName = "متجر النور",
            filterLabel = "جميع الديون"
        )
        assertEquals(2, doc.rows.size)

        val csvOut = ByteArrayOutputStream()
        StatementExporter.exportCsv(csvOut, doc)
        val csvText = csvOut.toString(Charsets.UTF_8.name())
        assertTrue(csvText.contains("خالد العمري"))
        assertTrue(csvText.contains("فهد السالم"))
        assertTrue(csvText.contains("1,200") || csvText.contains("1200"))

        val pdfOut = ByteArrayOutputStream()
        StatementExporter.exportPdf(pdfOut, doc)
        val pdfBytes = pdfOut.toByteArray()
        assertTrue("PDF output should be non-empty", pdfBytes.size > 100)
        assertEquals("%PDF", String(pdfBytes.take(4).toByteArray(), Charsets.US_ASCII))

        // Verify Dashboard renders export PDF and CSV buttons
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val container = AppContainer(application, smartDbOverride = localSmartDb)
        val mainViewModel = MainViewModel(container)
        val debtViewModel = DebtViewModel(localSmartDb.debtDao())

        composeTestRule.setContent {
            SmartDebtTheme {
                DashboardScreen(
                    viewModel = mainViewModel,
                    debtViewModel = debtViewModel,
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
        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_export_debts_pdf_btn"))
        composeTestRule.onNodeWithTag("dashboard_export_debts_pdf_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_export_debts_csv_btn").assertIsDisplayed()
    }

    @Test
    fun customersScreen_multiSelect_marksMultipleDebtsPaid_andDeletesMultipleSimultaneously() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        val repo = AccountingRepository(localSmartDb)
        var c1Id = 0L
        var c2Id = 0L
        var c3Id = 0L
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            c1Id = repo.createCustomer("ACC-MS1", "أول عميل", "0500000001", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(c1Id, TransactionType.DEBT, 500.0, "فاتورة 1", "", System.currentTimeMillis(), null, "ms_tx1", false).getOrThrow()

            c2Id = repo.createCustomer("ACC-MS2", "ثاني عميل", "0500000002", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(c2Id, TransactionType.DEBT, 700.0, "فاتورة 2", "", System.currentTimeMillis(), null, "ms_tx2", false).getOrThrow()

            c3Id = repo.createCustomer("ACC-MS3", "ثالث عميل", "0500000003", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(c3Id, TransactionType.DEBT, 300.0, "فاتورة 3", "", System.currentTimeMillis(), null, "ms_tx3", false).getOrThrow()
        }

        val customerViewModel = CustomerViewModel(repo, localAppDb.customerDao())

        composeTestRule.setContent {
            SmartDebtTheme {
                CustomersScreen(
                    customerViewModel = customerViewModel,
                    onOpenCustomerDetails = {},
                    onOpenAddCustomer = {},
                    onOpenSms = {},
                    onOpenStatement = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (3)").fetchSemanticsNodes().isNotEmpty()
        }

        // Enter multi-select and select c1 & c2 -> Mark Paid
        composeTestRule.onNodeWithTag("customers_toggle_multiselect_btn").performClick()
        composeTestRule.onNodeWithTag("customers_selection_action_bar").assertIsDisplayed()

        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_checkbox_$c1Id"))
        composeTestRule.onNodeWithTag("customer_checkbox_$c1Id").performClick()
        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_checkbox_$c2Id"))
        composeTestRule.onNodeWithTag("customer_checkbox_$c2Id").performClick()
        composeTestRule.onNodeWithTag("customers_batch_mark_paid_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_dialog_confirm_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            val dbSettled = runBlocking {
                val b1 = localSmartDb.accountingDao().getCustomerBalanceOnce(c1Id)
                val b2 = localSmartDb.accountingDao().getCustomerBalanceOnce(c2Id)
                val allDebts = localSmartDb.debtDao().getAllDebtsOnce()
                val settledCount = allDebts.count { it.status == DebtStatuses.PAID }
                b1 == 0.0 && b2 == 0.0 && settledCount == 2
            }
            val uiReset = !customerViewModel.uiState.value.isSelectionMode &&
                composeTestRule.onAllNodesWithText("تم تسجيل سداد الديون للعملاء المحددين بنجاح")
                    .fetchSemanticsNodes().isNotEmpty()
            dbSettled && uiReset
        }

        // Re-enter multi-select and batch delete c2 & c3 simultaneously
        composeTestRule.onNodeWithTag("customers_toggle_multiselect_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_checkbox_$c2Id"))
        composeTestRule.onNodeWithTag("customer_checkbox_$c2Id").performClick()
        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_checkbox_$c3Id"))
        composeTestRule.onNodeWithTag("customer_checkbox_$c3Id").performClick()
        composeTestRule.waitUntil(timeoutMillis = 2_000) {
            ShadowLooper.idleMainLooper()
            customerViewModel.uiState.value.selectedCount == 2
        }
        composeTestRule.onNodeWithTag("customers_batch_delete_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 2_000) {
            ShadowLooper.idleMainLooper()
            runCatching {
                composeTestRule.onNodeWithTag("confirm_dialog_confirm_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("confirm_dialog_confirm_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (1)").fetchSemanticsNodes().isNotEmpty()
        }

        runBlocking {
            val remainingCustomers = localSmartDb.customerDao().getAllCustomersOnce()
            assertEquals(1, remainingCustomers.size)
            assertEquals(c1Id, remainingCustomers.first().id)
            val remainingDebts = localSmartDb.debtDao().getAllDebtsOnce()
            assertEquals(1, remainingDebts.size)
        }
    }
}
