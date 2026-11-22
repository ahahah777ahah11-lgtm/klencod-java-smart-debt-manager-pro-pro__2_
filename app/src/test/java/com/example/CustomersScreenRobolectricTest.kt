package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.Customer
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.CustomerStatuses
import com.example.data.remote.AuthSessionProvider
import com.example.data.remote.AuthUserSession
import com.example.data.remote.CloudSyncRepository
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.ui.navigation.AppNavigation
import com.example.ui.navigation.RouteAddCustomer
import com.example.ui.navigation.RouteCustomers
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomersScreenRobolectricTest {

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
    fun customersScreen_displaysDatabaseCustomers_filtersWithSearch_andNavigatesToAddCustomer() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val container = AppContainer(application)
        val mainViewModel = MainViewModel(container)

        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        var ledgerCustomerId = 0L
        var directoryCustomerId = 0L
        runBlocking {
            ledgerCustomerId = localSmartDb.customerDao().insertCustomer(
                CustomerEntity(
                    accountNumber = "ACC-101",
                    fullName = "أحمد سالم الحربي",
                    phoneNumber = "0501112233",
                    status = CustomerStatus.ACTIVE
                )
            )
            directoryCustomerId = localAppDb.customerDao().insertCustomer(
                Customer(
                    name = "شركة الفجر للمواد",
                    phone = "0559998877",
                    alternativePhone = "0112233445",
                    address = "الرياض - العليا",
                    status = CustomerStatuses.ACTIVE
                )
            )
        }

        val customerViewModel = CustomerViewModel(
            repository = AccountingRepository(localSmartDb),
            customerRecordDao = localAppDb.customerDao()
        )
        val debtViewModel = DebtViewModel(localAppDb.debtDao())
        val signedInAuth = object : AuthSessionProvider {
            private val state = MutableStateFlow<AuthUserSession?>(
                AuthUserSession("test_uid_cust", "مختبر", "test@example.com", null)
            )
            override val authStateFlow: Flow<AuthUserSession?> = state
            override fun currentSession(): AuthUserSession? = state.value
            override suspend fun signInWithGoogleIdToken(idToken: String) = Result.success(state.value!!)
            override suspend fun signOutFirebase() { state.value = null }
        }
        val cloudSyncViewModel = CloudSyncViewModel(
            CloudSyncRepository(application, localSmartDb, authProvider = signedInAuth)
        )
        lateinit var navController: NavHostController

        composeTestRule.setContent {
            navController = rememberNavController()
            SmartDebtTheme {
                AppNavigation(
                    viewModel = mainViewModel,
                    debtViewModel = debtViewModel,
                    customerViewModel = customerViewModel,
                    cloudSyncViewModel = cloudSyncViewModel,
                    navController = navController
                )
            }
        }

        composeTestRule.waitForIdle()
        // Navigate to Customers tab
        composeTestRule.onNodeWithTag("nav_customers").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(
            "Destination should be RouteCustomers",
            navController.currentBackStackEntry?.destination?.hasRoute<RouteCustomers>() == true
        )

        // Wait for DB flows to populate UI
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("العملاء (2)").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("customers_header_title").assertTextContains("العملاء (2)")
        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_card_$ledgerCustomerId"))
        composeTestRule.onNodeWithText("أحمد سالم الحربي").assertIsDisplayed()

        composeTestRule.onNodeWithTag("customers_list")
            .performScrollToNode(hasTestTag("customer_record_card_$directoryCustomerId"))
        composeTestRule.onNodeWithText("شركة الفجر للمواد").assertIsDisplayed()

        // Search bar filters the displayed customers
        composeTestRule.onNodeWithTag("customers_search_input")
            .assertIsDisplayed()
            .performTextInput("الفجر")
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("أحمد سالم الحربي").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithTag("customers_header_title").assertTextContains("العملاء (1)")
        composeTestRule.onNodeWithText("شركة الفجر للمواد").assertIsDisplayed()
        composeTestRule.onNodeWithText("أحمد سالم الحربي").assertDoesNotExist()

        // Search bar filters by phone number in real time as user types
        composeTestRule.onNodeWithTag("customers_search_input")
            .performTextReplacement("050111")
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("أحمد سالم الحربي").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("customers_header_title").assertTextContains("العملاء (1)")
        composeTestRule.onNodeWithText("أحمد سالم الحربي").assertIsDisplayed()
        composeTestRule.onNodeWithText("شركة الفجر للمواد").assertDoesNotExist()

        // Click Add Customer button and verify navigation to RouteAddCustomer
        composeTestRule.onNodeWithTag("customers_add_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(
            "Clicking Add Customer button should navigate to RouteAddCustomer",
            navController.currentBackStackEntry?.destination?.hasRoute<RouteAddCustomer>() == true
        )
        composeTestRule.onNodeWithTag("add_customer_name_input").assertIsDisplayed()
    }
}
