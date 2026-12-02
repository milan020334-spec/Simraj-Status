package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ExtraContribution
import com.example.data.model.MonthlyLedger
import com.example.data.model.SixMonthChartPoint
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.formatShortMonthLabel
import com.example.data.model.shiftMonthKey
import com.example.ui.theme.Amber600
import com.example.ui.theme.Amber700
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Teal700
import kotlin.math.roundToLong

private fun formatYAxisCompact(valAmount: Long): String {
    if (valAmount >= 100000L) return "₹${String.format("%.1f", valAmount / 100000f)}L"
    if (valAmount >= 1000L) return "₹${(valAmount / 1000.0).roundToLong()}k"
    return "₹$valAmount"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SixMonthTrendCard(
    monthKey: String,
    currentMonthRegularCollected: Long,
    currentMonthPaidCount: Int,
    ledgersMap: Map<String, MonthlyLedger>,
    extraContributions: List<ExtraContribution>,
    isLoading: Boolean,
) {
    val sixMonthKeys = remember(monthKey) {
        (-5..0).map { shiftMonthKey(monthKey, it) }
    }

    val extraByMonth = remember(extraContributions) {
        val map = mutableMapOf<String, Long>()
        for (ex in extraContributions) {
            map[ex.monthKey] = (map[ex.monthKey] ?: 0L) + ex.amount
        }
        map
    }

    val chartData = remember(
        sixMonthKeys,
        monthKey,
        ledgersMap,
        currentMonthRegularCollected,
        currentMonthPaidCount,
        extraByMonth,
    ) {
        sixMonthKeys.map { mk ->
            val isSelected = mk == monthKey
            val ledger = ledgersMap[mk]
            val regular = if (isSelected) currentMonthRegularCollected else (ledger?.totalCollected ?: 0L)
            val paidCount = if (isSelected) currentMonthPaidCount else (ledger?.paidCount ?: 0)
            val extra = extraByMonth[mk] ?: 0L
            SixMonthChartPoint(
                monthKey = mk,
                shortLabel = formatShortMonthLabel(mk),
                fullLabel = formatMonthLabel(mk),
                regular = regular,
                extra = extra,
                total = regular + extra,
                paidCount = paidCount,
            )
        }
    }

    val sixMonthTotal = remember(chartData) { chartData.sumOf { it.total } }
    val activeMonths = remember(chartData) { chartData.count { it.total > 0L }.coerceAtLeast(1) }
    val avgPerActiveMonth = remember(sixMonthTotal, activeMonths) {
        (sixMonthTotal.toDouble() / activeMonths).roundToLong()
    }

    var selectedIdx by remember(monthKey) { mutableIntStateOf(5) }
    val selectedPoint = chartData.getOrNull(selectedIdx) ?: chartData.last()

    val maxTotal = remember(chartData) {
        chartData.maxOfOrNull { it.total }?.coerceAtLeast(1000L) ?: 1000L
    }

    val outlineColor = MaterialTheme.colorScheme.outline
    val highlightColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("six_month_trend_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                contentDescription = "૬ મહિનાની આવકનો ટ્રેન્ડ",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "છેલ્લા ૬ મહિનાની આવકનો ટ્રેન્ડ",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${chartData.first().fullLabel} થી ${chartData.last().fullLabel} સુધીનું કુલ કલેક્શન",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (isLoading) {
                    Text(
                        text = "લોડ...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryBadge(
                    label = "૬ મહિનાનો કુલ જમા",
                    value = formatINR(sixMonthTotal),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                SummaryBadge(
                    label = "માસિક સરેરાશ",
                    value = formatINR(avgPerActiveMonth),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Custom Canvas Stacked Bar Chart
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(
                        modifier = Modifier
                            .height(160.dp)
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = formatYAxisCompact(maxTotal),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatYAxisCompact(maxTotal / 2),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "₹0",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(160.dp)
                            .pointerInput(chartData) {
                                detectTapGestures { offset ->
                                    val count = chartData.size
                                    if (count > 0 && size.width > 0) {
                                        val slotW = size.width.toFloat() / count
                                        val tapped = (offset.x / slotW).toInt().coerceIn(0, count - 1)
                                        selectedIdx = tapped
                                    }
                                }
                            },
                    ) {
                        val w = size.width
                        val h = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        listOf(0f, h * 0.5f, h - 1f).forEach { y ->
                            drawLine(
                                color = outlineColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (y < h - 2f) dash else null,
                            )
                        }

                        val slotW = w / chartData.size.coerceAtLeast(1)
                        val barW = (slotW * 0.54f).coerceAtMost(36.dp.toPx())

                        chartData.forEachIndexed { idx, pt ->
                            val centerX = slotW * idx + slotW / 2f
                            val barLeft = centerX - barW / 2f

                            if (idx == selectedIdx) {
                                drawRoundRect(
                                    color = highlightColor,
                                    topLeft = Offset(slotW * idx + 2.dp.toPx(), 0f),
                                    size = Size(slotW - 4.dp.toPx(), h),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                )
                            }

                            val regHeight = (pt.regular.toFloat() / maxTotal.toFloat()) * (h - 6.dp.toPx())
                            val extHeight = (pt.extra.toFloat() / maxTotal.toFloat()) * (h - 6.dp.toPx())

                            if (regHeight > 0f) {
                                drawRoundRect(
                                    color = Teal700,
                                    topLeft = Offset(barLeft, h - regHeight),
                                    size = Size(barW, regHeight),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                )
                            }
                            if (extHeight > 0f) {
                                drawRoundRect(
                                    color = Amber600,
                                    topLeft = Offset(barLeft, h - regHeight - extHeight),
                                    size = Size(barW, extHeight),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                )
                            }
                        }
                    }
                }

                // Month x-axis labels (tappable)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp),
                ) {
                    chartData.forEachIndexed { idx, pt ->
                        val isSel = idx == selectedIdx
                        Text(
                            text = pt.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .pointerInput(idx) {
                                    detectTapGestures { selectedIdx = idx }
                                },
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }

            // Legend
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(color = Teal700, label = "માસિક ફાળો")
                LegendDot(color = Amber600, label = "વધારાનો / ઉત્સવ ફાળો")
            }

            // Selected Month Breakdown Card (equivalent to tooltip)
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = selectedPoint.fullLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "ભરાયેલા મકાન: ${selectedPoint.paidCount} / 30",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("માસિક ફાળો:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = formatINR(selectedPoint.regular),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = Teal700,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("વધારાનો / ઉત્સવ:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = formatINR(selectedPoint.extra),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = Amber700,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("કુલ જમા:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = formatINR(selectedPoint.total),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBadge(
    label: String,
    value: String,
    valueColor: Color,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = valueColor,
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
