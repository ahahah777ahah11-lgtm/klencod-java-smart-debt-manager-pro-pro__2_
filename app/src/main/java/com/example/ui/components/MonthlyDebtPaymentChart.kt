package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.Debt
import com.example.data.local.entity.Payment
import com.example.domain.Formatters
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

data class MonthlyDebtPaymentPoint(
    val monthKey: String,
    val monthLabel: String,
    val totalDebts: Double,
    val totalPayments: Double
)

fun computeMonthlyDebtPaymentPoints(
    customerKey: String?,
    customerId: Long? = null,
    debts: List<Debt>,
    payments: List<Payment>,
    transactions: List<TransactionWithCustomer>,
    monthsCount: Int = 6,
    nowMillis: Long = System.currentTimeMillis()
): List<MonthlyDebtPaymentPoint> {
    val safeMonths = monthsCount.coerceIn(1, 12)
    val keyFormatter = SimpleDateFormat("yyyy-MM", Locale.US)
    val labelFormatter = SimpleDateFormat("MMM yy", Locale("ar"))

    val monthBuckets = mutableListOf<Pair<String, String>>()
    val bucketCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, -(safeMonths - 1))
    }
    repeat(safeMonths) {
        val d = Date(bucketCal.timeInMillis)
        monthBuckets += keyFormatter.format(d) to labelFormatter.format(d)
        bucketCal.add(Calendar.MONTH, 1)
    }

    val normFilter = customerKey?.let { Formatters.normalizeName(it) }?.takeIf { it.isNotBlank() }

    val filteredDebts = debts.filter { d ->
        normFilter == null || Formatters.normalizeName(d.customerName) == normFilter
    }
    val filteredPayments = payments.filter { p ->
        (customerId == null && normFilter == null) ||
            (customerId != null && p.customerId == customerId) ||
            (normFilter != null && Formatters.normalizeName(p.customerName) == normFilter)
    }
    val filteredTxs = transactions.filter { item ->
        val t = item.transaction
        !t.isReversed && (
            (customerId == null && normFilter == null) ||
                (customerId != null && t.customerId == customerId) ||
                (normFilter != null && Formatters.normalizeName(item.customerName) == normFilter)
            )
    }

    val debtByMonth = mutableMapOf<String, Double>()
    val payByMonth = mutableMapOf<String, Double>()

    if (filteredDebts.isNotEmpty() || filteredPayments.isNotEmpty()) {
        filteredDebts.forEach { d ->
            val ts = d.dueDate ?: nowMillis
            val mk = keyFormatter.format(Date(ts))
            debtByMonth[mk] = (debtByMonth[mk] ?: 0.0) + d.amount
        }
        filteredPayments.forEach { p ->
            val mk = keyFormatter.format(Date(p.paymentDate))
            payByMonth[mk] = (payByMonth[mk] ?: 0.0) + p.amount
        }
        // Also include ledger transactions if dedicated Debt or Payment records do not exist for that customer
        if (filteredDebts.isEmpty()) {
            filteredTxs.filter { it.transaction.signedImpact > 0 }.forEach { item ->
                val mk = keyFormatter.format(Date(item.transaction.transactionDate))
                debtByMonth[mk] = (debtByMonth[mk] ?: 0.0) + item.transaction.signedImpact
            }
        }
        if (filteredPayments.isEmpty()) {
            filteredTxs.filter { it.transaction.signedImpact < 0 }.forEach { item ->
                val mk = keyFormatter.format(Date(item.transaction.transactionDate))
                payByMonth[mk] = (payByMonth[mk] ?: 0.0) + (-item.transaction.signedImpact)
            }
        }
    } else {
        filteredTxs.forEach { item ->
            val t = item.transaction
            val mk = keyFormatter.format(Date(t.transactionDate))
            if (t.signedImpact >= 0) {
                debtByMonth[mk] = (debtByMonth[mk] ?: 0.0) + t.signedImpact
            } else {
                payByMonth[mk] = (payByMonth[mk] ?: 0.0) + (-t.signedImpact)
            }
        }
    }

    return monthBuckets.map { (mKey, mLabel) ->
        MonthlyDebtPaymentPoint(
            monthKey = mKey,
            monthLabel = mLabel,
            totalDebts = debtByMonth[mKey] ?: 0.0,
            totalPayments = payByMonth[mKey] ?: 0.0
        )
    }
}

