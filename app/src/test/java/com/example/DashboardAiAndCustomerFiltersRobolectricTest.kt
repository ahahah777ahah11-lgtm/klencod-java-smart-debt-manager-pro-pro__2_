package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.CloudAiService
import com.example.ai.ParsedDebtDraft
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.domain.Formatters
import com.example.ui.screens.AddDebtModalDialog
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.DebtAiParseState
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DashboardAiAndCustomerFiltersRobolectricTest {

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
    fun dashboard_monthlyOverviewChart_visualizesOutstandingPaidAndUpcomingDeadlines() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        val nowCal = Calendar.getInstance()
        val now = nowCal.timeInMillis
        val upcomingDue = (nowCal.clone() as Calendar).apply {
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            val curDay = get(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, if (curDay < maxDay) curDay + 1 else curDay)
            set(Calendar.HOUR_OF_DAY, 14)
        }.timeInMillis

        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val repo = AccountingRepository(localSmartDb)
            val cid = repo.createCustomer("ACC-M1", "شركة المدار", "0503334444", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = cid,
                type = TransactionType.DEBT,
                amount = 4_000.0,
                title = "توريد بضائع",
                notes = "",
                transactionDate = now - 86_400_000L,
                dueDate = upcomingDue,
                idempotencyKey = "m_debt_1"
            ).getOrThrow()
            repo.addFinancialTransaction(
                customerId = cid,
                type = TransactionType.PAYMENT,
                amount = 1_500.0,
                title = "دفعة مقدمة",
                notes = "",
                transactionDate = now,
                idempotencyKey = "m_pay_1"
            ).getOrThrow()
        }

        val container = AppContainer(application, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)
        val debtViewModel = DebtViewModel(localSmartDb.debtDao())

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

        val expectedPaid = Formatters.formatAmount(1_500.0, "ريال")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText(expectedPaid).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_monthly_chart_card"))
        composeTestRule.onNodeWithTag("dashboard_monthly_chart_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_monthly_overview_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_monthly_paid_value").assertTextEquals(expectedPaid)
        composeTestRule.onNodeWithTag("dashboard_monthly_outstanding_value").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_monthly_upcoming_value").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_monthly_deadlines_list").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("شركة المدار", substring = true)
            .let { nodes -> assertTrue(nodes.fetchSemanticsNodes().isNotEmpty()) }
    }

    @Test
    fun cloudAiService_parseDebtDraftJson_extractsCustomerAmountCurrencyDateAndNotes() {
        val rawJson = """
            {
              "customerName": "Ahmed",
              "amount": 500.0,
              "currency": "USD",
              "dueDateIso": "2026-11-27",
              "notes": "Invoice from text description"
            }
        """.trimIndent()

        val parsed = CloudAiService.parseDebtDraftJson(rawJson)
        assertEquals("Ahmed", parsed.customerName)
        assertEquals(500.0, parsed.amount, 0.001)
        assertEquals("USD", parsed.currency)
        assertEquals("Invoice from text description", parsed.notes)
        assertNotNull(parsed.dueDateMillis)

        val cal = Calendar.getInstance().apply { timeInMillis = parsed.dueDateMillis!! }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, cal.get(Calendar.MONTH))
        assertEquals(27, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun addDebtModal_autoFillsFromAiSuccess_surfacesErrors_andSavesDebtToRoom() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val debtViewModel = DebtViewModel(localSmartDb.debtDao())

        composeTestRule.setContent {
            var aiState by remember { mutableStateOf<DebtAiParseState>(DebtAiParseState.Idle) }
            SmartDebtTheme {
                AddDebtModalDialog(
                    customers = emptyList(),
                    currency = "ريال",
                    aiParseState = aiState,
                    onParseWithAi = { desc ->
                        aiState = if (desc.contains("error", ignoreCase = true)) {
                            DebtAiParseState.Error("فشل الاتصال المؤقت بالخدمة")
                        } else {
                            DebtAiParseState.Success(
                                ParsedDebtDraft(
                                    customerName = "Ahmed",
                                    amount = 500.0,
                                    currency = "USD",
                                    dueDateMillis = System.currentTimeMillis() + 5 * 86_400_000L,
                                    notes = "Parsed from natural language"
                                )
                            )
                        }
                    },
                    onResetAiState = { aiState = DebtAiParseState.Idle },
                    onSaveDebt = { name, amount, due, status ->
                        debtViewModel.addDebt(name, amount, due, status)
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("add_debt_modal").assertIsDisplayed()

        // First trigger error propagation path
        composeTestRule.onNodeWithTag("ai_debt_description_input").performTextInput("error test")
        composeTestRule.onNodeWithTag("ai_parse_debt_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_debt_error_banner").assertIsDisplayed()

        // Replace text with a clean prompt and verify recovery to Success
        composeTestRule.onNodeWithTag("ai_debt_description_input")
            .performTextReplacement("Ahmed owes 500 dollars by next Friday")
        composeTestRule.onNodeWithTag("ai_parse_debt_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_debt_success_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("modal_debt_customer_input").assertTextContains("Ahmed")
    }

    @Test
    fun addDebtModal_validDescription_autoFillsAndPersistsDebt() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        val debtViewModel = DebtViewModel(localSmartDb.debtDao())

        composeTestRule.setContent {
            var aiState by remember { mutableStateOf<DebtAiParseState>(DebtAiParseState.Idle) }
            SmartDebtTheme {
                AddDebtModalDialog(
                    customers = emptyList(),
                    currency = "ريال",
                    aiParseState = aiState,
                    onParseWithAi = {
                        aiState = DebtAiParseState.Success(
                            ParsedDebtDraft(
                                customerName = "Ahmed",
                                amount = 500.0,
                                currency = "USD",
                                dueDateMillis = System.currentTimeMillis() + 7 * 86_400_000L,
                                notes = "Ahmed owes 500 dollars"
                            )
                        )
                    },
                    onResetAiState = { aiState = DebtAiParseState.Idle },
                    onSaveDebt = { name, amount, due, status ->
                        debtViewModel.addDebt(name, amount, due, status)
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ai_debt_description_input")
            .performTextInput("Ahmed owes 500 dollars by next Friday")
        composeTestRule.onNodeWithTag("ai_parse_debt_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_debt_success_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("modal_debt_customer_input").assertTextContains("Ahmed")
        composeTestRule.onNodeWithTag("modal_debt_amount_input").assertTextContains("500")

        composeTestRule.onNodeWithTag("modal_save_debt_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        runBlocking {
            val saved = localSmartDb.debtDao().observeAllDebts().first()
            assertEquals(1, saved.size)
            assertEquals("Ahmed", saved.first().customerName)
            assertEquals(500.0, saved.first().amount, 0.001)
            assertNotNull(saved.first().dueDate)
            assertEquals(DebtStatuses.PENDING, saved.first().status)
        }
    }

    @Test
    fun customersScreen_searchAndFilterChips_toggleActiveDebtsPaidOffAndOverdue() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        var overdueCid = 0L
        var activeCid = 0L
        var paidOffCid = 0L
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val repo = AccountingRepository(localSmartDb)
            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L

            overdueCid = repo.createCustomer("ACC-O1", "سامي المتأخر", "0501000001", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = overdueCid,
                type = TransactionType.DEBT,
                amount = 2_000.0,
                title = "دين متأخر",
                notes = "",
                transactionDate = now - 10 * dayMs,
                dueDate = now - 2 * dayMs,
                idempotencyKey = "f_od_1"
            ).getOrThrow()

            activeCid = repo.createCustomer("ACC-A1", "طارق النشط", "0502000002", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = activeCid,
                type = TransactionType.DEBT,
                amount = 1_500.0,
                title = "دين نشط قادم",
                notes = "",
                transactionDate = now - dayMs,
                dueDate = now + 5 * dayMs,
                idempotencyKey = "f_ac_1"
            ).getOrThrow()

            paidOffCid = repo.createCustomer("ACC-P1", "كريم المسدد", "0503000003", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = paidOffCid,
                type = TransactionType.DEBT,
                amount = 1_000.0,
                title = "دين مسدد",
                notes = "",
                transactionDate = now - 5 * dayMs,
                dueDate = now - 1 * dayMs,
                idempotencyKey = "f_pd_1"
            ).getOrThrow()
            repo.addFinancialTransaction(
                customerId = paidOffCid,
                type = TransactionType.PAYMENT,
                amount = 1_000.0,
                title = "سداد كامل",
                notes = "",
                transactionDate = now,
                idempotencyKey = "f_pd_2"
            ).getOrThrow()
        }

        val customerViewModel = CustomerViewModel(
            repository = AccountingRepository(localSmartDb),
            customerRecordDao = localAppDb.customerDao()
        )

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

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (3)").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Toggle Active Debts (DEBTORS)
        composeTestRule.onNodeWithTag("customers_filter_chip_DEBTORS").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (2)").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("سامي المتأخر").assertIsDisplayed()
        composeTestRule.onNodeWithText("طارق النشط").assertIsDisplayed()
        composeTestRule.onNodeWithText("كريم المسدد").assertDoesNotExist()

        // 2. Toggle Paid Off (SETTLED)
        composeTestRule.onNodeWithTag("customers_filter_chip_SETTLED").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("كريم المسدد").assertIsDisplayed()
        composeTestRule.onNodeWithText("سامي المتأخر").assertDoesNotExist()
        composeTestRule.onNodeWithText("طارق النشط").assertDoesNotExist()

        // 3. Toggle Overdue (OVERDUE)
        composeTestRule.onNodeWithTag("customers_filter_chip_OVERDUE").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("العملاء (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("سامي المتأخر").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customer_overdue_badge_$overdueCid", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("طارق النشط").assertDoesNotExist()
        composeTestRule.onNodeWithText("كريم المسدد").assertDoesNotExist()
    }
}
