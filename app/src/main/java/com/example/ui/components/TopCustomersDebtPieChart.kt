package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.CustomerWithBalance
import com.example.domain.Formatters
import com.example.ui.theme.DebtRed
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.OfficialNavy
import com.example.ui.theme.OfficialSecondaryText
import com.example.ui.theme.OfficialTurquoise
import com.example.ui.theme.RoyalGoldSecondary
import com.example.ui.theme.VioletProSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.viewmodel.CustomerDebtSummary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class DebtPieArcDatum(
    val key: String,
    val customerId: Long?,
    val label: String,
    val value: Double,
    val percentage: Float,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
    val midAngleRad: Double,
    val color: Color,
    val isOthersBucket: Boolean = false
)

private val DebtPiePalette = listOf(
    DebtRed,
    OfficialBlue,
    WarningOrange,
    VioletProSecondary,
    EmeraldSecondary,
    OfficialTurquoise,
    RoyalGoldSecondary
)

/**
 * Pure D3.pie() / Recharts Pie angular layout helper:
 * - Aggregates outstanding balances from Room customers + DebtViewModel summaries
 * - Sorts descending and preserves Top [topCount] customers + an optional "آخرون" remainder slice
 * - Computes startAngle, sweepAngle (with padAngle gap), percentage, and centroid midAngleRad
 */
fun computeTopCustomersDebtPieArcs(
    customers: List<CustomerWithBalance>,
    customerSummaries: List<CustomerDebtSummary>,
    topCount: Int = 5,
    startAngleOffsetDeg: Float = -90f,
    padAngleDeg: Float = 2.2f
): List<DebtPieArcDatum> {
    val safeTop = topCount.coerceIn(1, 7)
    val summaryByNorm = customerSummaries.associateBy { Formatters.normalizeName(it.customerName) }
    val seenNorm = mutableSetOf<String>()

    data class RawDebtor(
        val key: String,
        val customerId: Long?,
        val label: String,
        val amount: Double
    )

    val combined = mutableListOf<RawDebtor>()

    customers.forEach { cwb ->
        val norm = Formatters.normalizeName(cwb.customer.fullName)
        if (norm.isNotBlank()) seenNorm.add(norm)
        val summary = summaryByNorm[norm]
        val due = if (cwb.netBalance > 0.01) {
            cwb.netBalance
        } else {
            summary?.remainingDebt ?: 0.0
        }
        if (due > 0.01) {
            combined += RawDebtor(
                key = "cust_${cwb.customer.id}",
                customerId = cwb.customer.id,
                label = cwb.customer.fullName,
                amount = due
            )
        }
    }

    customerSummaries.forEachIndexed { idx, summary ->
        val norm = Formatters.normalizeName(summary.customerName)
        if (norm !in seenNorm && summary.remainingDebt > 0.01) {
            combined += RawDebtor(
                key = "sum_${idx}_${norm}",
                customerId = null,
                label = summary.customerName,
                amount = summary.remainingDebt
            )
        }
    }

    if (combined.isEmpty()) return emptyList()

    val sorted = combined.sortedByDescending { it.amount }
    val topList = sorted.take(safeTop)
    val tail = sorted.drop(safeTop)

    val slices = topList.toMutableList()
    if (tail.isNotEmpty()) {
        val othersSum = tail.sumOf { it.amount }
        if (othersSum > 0.01) {
            slices += RawDebtor(
                key = "others_bucket",
                customerId = null,
                label = "آخرون (${tail.size})",
                amount = othersSum
            )
        }
    }

    val total = slices.sumOf { it.amount }
    if (total <= 0.01) return emptyList()

    val effectivePad = if (slices.size > 1) padAngleDeg.coerceIn(0f, 6f) else 0f
    val totalSweepBudget = (360f - effectivePad * slices.size).coerceAtLeast(180f)

    var cursorAngle = startAngleOffsetDeg
    return slices.mapIndexed { idx, item ->
        val share = (item.amount / total).toFloat().coerceIn(0f, 1f)
        val rawSweep = share * totalSweepBudget
        val sweep = max(rawSweep, 2f)
        val midAngleDeg = cursorAngle + sweep / 2f
        val color = if (item.key == "others_bucket") {
            OfficialSecondaryText
        } else {
            DebtPiePalette[idx % DebtPiePalette.size]
        }
        val datum = DebtPieArcDatum(
            key = item.key,
            customerId = item.customerId,
            label = item.label,
            value = item.amount,
            percentage = share * 100f,
            startAngleDeg = cursorAngle,
            sweepAngleDeg = sweep,
            midAngleRad = Math.toRadians(midAngleDeg.toDouble()),
            color = color,
            isOthersBucket = item.key == "others_bucket"
        )
        cursorAngle += sweep + effectivePad
        datum
    }
}

