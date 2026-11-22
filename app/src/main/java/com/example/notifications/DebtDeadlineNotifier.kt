package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.ReminderWithCustomer
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.ReminderStatus
import com.example.domain.Formatters
import kotlinx.coroutines.flow.first
import java.util.Calendar
import kotlin.math.abs

enum class DeadlineUrgency(val labelAr: String) {
    OVERDUE("متأخر عن السداد"),
    APPROACHING("موعد السداد قريب")
}

data class DebtDeadlineAlert(
    val id: String,
    val customerId: Long?,
    val customerName: String,
    val customerPhone: String,
    val amount: Double,
    val currency: String,
    val dueDateMillis: Long,
    val daysDelta: Long,
    val urgency: DeadlineUrgency,
    val sourceLabel: String
) {
    fun formatStatusText(): String {
        return when {
            daysDelta < 0 -> "متأخر منذ ${abs(daysDelta)} يوم (${Formatters.formatDate(dueDateMillis)})"
            daysDelta == 0L -> "يستحق اليوم (${Formatters.formatDate(dueDateMillis)})"
            daysDelta == 1L -> "يستحق غداً (${Formatters.formatDate(dueDateMillis)})"
            else -> "يستحق خلال $daysDelta أيام (${Formatters.formatDate(dueDateMillis)})"
        }
    }
}

