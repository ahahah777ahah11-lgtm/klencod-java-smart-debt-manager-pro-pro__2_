package com.example

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.ai.CloudAiService
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.TransactionType
import com.example.data.repository.AccountingRepository
import com.example.di.AppContainer
import com.example.domain.AppIconManager
import com.example.domain.AppIconVariant
import com.example.domain.YemenFinanceDirectory
import com.example.domain.YemenProviderCategory
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.IconChangerScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.YemenFinanceScreen
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.MainViewModel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExpandedFeaturesRobolectricTest {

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
    fun migration2To3_addsAllNewAppSettingsColumnsWithDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v2_v3.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `storeName` TEXT NOT NULL,
                        `contactPhone` TEXT NOT NULL,
                        `defaultCurrency` TEXT NOT NULL,
                        `themeMode` TEXT NOT NULL,
                        `colorSchemePreset` TEXT NOT NULL,
                        `fontFamilyPreset` TEXT NOT NULL,
                        `fontScaleMultiplier` REAL NOT NULL,
                        `allowCustomerCreditBalance` INTEGER NOT NULL,
                        `requireConfirmationForOverpayment` INTEGER NOT NULL,
                        `deductTransferFeesFromCustomer` INTEGER NOT NULL,
                        `autoAllocateOldestDebts` INTEGER NOT NULL,
                        `cloudAiEnabled` INTEGER NOT NULL,
                        `cloudAiConsentGranted` INTEGER NOT NULL,
                        `shareNamesWithCloudAi` INTEGER NOT NULL,
                        `schemaVersion` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                val cv = ContentValues().apply {
                    put("id", 1)
                    put("storeName", "متجر التجربة")
                    put("contactPhone", "771234567")
                    put("defaultCurrency", "ر.ي")
                    put("themeMode", "SYSTEM")
                    put("colorSchemePreset", "NAVY_OFFICIAL")
                    put("fontFamilyPreset", "CAIRO")
                    put("fontScaleMultiplier", 1.0f)
                    put("allowCustomerCreditBalance", 1)
                    put("requireConfirmationForOverpayment", 1)
                    put("deductTransferFeesFromCustomer", 1)
                    put("autoAllocateOldestDebts", 1)
                    put("cloudAiEnabled", 0)
                    put("cloudAiConsentGranted", 0)
                    put("shareNamesWithCloudAi", 0)
                    put("schemaVersion", 2)
                }
                db.insert("app_settings", SQLiteDatabase.CONFLICT_REPLACE, cv)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqliteDb = helper.writableDatabase
        SmartDebtDatabase.MIGRATION_2_3.migrate(sqliteDb)

        sqliteDb.query("SELECT * FROM app_settings WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("متجر التجربة", cursor.getString(cursor.getColumnIndexOrThrow("storeName")))
            assertEquals("#103B59", cursor.getString(cursor.getColumnIndexOrThrow("customPrimaryColorHex")))
            assertEquals("MATCH_THEME", cursor.getString(cursor.getColumnIndexOrThrow("iconTintPreset")))
            assertEquals("DEFAULT", cursor.getString(cursor.getColumnIndexOrThrow("appIconVariantId")))
            assertEquals("ROUNDED", cursor.getString(cursor.getColumnIndexOrThrow("cardCornerStyle")))
            assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("compactDensity")))
            assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("autoRemindAllEnabled")))
            assertEquals("ALL_DEBTORS", cursor.getString(cursor.getColumnIndexOrThrow("autoRemindScope")))
            assertEquals(7, cursor.getInt(cursor.getColumnIndexOrThrow("autoRemindIntervalDays")))
            assertEquals(9, cursor.getInt(cursor.getColumnIndexOrThrow("autoRemindHour")))
            assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("autoRemindMinute")))
            assertEquals("SMS", cursor.getString(cursor.getColumnIndexOrThrow("autoRemindChannel")))
            assertEquals(430.0, cursor.getDouble(cursor.getColumnIndexOrThrow("preferredYemenCurrencyRateSar")), 0.01)
            assertEquals(1620.0, cursor.getDouble(cursor.getColumnIndexOrThrow("preferredYemenCurrencyRateUsd")), 0.01)
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun yemenDirectory_andLocalRemittanceParser_coverBanksExchangersAndWallets() {
        val providers = YemenFinanceDirectory.allProviders
        assertTrue(providers.size >= 30)
        YemenProviderCategory.entries.forEach { cat ->
            assertTrue("Category $cat must have providers", providers.any { it.category == cat })
        }

        val kuraimi = YemenFinanceDirectory.findBestProviderByText("حوالة عبر بنك الكريمي للتمويل")
        assertNotNull(kuraimi)
        assertEquals("kuraimi", kuraimi?.normalizedKey)

        val jawali = YemenFinanceDirectory.findBestProviderByText("إشعار استلام جوالي بمبلغ 25000")
        assertNotNull(jawali)
        assertEquals("jawali", jawali?.normalizedKey)

        val yerFromSar = YemenFinanceDirectory.convertYemenAmount(100.0, "ر.س", "ر.ي", 430.0, 1620.0)
        assertEquals(43000.0, yerFromSar, 0.01)
        val usdFromYer = YemenFinanceDirectory.convertYemenAmount(1620.0, "ر.ي", "$", 430.0, 1620.0)
        assertEquals(1.0, usdFromYer, 0.01)

        val smsHint = YemenFinanceDirectory.extractLocalRemittanceHint(
            "النجم للصرافة: تم ارسال حوالة رقم ت/8004512 بمبلغ 50000 ر.ي رسوم 500 من محمد صالح 771234567"
        )
        assertTrue(smsHint.providerName.contains("النجم"))
        assertEquals("ت/8004512", smsHint.referenceNumber)
        assertEquals(50000.0, smsHint.amount, 0.01)
        assertEquals("ر.ي", smsHint.currency)
        assertEquals(500.0, smsHint.fees, 0.01)
        assertEquals("771234567", smsHint.senderPhone)
    }

    @Test
    fun cloudAiService_parseYemenRemittanceJson_parsesStructuredOutput() {
        val json = """
            {
              "providerName": "بنك الكريمي",
              "referenceNumber": "KRM-99881",
              "senderName": "ياسر الحداد",
              "senderPhone": "777654321",
              "receiverName": "المتجر",
              "amount": 1200.5,
              "currency": "ر.س",
              "fees": 15.0,
              "notes": "تحويل فوري"
            }
        """.trimIndent()
        val parsed = CloudAiService.parseYemenRemittanceJson(json)
        assertEquals("بنك الكريمي", parsed.providerName)
        assertEquals("KRM-99881", parsed.referenceNumber)
        assertEquals("ياسر الحداد", parsed.senderName)
        assertEquals("777654321", parsed.senderPhone)
        assertEquals(1200.5, parsed.amount, 0.01)
        assertEquals("ر.س", parsed.currency)
        assertEquals(15.0, parsed.fees, 0.01)
    }

    @Test
    fun repository_autoRemindersAndImportAllYemenProviders_workAndPreventDuplicates() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
        val repo = AccountingRepository(localSmartDb)

        val now = System.currentTimeMillis()
        val overdueCustId = repo.createCustomer("A-1", "سالم المتأخر", "771111111", "", "", "", 0.0).getOrThrow()
        repo.addFinancialTransaction(
            customerId = overdueCustId,
            type = TransactionType.DEBT,
            amount = 10_000.0,
            title = "فاتورة متأخرة",
            notes = "",
            transactionDate = now - 10 * 86_400_000L,
            dueDate = now - 2 * 86_400_000L,
            idempotencyKey = "over_tx_1"
        ).getOrThrow()

        val futureCustId = repo.createCustomer("A-2", "عادل القادم", "772222222", "", "", "", 0.0).getOrThrow()
        repo.addFinancialTransaction(
            customerId = futureCustId,
            type = TransactionType.DEBT,
            amount = 5_000.0,
            title = "فاتورة مؤجلة",
            notes = "",
            transactionDate = now,
            dueDate = now + 20 * 86_400_000L,
            idempotencyKey = "fut_tx_2"
        ).getOrThrow()

        val overdueOnlyRes = repo.generateAutoRemindersForAllDebtors(
            scope = "OVERDUE_ONLY",
            intervalDays = 3,
            channel = "WHATSAPP",
            nowMillis = now
        )
        assertEquals(1, overdueOnlyRes.createdCount)
        assertEquals(1, overdueOnlyRes.totalEligibleCustomers)

        // Running ALL_DEBTORS skips the already-pending overdue customer and creates 1 for عادل القادم
        val allDebtorsRes = repo.generateAutoRemindersForAllDebtors(
            scope = "ALL_DEBTORS",
            intervalDays = 7,
            channel = "SMS",
            nowMillis = now
        )
        assertEquals(1, allDebtorsRes.createdCount)
        assertEquals(1, allDebtorsRes.skippedExistingCount)
        assertEquals(2, allDebtorsRes.totalEligibleCustomers)

        val addedYemenCount = repo.importAllYemenFinanceProviders()
        assertTrue(addedYemenCount > 20)
        // Re-importing adds 0 duplicates
        assertEquals(0, repo.importAllYemenFinanceProviders())
    }

    @Test
    fun iconChangerScreen_updatesPreviewMaskVariantAndSettings() {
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

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                IconChangerScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("icon_mask_CIRCLE").performClick()
        composeTestRule.onNodeWithTag("icon_changer_list")
            .performScrollToNode(hasTestTag("icon_variant_card_CRIMSON"))
        composeTestRule.onNodeWithTag("icon_variant_card_CRIMSON").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("icon_changer_list")
            .performScrollToNode(hasTestTag("apply_launcher_icon_button"))
        composeTestRule.onNodeWithTag("apply_launcher_icon_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithTag("icon_changer_feedback").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("icon_changer_feedback")
            .assertIsDisplayed()
            .assertTextContains("الدرع القرمزي السريع", substring = true)

        assertEquals(AppIconVariant.CRIMSON, AppIconManager.getActiveLauncherIcon(app))

        composeTestRule.onNodeWithTag("icon_changer_list")
            .performScrollToNode(hasTestTag("icon_tint_chip_NAVY_GOLD"))
        composeTestRule.onNodeWithTag("icon_tint_chip_NAVY_GOLD").performClick()
        composeTestRule.onNodeWithTag("icon_changer_list")
            .performScrollToNode(hasTestTag("card_style_chip_PILL_SOFT"))
        composeTestRule.onNodeWithTag("card_style_chip_PILL_SOFT").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            viewModel.settings.value.iconTintPreset == "NAVY_GOLD" &&
                viewModel.settings.value.cardCornerStyle == "PILL_SOFT"
        }
    }

    @Test
    fun appearanceSettingsScreen_appliesCustomHexColorPreset() {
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

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                AppearanceSettingsScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("appearance_settings_list")
            .performScrollToNode(hasTestTag("custom_hex_input"))
        composeTestRule.onNodeWithTag("custom_hex_input").performTextReplacement("#0F7B53")
        composeTestRule.onNodeWithTag("apply_custom_hex_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            viewModel.settings.value.colorSchemePreset == "CUSTOM" &&
                viewModel.settings.value.customPrimaryColorHex.equals("#0F7B53", ignoreCase = true)
        }
    }

    @Test
    fun yemenFinanceScreen_parsesSmsConvertsCurrencyAndFiltersProviders() {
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

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                YemenFinanceScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenTransferMatching = {},
                    onOpenTransfersHub = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Test local remittance SMS parser UI
        composeTestRule.onNodeWithTag("yemen_finance_list")
            .performScrollToNode(hasTestTag("yemen_sms_input"))
        composeTestRule.onNodeWithTag("yemen_sms_input")
            .performTextInput("حوالة عبر محفظة جوالي برقم 900112 بمبلغ 30000 ر.ي من عبدالله 771000222")
        composeTestRule.onNodeWithTag("yemen_parse_sms_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithTag("yemen_parsed_preview").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("yemen_finance_list")
            .performScrollToNode(hasTestTag("yemen_parsed_preview"))
        composeTestRule.onNodeWithTag("yemen_parsed_preview").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("900112", substring = true).fetchSemanticsNodes().let {
            assertTrue(it.size >= 2)
        }

        // Filter by E_WALLET category and search for Jawali
        composeTestRule.onNodeWithTag("yemen_finance_list")
            .performScrollToNode(hasTestTag("yemen_cat_E_WALLET"))
        composeTestRule.onNodeWithTag("yemen_cat_E_WALLET").performClick()
        composeTestRule.onNodeWithTag("yemen_finance_list")
            .performScrollToNode(hasTestTag("yemen_provider_card_jawali"))
        composeTestRule.onNodeWithTag("yemen_provider_card_jawali").assertIsDisplayed()
    }

    @Test
    fun remindersScreen_autoRemindAllAndAiComposerWork() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val localSmartDb = Room.inMemoryDatabaseBuilder(app, SmartDebtDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localAppDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smartDb = localSmartDb
        appDb = localAppDb

        val repo = AccountingRepository(localSmartDb)
        runBlocking {
            SmartDebtDatabase.seedReferenceConfiguration(localSmartDb)
            val cid = repo.createCustomer("C-REM1", "عميل التذكير التلقائي", "775551122", "", "", "", 0.0).getOrThrow()
            repo.addFinancialTransaction(
                customerId = cid,
                type = TransactionType.DEBT,
                amount = 8_500.0,
                title = "رصيد مستحق",
                notes = "",
                transactionDate = System.currentTimeMillis() - 86_400_000L,
                dueDate = System.currentTimeMillis() - 3_600_000L,
                idempotencyKey = "auto_rem_tx_1"
            ).getOrThrow()
        }

        val container = AppContainer(app, smartDbOverride = localSmartDb, appDbOverride = localAppDb)
        val viewModel = MainViewModel(container)

        composeTestRule.setContent {
            SmartDebtTheme {
                RemindersScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            viewModel.customers.value.isNotEmpty()
        }

        composeTestRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("auto_remind_all_switch"))
        composeTestRule.onNodeWithTag("auto_remind_all_switch").performClick()
        composeTestRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("generate_auto_reminders_all_btn"))
        composeTestRule.onNodeWithTag("generate_auto_reminders_all_btn")
            .performScrollTo()
            .performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithTag("auto_reminder_batch_feedback").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("auto_reminder_batch_feedback")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("تم إنشاء 1 تذكير تلقائي", substring = true)

        // Open AI Smart Reminder Composer and generate local/cloud message
        composeTestRule.onNodeWithTag("ai_compose_reminder_btn")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_compose_generate_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            ShadowLooper.idleMainLooper()
            composeTestRule.onAllNodesWithTag("ai_compose_result_text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("ai_compose_result_text")
            .assertIsDisplayed()
            .assertTextContains("عميل التذكير التلقائي", substring = true)
    }
}