@Composable
fun TopCustomersDebtPieChartCard(
    customers: List<CustomerWithBalance>,
    customerSummaries: List<CustomerDebtSummary>,
    currency: String,
    onOpenCustomerDetails: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val arcs = remember(customers, customerSummaries) {
        computeTopCustomersDebtPieArcs(
            customers = customers,
            customerSummaries = customerSummaries,
            topCount = 5
        )
    }
    val totalPortfolio = remember(arcs) { arcs.sumOf { it.value } }
    var selectedSliceIndex by remember(arcs) { mutableIntStateOf(if (arcs.isNotEmpty()) 0 else -1) }

    val entryProgress = remember { Animatable(0f) }
    LaunchedEffect(arcs.size, totalPortfolio) {
        entryProgress.snapTo(0f)
        entryProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val focusedArc = arcs.getOrNull(selectedSliceIndex) ?: arcs.firstOrNull()

    SectionCard(modifier = modifier.testTag("dashboard_debt_pie_chart_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.PieChart,
                    contentDescription = "توزيع الديون",
                    tint = OfficialBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "توزيع الديون على كبار العملاء",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (arcs.isNotEmpty()) {
                            "أكبر ${arcs.count { !it.isOthersBucket }} عملاء مدينين من إجمالي المحفظة"
                        } else {
                            "رسم بياني دائري لنسبة مديونية كل عميل"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (focusedArc != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = focusedArc.color.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${focusedArc.percentage.roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = focusedArc.color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (arcs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp)
                    .testTag("debt_pie_empty_state"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "لا توجد ديون قائمة لعرض توزيعها",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "أضف عميلاً برصيد مدين أو سجل ديناً جديداً ليظهر الرسم الدائري تلقائياً.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val animFraction = entryProgress.value.coerceIn(0f, 1f)
            val ringTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 520.dp
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DebtPieDonutCanvasBox(
                            arcs = arcs,
                            selectedIndex = selectedSliceIndex,
                            focusedArc = focusedArc,
                            totalPortfolio = totalPortfolio,
                            currency = currency,
                            animFraction = animFraction,
                            trackColor = ringTrackColor,
                            onSelectIndex = { idx -> selectedSliceIndex = idx },
                            modifier = Modifier.size(196.dp)
                        )
                        DebtPieLegendColumn(
                            arcs = arcs,
                            selectedIndex = selectedSliceIndex,
                            currency = currency,
                            onSelectIndex = { idx -> selectedSliceIndex = idx },
                            onOpenCustomerDetails = onOpenCustomerDetails,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        DebtPieDonutCanvasBox(
                            arcs = arcs,
                            selectedIndex = selectedSliceIndex,
                            focusedArc = focusedArc,
                            totalPortfolio = totalPortfolio,
                            currency = currency,
                            animFraction = animFraction,
                            trackColor = ringTrackColor,
                            onSelectIndex = { idx -> selectedSliceIndex = idx },
                            modifier = Modifier.size(190.dp)
                        )
                        DebtPieLegendColumn(
                            arcs = arcs,
                            selectedIndex = selectedSliceIndex,
                            currency = currency,
                            onSelectIndex = { idx -> selectedSliceIndex = idx },
                            onOpenCustomerDetails = onOpenCustomerDetails,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtPieDonutCanvasBox(
    arcs: List<DebtPieArcDatum>,
    selectedIndex: Int,
    focusedArc: DebtPieArcDatum?,
    totalPortfolio: Double,
    currency: String,
    animFraction: Float,
    trackColor: Color,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_debt_pie_canvas")
                .pointerInput(arcs) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        val minR = min(size.width, size.height) * 0.22f
                        val maxR = min(size.width, size.height) * 0.50f
                        if (dist in minR..maxR) {
                            // Convert angle to match Android Arc degrees starting at -90 (top clockwise)
                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            while (deg < -90f) deg += 360f
                            val hitIdx = arcs.indexOfFirst { arc ->
                                val end = arc.startAngleDeg + arc.sweepAngleDeg
                                deg >= arc.startAngleDeg && deg <= end
                            }
                            if (hitIdx >= 0) {
                                onSelectIndex(hitIdx)
                            }
                        }
                    }
                }
        ) {
            val minSide = min(size.width, size.height)
            val strokePx = minSide * 0.21f
            val activeStrokePx = minSide * 0.245f
            val baseDiameter = minSide - activeStrokePx * 1.4f
            val baseTopLeft = Offset(
                (size.width - baseDiameter) / 2f,
                (size.height - baseDiameter) / 2f
            )

            // Subtle background ring track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = baseTopLeft,
                size = Size(baseDiameter, baseDiameter),
                style = Stroke(width = strokePx)
            )

            arcs.forEachIndexed { idx, arc ->
                val isSelected = idx == selectedIndex
                val animatedSweep = (arc.sweepAngleDeg * animFraction).coerceAtLeast(0.5f)
                val popDist = if (isSelected) 5.dp.toPx() else 0f
                val dx = (cos(arc.midAngleRad) * popDist).toFloat()
                val dy = (sin(arc.midAngleRad) * popDist).toFloat()

                if (isSelected) {
                    drawArc(
                        color = arc.color.copy(alpha = 0.22f),
                        startAngle = arc.startAngleDeg,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = Offset(baseTopLeft.x + dx, baseTopLeft.y + dy),
                        size = Size(baseDiameter, baseDiameter),
                        style = Stroke(width = activeStrokePx + 6.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }

                drawArc(
                    brush = Brush.radialGradient(
                        colors = listOf(arc.color, arc.color.copy(alpha = 0.82f)),
                        center = Offset(size.width / 2f + dx, size.height / 2f + dy),
                        radius = minSide / 2f
                    ),
                    startAngle = arc.startAngleDeg,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(baseTopLeft.x + dx, baseTopLeft.y + dy),
                    size = Size(baseDiameter, baseDiameter),
                    style = Stroke(
                        width = if (isSelected) activeStrokePx else strokePx,
                        cap = StrokeCap.Butt
                    )
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .testTag("debt_pie_center_summary")
        ) {
            if (focusedArc != null) {
                Text(
                    text = focusedArc.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = Formatters.formatAmount(focusedArc.value, currency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = focusedArc.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${((focusedArc.percentage * 10f).roundToInt() / 10f)}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = OfficialNavy
                )
            } else {
                Text(
                    text = "الإجمالي",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatAmount(totalPortfolio, currency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DebtPieLegendColumn(
    arcs: List<DebtPieArcDatum>,
    selectedIndex: Int,
    currency: String,
    onSelectIndex: (Int) -> Unit,
    onOpenCustomerDetails: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        arcs.forEachIndexed { idx, arc ->
            val isSelected = idx == selectedIndex
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) {
                    arc.color.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onSelectIndex(idx) }
                    .testTag("debt_pie_legend_item_$idx")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(arc.color, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = arc.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = Formatters.formatAmount(arc.value, currency),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = arc.color
                            )
                            Text(
                                text = "${arc.percentage.roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Slim proportional bar matching Recharts/D3 slice ratio
                    val shareRatio = (arc.percentage / 100f).coerceIn(0.03f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(4.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(shareRatio)
                                .height(4.dp)
                                .background(arc.color, RoundedCornerShape(4.dp))
                        )
                    }

                    if (isSelected && arc.customerId != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onOpenCustomerDetails(arc.customerId) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("debt_pie_open_customer_${arc.customerId}")
                            ) {
                                Text("فتح حساب العميل", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