@Composable
fun CustomerMonthlyTrendsCard(
    customers: List<CustomerWithBalance>,
    debts: List<Debt>,
    payments: List<Payment>,
    transactions: List<TransactionWithCustomer>,
    currency: String,
    selectedCustomerKey: String?,
    onSelectCustomerKey: (String?) -> Unit,
    showCustomerSelector: Boolean = true,
    modifier: Modifier = Modifier
) {
    val customerChoices = remember(customers, debts, payments) {
        val map = linkedMapOf<String, Pair<String, Long?>>()
        customers.forEach { cwb ->
            val key = Formatters.normalizeName(cwb.customer.fullName)
            if (key.isNotBlank()) map[key] = cwb.customer.fullName to cwb.customer.id
        }
        debts.forEach { d ->
            val key = Formatters.normalizeName(d.customerName)
            if (key.isNotBlank() && !map.containsKey(key)) map[key] = d.customerName to null
        }
        payments.forEach { p ->
            val key = Formatters.normalizeName(p.customerName)
            if (key.isNotBlank() && !map.containsKey(key)) map[key] = p.customerName to p.customerId
        }
        map.entries.map { Triple(it.key, it.value.first, it.value.second) }
    }

    val matchedChoice = remember(customerChoices, selectedCustomerKey) {
        selectedCustomerKey?.let { key ->
            customerChoices.firstOrNull { it.first == Formatters.normalizeName(key) }
        }
    }

    val points = remember(selectedCustomerKey, matchedChoice, debts, payments, transactions) {
        computeMonthlyDebtPaymentPoints(
            customerKey = selectedCustomerKey,
            customerId = matchedChoice?.third,
            debts = debts,
            payments = payments,
            transactions = transactions,
            monthsCount = 6
        )
    }

    var selectedMonthIdx by remember(points) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }
    val focusedPoint = points.getOrNull(selectedMonthIdx) ?: points.lastOrNull()
    val sumDebts = remember(points) { points.sumOf { it.totalDebts } }
    val sumPayments = remember(points) { points.sumOf { it.totalPayments } }

    SectionCard(modifier = modifier.testTag("customer_monthly_trends_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = null,
                    tint = OfficialBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "الاتجاه الشهري للديون والدفعات (6 أشهر)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = matchedChoice?.let { "العميل: ${it.second}" } ?: "جميع العملاء",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendBadge(label = "الديون", color = DebtRed)
                LegendBadge(label = "الدفعات", color = PaidGreen)
            }
        }

        if (showCustomerSelector && customerChoices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCustomerKey == null,
                    onClick = { onSelectCustomerKey(null) },
                    label = { Text("الكل") },
                    modifier = Modifier.testTag("monthly_trend_customer_all")
                )
                customerChoices.forEachIndexed { idx, (normKey, displayName, _) ->
                    FilterChip(
                        selected = selectedCustomerKey != null && Formatters.normalizeName(selectedCustomerKey) == normKey,
                        onClick = { onSelectCustomerKey(normKey) },
                        label = { Text(displayName) },
                        modifier = Modifier.testTag("monthly_trend_customer_$idx")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val maxVal = remember(points) {
            max(1.0, points.maxOfOrNull { max(it.totalDebts, it.totalPayments) } ?: 1.0)
        }
        val gridLineColor = MaterialTheme.colorScheme.outlineVariant

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(165.dp)
                .testTag("customer_monthly_trends_canvas")
        ) {
            val count = points.size.coerceAtLeast(1)
            val topPad = 14.dp.toPx()
            val bottomPad = 12.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
            val slotW = size.width / count
            val barW = (slotW * 0.24f).coerceIn(8f, 26f)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

            // Horizontal gridlines
            for (step in 0..3) {
                val gy = topPad + (usableH * step / 3f)
                drawLine(
                    color = gridLineColor.copy(alpha = 0.55f),
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            val debtCenters = mutableListOf<Offset>()
            val payCenters = mutableListOf<Offset>()

            points.forEachIndexed { idx, pt ->
                val centerX = slotW * idx + slotW / 2f
                val dHeight = ((pt.totalDebts / maxVal) * usableH).toFloat().coerceAtLeast(if (pt.totalDebts > 0) 4f else 0f)
                val pHeight = ((pt.totalPayments / maxVal) * usableH).toFloat().coerceAtLeast(if (pt.totalPayments > 0) 4f else 0f)

                val baseY = topPad + usableH
                val debtLeft = centerX - barW - 2.dp.toPx()
                val payLeft = centerX + 2.dp.toPx()

                if (dHeight > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(DebtRed, DebtRed.copy(alpha = 0.45f)),
                            startY = baseY - dHeight,
                            endY = baseY
                        ),
                        topLeft = Offset(debtLeft, baseY - dHeight),
                        size = Size(barW, dHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (pHeight > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(PaidGreen, PaidGreen.copy(alpha = 0.45f)),
                            startY = baseY - pHeight,
                            endY = baseY
                        ),
                        topLeft = Offset(payLeft, baseY - pHeight),
                        size = Size(barW, pHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }

                debtCenters += Offset(debtLeft + barW / 2f, baseY - dHeight)
                payCenters += Offset(payLeft + barW / 2f, baseY - pHeight)
            }

            // Smooth trend lines overlaid cleanly on top
            fun drawSmoothCurve(pts: List<Offset>, color: Color) {
                if (pts.size < 2) return
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.size - 1) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                pts.forEachIndexed { idx, offset ->
                    val r = if (idx == selectedMonthIdx) 4.5.dp.toPx() else 3.dp.toPx()
                    drawCircle(color = Color.White, radius = r + 1.5.dp.toPx(), center = offset)
                    drawCircle(color = color, radius = r, center = offset)
                }
            }

            drawSmoothCurve(debtCenters, DebtRed)
            drawSmoothCurve(payCenters, PaidGreen)
        }

        // Month selector pills
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            points.forEachIndexed { idx, pt ->
                FilterChip(
                    selected = selectedMonthIdx == idx,
                    onClick = { selectedMonthIdx = idx },
                    label = { Text(pt.monthLabel) },
                    modifier = Modifier.testTag("monthly_trend_month_${pt.monthKey}")
                )
            }
        }

        if (focusedPoint != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = focusedPoint.monthLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ديون: ${Formatters.formatAmount(focusedPoint.totalDebts, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = DebtRed,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "دفعات: ${Formatters.formatAmount(focusedPoint.totalPayments, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = PaidGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "إجمالي 6 أشهر (الديون): ${Formatters.formatAmount(sumDebts, currency)}",
                style = MaterialTheme.typography.labelSmall,
                color = DebtRed,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "المدفوع: ${Formatters.formatAmount(sumPayments, currency)}",
                style = MaterialTheme.typography.labelSmall,
                color = PaidGreen,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LegendBadge(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}
