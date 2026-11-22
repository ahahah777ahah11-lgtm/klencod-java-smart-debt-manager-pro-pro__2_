package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.remote.AuthSessionProvider
import com.example.data.remote.AuthUserSession
import com.example.data.remote.CloudSyncRepository
import com.example.di.AppContainer
import com.example.domain.Formatters
import com.example.ui.navigation.AppNavigation
import com.example.ui.navigation.RouteAddDebt
import com.example.ui.navigation.RouteDashboard
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var testAppDb: AppDatabase? = null

    @After
    fun cleanup() {
        testAppDb?.close()
    }

    @Test
    fun dashboardToAddDebtTransition_navigatesAndDisplaysDebtsFromRoomDao() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val container = AppContainer(application)
        val viewModel = MainViewModel(container)
        val appDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testAppDb = appDb

        var pendingDebtId = 0L
        var paidDebtId = 0L
        runBlocking {
            pendingDebtId = appDb.debtDao().insertDebt(
                Debt(
                    customerName = "شركة النور التجارية",
                    amount = 7_500.0,
                    dueDate = 1_800_000_000_000L,
                    status = DebtStatuses.PENDING
                )
            )
            paidDebtId = appDb.debtDao().insertDebt(
                Debt(
                    customerName = "مؤسسة الأمل",
                    amount = 2_500.0,
                    dueDate = 1_800_000_000_000L,
                    status = DebtStatuses.PAID
                )
            )
        }
        val debtViewModel = DebtViewModel(appDb.debtDao())
        val signedInAuth = object : AuthSessionProvider {
            private val state = MutableStateFlow<AuthUserSession?>(
                AuthUserSession("test_uid_1", "مختبر", "test@example.com", null)
            )
            override val authStateFlow: Flow<AuthUserSession?> = state
            override fun currentSession(): AuthUserSession? = state.value
            override suspend fun signInWithGoogleIdToken(idToken: String) = Result.success(state.value!!)
            override suspend fun signOutFirebase() { state.value = null }
        }
        val cloudSyncViewModel = CloudSyncViewModel(
            CloudSyncRepository(application, container.database, authProvider = signedInAuth)
        )
        lateinit var navController: NavHostController

        composeTestRule.setContent {
            navController = rememberNavController()
            SmartDebtTheme {
                AppNavigation(
                    viewModel = viewModel,
                    debtViewModel = debtViewModel,
                    cloudSyncViewModel = cloudSyncViewModel,
                    navController = navController
                )
            }
        }

        composeTestRule.waitForIdle()
        assertTrue(
            "Initial route should be RouteDashboard",
            navController.currentBackStackEntry?.destination?.hasRoute<RouteDashboard>() == true
        )

        val expectedTotalText = Formatters.formatAmount(7_500.0, "ريال")
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText(expectedTotalText).fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Verify Total Outstanding Debt Card at top of Dashboard reflects DB sum (7,500 pending only)
        composeTestRule.onNodeWithTag("dashboard_total_outstanding_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_total_outstanding_amount")
            .assertIsDisplayed()
            .assertTextEquals(expectedTotalText)

        // 2. Verify Top Filter Button toggles All -> Pending -> Paid -> All
        composeTestRule.onNodeWithTag("dashboard_debt_filter_button").assertIsDisplayed().performClick() // Pending
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("debt_item_$pendingDebtId"))
        composeTestRule.onNodeWithTag("debt_item_$pendingDebtId").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTag("debt_item_$paidDebtId").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithTag("dashboard_list").performScrollToIndex(0)
        composeTestRule.onNodeWithTag("dashboard_debt_filter_button").assertIsDisplayed().performClick() // Paid
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("debt_item_$paidDebtId"))
        composeTestRule.onNodeWithTag("debt_item_$paidDebtId").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTag("debt_item_$pendingDebtId").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithTag("dashboard_list").performScrollToIndex(0)
        composeTestRule.onNodeWithTag("dashboard_debt_filter_button").assertIsDisplayed().performClick() // Back to All
        composeTestRule.waitForIdle()

        // 3. Verify Search Bar at top filters debts by customer name
        composeTestRule.onNodeWithTag("dashboard_debt_search_bar")
            .assertIsDisplayed()
            .performTextInput("الأمل")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("debt_item_$paidDebtId"))
        composeTestRule.onNodeWithTag("debt_item_$paidDebtId").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // 3b. Verify Debt Details Bottom Sheet expands with dates and transaction history
        composeTestRule.onNodeWithTag("debt_detail_bottom_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debt_sheet_customer_name").assertTextEquals("مؤسسة الأمل")
        composeTestRule.onNodeWithTag("debt_sheet_due_date").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debt_sheet_history_header").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debt_sheet_close_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debt_sheet_customer_name").assertDoesNotExist()
        assertEquals(0, composeTestRule.onAllNodesWithTag("debt_item_$pendingDebtId").fetchSemanticsNodes().size)

        // 4. Transition via Dashboard FAB -> Add Debt -> Back
        composeTestRule.onNodeWithTag("dashboard_add_debt_fab")
            .assertIsDisplayed()
            .performClick()

        composeTestRule.waitForIdle()
        assertTrue(
            "Route should transition to RouteAddDebt via FAB",
            navController.currentBackStackEntry?.destination?.hasRoute<RouteAddDebt>() == true
        )
        composeTestRule.onNodeWithTag("add_debt_amount_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_debt_button").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("top_bar_back_button")
            .assertIsDisplayed()
            .performClick()

        composeTestRule.waitForIdle()
        assertTrue(
            "Back should return to RouteDashboard",
            navController.currentBackStackEntry?.destination?.hasRoute<RouteDashboard>() == true
        )
    }
}
