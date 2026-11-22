package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.notifications.DeadlineUrgency
import com.example.notifications.DebtDeadlineNotifier
import com.example.notifications.DebtDeadlineScheduler
import com.example.ui.screens.RemindersScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.MainViewModel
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebtDeadlineNotificationRobolectricTest {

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
    fun evaluateDueAlerts_detectsOverdueAndApproaching_ignoresPaidAndFarFuture() {
        val now = DebtDeadlineNotifier.startOfDayMillis(1_700_000_000_000L) + 36_000_000L // 10:00 AM
        val dayMs = 86_400_000L

        val debts = listOf(
            Debt(id = 1, customerName = "أحمد المتأخر", amount = 1500.0, dueDate = now - 2 * dayMs, status = DebtStatuses.PENDING),
            Debt(id = 2, customerName = "سالم القريب", amount = 800.0, dueDate = now + 2 * dayMs, status = DebtStatuses.PENDING),
            Debt(id = 3, customerName = "خالد المسدد", amount = 900.0, dueDate = now - 3 * dayMs, status = DebtStatuses.PAID),
            Debt(id = 4, customerName = "فهد البعيد", amount = 1200.0, dueDate = now + 10 * dayMs, status = DebtStatuses.PENDING)
        )

        val alerts = DebtDeadlineNotifier.evaluateDueAlerts(
            debts = debts,
            transactions = emptyList(),
            reminders = emptyList(),
            customers = emptyList(),
            currency = "ريال",
            nowMillis = now,
            leadDays = 3
        )

        assertEquals(2, alerts.size)
        assertEquals("أحمد المتأخر", alerts[0].customerName)
        assertEquals(DeadlineUrgency.OVERDUE, alerts[0].urgency)
        assertEquals(-2L, alerts[0].daysDelta)

        assertEquals("سالم القريب", alerts[1].customerName)
        assertEquals(DeadlineUrgency.APPROACHING, alerts[1].urgency)
        assertEquals(2L, alerts[1].daysDelta)
    }

    @Test
    fun scheduler_schedulesCancelsAndDispatchesRealNotification() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
        val repo = AccountingRepository(localSmartDb)
        val now = System.currentTimeMillis()
        val cid = repo.createCustomer("ACC-N1", "شركة الأفق", "0501234567", "", "", "", 0.0).getOrThrow()
        repo.addFinancialTransaction(
            customerId = cid,
            type = TransactionType.DEBT,
            amount = 2_400.0,
            title = "فاتورة مستحقة",
            notes = "",
            transactionDate = now - 5 * 86_400_000L,
            dueDate = now - 86_400_000L, // overdue by 1 day
            idempotencyKey = "notif_tx_1"
        ).getOrThrow()

        DebtDeadlineScheduler.scheduleDailyCheck(application, hour = 9, minute = 30, leadDays = 5)
        val config = DebtDeadlineScheduler.getConfig(application)
        assertTrue(config.enabled)
        assertEquals(5, config.leadDays)

        val alarmManager = application.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())

        val alerts = DebtDeadlineScheduler.runImmediateCheck(
            context = application,
            smartDb = localSmartDb,
            appDb = localAppDb,
            nowMillis = now
        )
        assertEquals(1, alerts.size)
        assertEquals(DeadlineUrgency.OVERDUE, alerts.first().urgency)

        val notificationManager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotificationManager = Shadows.shadowOf(notificationManager)
        assertNotNull(notificationManager.getNotificationChannel(DebtDeadlineNotifier.CHANNEL_ID))
        assertTrue(shadowNotificationManager.allNotifications.isNotEmpty())
        val posted = shadowNotificationManager.allNotifications.first()
        assertEquals(DebtDeadlineNotifier.CHANNEL_ID, posted.channelId)

        DebtDeadlineScheduler.cancelScheduledChecks(application)
        assertFalse(DebtDeadlineScheduler.getConfig(application).enabled)
    }

    @Test
    fun remindersScreen_displaysScheduledControlsAlertsAndDispatchesNotification() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val localSmartDb = Room.inMemoryDatabaseBuilder(application, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        var debtId = 0L
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val now = System.currentTimeMillis()
            debtId = localSmartDb.debtDao().insertDebt(
                Debt(
                    customerName = "مؤسسة الفجر",
                    amount = 3_200.0,
                    dueDate = now + 86_400_000L, // approaching tomorrow
                    status = DebtStatuses.PENDING
                )
            )
        }

        val container = AppContainer(application, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                RemindersScreen(
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithText("فحص وإرسال تنبيه الآن (1)", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("notification_schedule_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_lead_days_7").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(7, DebtDeadlineScheduler.getLeadDays(application))

        composeTestRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("deadline_alerts_section"))
        composeTestRule.onNodeWithTag("deadline_alerts_section").assertIsDisplayed()

        composeTestRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("deadline_alert_card_debt_$debtId"))
        composeTestRule.onNodeWithTag("deadline_alert_card_debt_$debtId").assertIsDisplayed()

        composeTestRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("notification_check_now_button"))
        composeTestRule.onNodeWithTag("notification_check_now_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("notification_feedback_text")
            .assertIsDisplayed()
            .assertTextContains("تم إرسال إشعار تنبيه", substring = true)

        val notificationManager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotificationManager = Shadows.shadowOf(notificationManager)
        assertTrue(shadowNotificationManager.allNotifications.isNotEmpty())
    }
}
