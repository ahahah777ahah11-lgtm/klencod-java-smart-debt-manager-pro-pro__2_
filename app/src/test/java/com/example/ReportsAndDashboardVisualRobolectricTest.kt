package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.TransactionType
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.domain.Formatters
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinancialReportsScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportsAndDashboardVisualRobolectricTest {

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
    fun financialReportsScreen_plots30DayPaymentTrendsPerCustomer() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb

        var cid1 = 0L
        var cid2 = 0L
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val repo = AccountingRepository(localSmartDb)
            val now = System.currentTimeMillis()
            cid1 = repo.createCustomer("ACC-R1", "شركة النجم", "0501111111", "", "", "", 12_000.0).getOrThrow()
            cid2 = repo.createCustomer("ACC-R2", "مؤسسة البدر", "0502222222", "", "", "", 9_000.0).getOrThrow()

            repo.addFinancialTransaction(
                customerId = cid1,
                type = TransactionType.PAYMENT,
                amount = 4_000.0,
                title = "دفعة نقدية",
                notes = "",
                transactionDate = now - 2L * 86_400_000L,
                idempotencyKey = "rep_p1"
            ).getOrThrow()

            repo.addFinancialTransaction(
                customerId = cid2,
                type = TransactionType.PAYMENT,
                amount = 2_500.0,
                title = "تحويل بنكي",
                notes = "",
                transactionDate = now - 5L * 86_400_000L,
                idempotencyKey = "rep_p2"
            ).getOrThrow()
        }

        val container = AppContainer(application, smartDbOverride = localSmartDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                FinancialReportsScreen(
                    viewModel = viewModel,
                    onOpenCustomerDetails = {},
                    onOpenCustomerStatements = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Switch to 30-Day Payment Trends category tab
        composeTestRule.onNodeWithTag("report_category_PAYMENT_TRENDS")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        val expectedAllTotal = Formatters.formatAmount(6_500.0, "ريال")
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText(expectedAllTotal).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("reports_30day_payment_trend_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reports_30day_payment_trend_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reports_30day_total_text").assertTextEquals(expectedAllTotal)

        // Filter trend chart to customer 1
        composeTestRule.onNodeWithTag("reports_trend_customer_chip_$cid1")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        val expectedCustomer1Total = Formatters.formatAmount(4_000.0, "ريال")
        composeTestRule.onNodeWithTag("reports_30day_total_text").assertTextEquals(expectedCustomer1Total)
    }

    @Test
    fun dashboardScreen_displaysTotalOutstandingDebtAndRecentPaymentVisualSummary() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val repo = AccountingRepository(localSmartDb)
            val now = System.currentTimeMillis()
            val cid = repo.createCustomer("ACC-D1", "متجر السعادة", "0507778888", "", "", "", 10_000.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = cid,
                type = TransactionType.PAYMENT,
                amount = 3_500.0,
                title = "دفعة سداد - نقدي",
                notes = "",
                transactionDate = now - 86_400_000L,
                idempotencyKey = "dash_p1"
            ).getOrThrow()
        }

        val container = AppContainer(application, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)
        val debtViewModel = DebtViewModel(localAppDb.debtDao())

        composeTestRule.setContent {
            SmartDebtTheme {
                DashboardScreen(
                    viewModel = viewModel,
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

        composeTestRule.waitForIdle()
        val expectedOutstanding = Formatters.formatAmount(6_500.0, "ريال")
        val expectedRecent7Days = Formatters.formatAmount(3_500.0, "ريال")
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText(expectedOutstanding).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_total_outstanding_card"))
        composeTestRule.onNodeWithTag("dashboard_total_outstanding_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_total_outstanding_amount").assertTextEquals(expectedOutstanding)
        composeTestRule.onNodeWithTag("dashboard_visual_summary_component").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_recent_payment_spark_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_recent_payments_total").assertTextEquals(expectedRecent7Days)
        composeTestRule.onNodeWithTag("dashboard_latest_payment_summary")
            .assertTextContains("متجر السعادة", substring = true)
    }
}