object DebtDeadlineNotifier {
    const val CHANNEL_ID = "debt_deadline_alerts"
    const val SUMMARY_NOTIFICATION_ID = 4100
    private const val DAY_MS = 86_400_000L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تنبيهات مواعيد الديون",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "إشعارات مجدولة لتنبيهك بالديون القريبة من الاستحقاق أو المتأخرة"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun startOfDayMillis(timeMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun evaluateDueAlerts(
        debts: List<Debt>,
        transactions: List<TransactionWithCustomer>,
        reminders: List<ReminderWithCustomer>,
        customers: List<CustomerWithBalance>,
        currency: String,
        nowMillis: Long = System.currentTimeMillis(),
        leadDays: Int = 3
    ): List<DebtDeadlineAlert> {
        val todayStart = startOfDayMillis(nowMillis)
        val horizonEnd = todayStart + (leadDays.coerceAtLeast(0).toLong() + 1L) * DAY_MS - 1L
        val customerById = customers.associateBy { it.customer.id }
        val customerByNormName = customers.associateBy { Formatters.normalizeName(it.customer.fullName) }

        val alerts = mutableListOf<DebtDeadlineAlert>()
        val mirroredTxKeys = mutableSetOf<String>()

        // 1. Evaluate ledger transactions with dueDate for customers who still owe money
        transactions.forEach { item ->
            val tx = item.transaction
            val due = tx.dueDate ?: return@forEach
            if (tx.isReversed || !tx.type.isDebitSide || tx.amount <= 0.01) return@forEach
            val dueDayStart = startOfDayMillis(due)
            mirroredTxKeys.add("${Formatters.normalizeName(item.customerName)}_${tx.amount}_$dueDayStart")

            val cust = customerById[tx.customerId]
            if (cust != null && cust.netBalance <= 0.01) return@forEach
            if (due <= horizonEnd) {
                val delta = (dueDayStart - todayStart) / DAY_MS
                val urgency = if (delta < 0L) DeadlineUrgency.OVERDUE else DeadlineUrgency.APPROACHING
                alerts.add(
                    DebtDeadlineAlert(
                        id = "tx_${tx.id}",
                        customerId = tx.customerId,
                        customerName = item.customerName,
                        customerPhone = cust?.customer?.phoneNumber.orEmpty(),
                        amount = cust?.netBalance?.coerceAtMost(tx.amount) ?: tx.amount,
                        currency = tx.currency.ifBlank { currency },
                        dueDateMillis = due,
                        daysDelta = delta,
                        urgency = urgency,
                        sourceLabel = tx.title
                    )
                )
            }
        }

        // 2. Evaluate standalone Debt entities with a dueDate and non-paid status
        debts.forEach { debt ->
            val due = debt.dueDate ?: return@forEach
            if (debt.status == DebtStatuses.PAID || debt.amount <= 0.01) return@forEach
            val dueDayStart = startOfDayMillis(due)
            val mirrorKey = "${Formatters.normalizeName(debt.customerName)}_${debt.amount}_$dueDayStart"
            if (mirrorKey in mirroredTxKeys) return@forEach

            if (due <= horizonEnd) {
                val delta = (dueDayStart - todayStart) / DAY_MS
                val urgency = if (delta < 0L) DeadlineUrgency.OVERDUE else DeadlineUrgency.APPROACHING
                val matchedCustomer = customerByNormName[Formatters.normalizeName(debt.customerName)]
                alerts.add(
                    DebtDeadlineAlert(
                        id = "debt_${debt.id}",
                        customerId = matchedCustomer?.customer?.id,
                        customerName = debt.customerName,
                        customerPhone = matchedCustomer?.customer?.phoneNumber.orEmpty(),
                        amount = debt.amount,
                        currency = currency,
                        dueDateMillis = due,
                        daysDelta = delta,
                        urgency = urgency,
                        sourceLabel = "سجل دين (${debt.status})"
                    )
                )
            }
        }

        // 3. Evaluate pending scheduled Reminders
        reminders.forEach { item ->
            val rem = item.reminder
            if (rem.status != ReminderStatus.PENDING) return@forEach
            if (rem.dueDate <= horizonEnd) {
                val dueDayStart = startOfDayMillis(rem.dueDate)
                val delta = (dueDayStart - todayStart) / DAY_MS
                val urgency = if (delta < 0L) DeadlineUrgency.OVERDUE else DeadlineUrgency.APPROACHING
                val cust = customerById[rem.customerId]
                alerts.add(
                    DebtDeadlineAlert(
                        id = "rem_${rem.id}",
                        customerId = rem.customerId,
                        customerName = item.customerName,
                        customerPhone = item.customerPhone,
                        amount = cust?.netBalance?.coerceAtLeast(0.0) ?: 0.0,
                        currency = currency,
                        dueDateMillis = rem.dueDate,
                        daysDelta = delta,
                        urgency = urgency,
                        sourceLabel = rem.title
                    )
                )
            }
        }

        return alerts.sortedWith(
            compareBy<DebtDeadlineAlert> { it.urgency != DeadlineUrgency.OVERDUE }
                .thenBy { it.daysDelta }
                .thenByDescending { it.amount }
        )
    }

    fun dispatchDeadlineAlerts(
        context: Context,
        alerts: List<DebtDeadlineAlert>
    ): Int {
        if (alerts.isEmpty() || !hasNotificationPermission(context)) return 0
        ensureChannel(context)

        val notificationManager = NotificationManagerCompat.from(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val overdueCount = alerts.count { it.urgency == DeadlineUrgency.OVERDUE }
        val approachingCount = alerts.count { it.urgency == DeadlineUrgency.APPROACHING }

        val title = when {
            overdueCount > 0 && approachingCount > 0 ->
                "تنبيه ديون: $overdueCount متأخرة و$approachingCount قريبة الاستحقاق"
            overdueCount > 0 ->
                "تنبيه ديون متأخرة ($overdueCount)"
            else ->
                "مواعيد استحقاق قريبة ($approachingCount)"
        }

        val summaryLines = alerts.take(5).joinToString("\n") { alert ->
            val amtText = if (alert.amount > 0.0) " • ${Formatters.formatAmount(alert.amount, alert.currency)}" else ""
            "• ${alert.customerName}$amtText — ${alert.formatStatusText()}"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(alerts.first().let { "${it.customerName}: ${it.formatStatusText()}" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLines))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        notificationManager.notify(SUMMARY_NOTIFICATION_ID, notification)
        return alerts.size
    }

    const val LOGIN_BALANCE_NOTIFICATION_ID = 4150

    fun dispatchLoginBalanceNotification(
        context: Context,
        latestOrDueAmount: Double,
        fullTotalBalance: Double,
        debtorsCount: Int,
        currency: String,
        storeName: String = "مدير الديون الذكي برو SMS"
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            LOGIN_BALANCE_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amountStr = Formatters.formatAmount(latestOrDueAmount, currency)
        val totalStr = Formatters.formatAmount(fullTotalBalance, currency)
        val bodyText = "أهلاً بك في $storeName — المبلغ الحالي: $amountStr • الرصيد الإجمالي الكامل ($debtorsCount عميل): $totalStr"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("رسالة الدخول: المبلغ والرصيد الإجمالي الكامل")
            .setContentText("المبلغ: $amountStr | الرصيد الإجمالي الكامل: $totalStr")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(LOGIN_BALANCE_NOTIFICATION_ID, notification)
        return true
    }

    suspend fun evaluateAndNotifyFromDatabases(
        context: Context,
        smartDb: SmartDebtDatabase = SmartDebtDatabase.getInstance(context.applicationContext),
        appDb: AppDatabase = AppDatabase.getInstance(context.applicationContext),
        leadDays: Int = DebtDeadlineScheduler.getLeadDays(context),
        nowMillis: Long = System.currentTimeMillis()
    ): List<DebtDeadlineAlert> {
        val settings = smartDb.operationsDao().getAppSettingsOnce()
        if (settings?.autoRemindAllEnabled == true) {
            com.example.data.repository.AccountingRepository(smartDb)
                .generateAutoRemindersForAllDebtors(
                    scope = settings.autoRemindScope,
                    intervalDays = settings.autoRemindIntervalDays,
                    channel = settings.autoRemindChannel,
                    nowMillis = nowMillis
                )
        }

        val customers = smartDb.customerDao().getCustomersWithBalanceOnce()
        val transactions = smartDb.accountingDao().observeAllTransactionsWithCustomer().first()
        val reminders = smartDb.operationsDao().observeRemindersWithCustomer().first()
        val currency = settings?.defaultCurrency ?: "ريال"

        val smartDebts = smartDb.debtDao().observeAllDebts().first()
        val appDebts = appDb.debtDao().observeAllDebts().first()
        val combinedDebts = (smartDebts + appDebts).distinctBy {
            "${Formatters.normalizeName(it.customerName)}_${it.amount}_${it.dueDate}_${it.status}"
        }

        val alerts = evaluateDueAlerts(
            debts = combinedDebts,
            transactions = transactions,
            reminders = reminders,
            customers = customers,
            currency = currency,
            nowMillis = nowMillis,
            leadDays = leadDays
        )

        if (DebtDeadlineScheduler.isScheduleEnabled(context)) {
            dispatchDeadlineAlerts(context, alerts)
        }
        return alerts
    }
}
