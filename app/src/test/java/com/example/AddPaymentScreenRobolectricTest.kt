package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.di.AppContainer
import com.example.domain.Formatters
import com.example.ui.screens.AddPaymentScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.MainViewModel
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
class AddPaymentScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var smartDb: SmartDebtDatabase? = null

    @After
    fun cleanup() {
        smartDb?.close()
    }

    @Test
    fun addPaymentScreen_recordsPaymentWithMethodAndDate_andLinksToTransactionLedger() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb

        val customerId = runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val repo = com.example.data.repository.AccountingRepository(localSmartDb)
            repo.createCustomer(
                accountNumber = "ACC-PAY-101",
                fullName = "خالد منصور التميمي",
                phoneNumber = "0504445566",
                alternativePhone = "",
                address = "جدة",
                notes = "",
                openingDebitBalance = 10_000.0
            ).getOrThrow()
        }

        val container = AppContainer(application, smartDbOverride = localSmartDb)
        val viewModel = MainViewModel(container)

        var navigatedBack = false
        composeTestRule.setContent {
            SmartDebtTheme {
                AddPaymentScreen(
                    preselectedCustomerId = customerId,
                    viewModel = viewModel,
                    onBack = { navigatedBack = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("خالد منصور التميمي").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify preselected customer is shown
        composeTestRule.onNodeWithTag("payment_customer_selector").assertIsDisplayed()
        composeTestRule.onNodeWithText("خالد منصور التميمي").assertIsDisplayed()

        // Enter payment amount
        composeTestRule.onNodeWithTag("add_payment_amount_input")
            .performScrollTo()
            .performTextInput("3000")

        // Select BANK_TRANSFER payment method
        composeTestRule.onNodeWithTag("payment_method_${PaymentMethod.BANK_TRANSFER.name}")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // Select yesterday date chip
        val expectedYesterday = Formatters.formatDate(System.currentTimeMillis() - 86_400_000L)
        composeTestRule.onNodeWithTag("payment_date_yesterday_chip")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_date_selector")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_selected_date_text", useUnmergedTree = true)
            .assertIsDisplayed()

        // Enter receipt note
        composeTestRule.onNodeWithTag("add_payment_notes_input")
            .performScrollTo()
            .performTextInput("حوالة رقم 7781")

        // Preview card reflects updated balance & method
        composeTestRule.onNodeWithTag("payment_ledger_preview_card")
            .performScrollTo()
            .assertIsDisplayed()

        // Save payment to Room transaction ledger
        composeTestRule.onNodeWithTag("save_payment_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        val savedInDb = runCatching {
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                navigatedBack
            }
            true
        }.getOrElse { false }

        val txsAfter = runBlocking { localSmartDb.accountingDao().getCustomerTransactionsAscOnce(customerId) }
        assertTrue(
            "Screen should invoke onBack after payment persists (navigatedBack=$navigatedBack, txCount=${txsAfter.size}, txs=${txsAfter.map { it.transaction.type to it.transaction.amount }})",
            savedInDb && navigatedBack
        )

        runBlocking {
            val txs = localSmartDb.accountingDao().getCustomerTransactionsAscOnce(customerId)
            val paymentTx = txs.firstOrNull { it.transaction.type == TransactionType.PAYMENT }?.transaction
            requireNotNull(paymentTx) { "Payment transaction must exist in Room ledger" }
            assertEquals(3_000.0, paymentTx.amount, 0.01)
            assertEquals(-3_000.0, paymentTx.signedImpact, 0.01)
            assertTrue(
                "Expected title '${paymentTx.title}' to contain '${PaymentMethod.BANK_TRANSFER.labelAr}'",
                paymentTx.title.contains(PaymentMethod.BANK_TRANSFER.labelAr)
            )
            assertTrue(
                "Expected notes '${paymentTx.notes}' to contain payment method",
                paymentTx.notes.contains("طريقة السداد: ${PaymentMethod.BANK_TRANSFER.labelAr}")
            )
            assertTrue(
                "Expected notes '${paymentTx.notes}' to contain receipt note",
                paymentTx.notes.contains("حوالة رقم 7781")
            )
            assertEquals(expectedYesterday, Formatters.formatDate(paymentTx.transactionDate))

            val updatedBalance = localSmartDb.accountingDao().getCustomerBalanceOnce(customerId)
            assertEquals(7_000.0, updatedBalance, 0.01)
        }
    }
}
