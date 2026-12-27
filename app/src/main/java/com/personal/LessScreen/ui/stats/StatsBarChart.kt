package com.personal.LessScreen.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.domain.stats.ChartBarPoint
import com.personal.LessScreen.domain.stats.DayDataSource
import com.personal.LessScreen.domain.stats.StatsChartScale
import com.personal.LessScreen.domain.stats.StatsTimeframe
import com.personal.LessScreen.ui.components.ScrollOutStatusPill
import com.personal.LessScreen.ui.theme.tabular
import kotlin.math.abs

@Composable
fun StatsBarChart(
    timeframe: StatsTimeframe,
    bars: List<ChartBarPoint>,
    referenceLineMs: Long,
    referenceLineLabel: String,
    selectedBarIndex: Int?,
    onSelectBar: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val textMeasurer = rememberTextMeasurer()

    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(timeframe) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        )
    }

    val maxBarMs = remember(bars) { bars.maxOfOrNull { it.valueMs } ?: 0L }
    val maxAxisMs = remember(maxBarMs, referenceLineMs, timeframe) {
        StatsChartScale.computeMaxAxisMs(
            maxBarMs = maxBarMs,
            referenceLineMs = referenceLineMs,
            isHourly = timeframe == StatsTimeframe.DAILY,
        )
    }

    val selectedBar = selectedBarIndex?.let { bars.getOrNull(it) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedContent(
            targetState = selectedBar,
            transitionSpec = {
                fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
            },
            label = "chart_inspection_header",
        ) { inspected ->
            ChartInspectionHeader(
                timeframe = timeframe,
                selectedBar = inspected,
                referenceLineLabel = referenceLineLabel,
            )
        }

        if (bars.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        color = colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No usage data to chart yet.",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        val yAxisLabels = remember(maxAxisMs) {
            listOf(
                StatsChartScale.formatDurationMs(maxAxisMs),
                StatsChartScale.formatDurationMs(maxAxisMs / 2L),
                "0m",
            )
        }
        val axisTextStyle: TextStyle = typography.labelSmall.tabular().copy(
            color = colorScheme.onSurfaceVariant,
        )

        val primaryBarColor = colorScheme.primary
        val errorBarColor = colorScheme.error
        val emptyTickColor = colorScheme.outlineVariant
        val gridLineColor = colorScheme.outlineVariant.copy(alpha = 0.6f)
        val referenceColor = colorScheme.tertiary
        val selectionHighlightColor = colorScheme.primary.copy(alpha = 0.14f)
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .pointerInput(timeframe, bars.size) {
                    detectTapGestures { offset ->
                        val leftPadPx = 42.dp.toPx()
                        val rightPadPx = 8.dp.toPx()
                        val chartWidth = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                        if (offset.x < leftPadPx || offset.x > leftPadPx + chartWidth) {
                            onSelectBar(null)
                            return@detectTapGestures
                        }
                        val slotWidth = chartWidth / bars.size.toFloat()
                        val tappedIdx = ((offset.x - leftPadPx) / slotWidth)
                            .toInt()
                            .coerceIn(0, bars.lastIndex)
                        onSelectBar(if (selectedBarIndex == tappedIdx) null else tappedIdx)
                    }
                },
        ) {
            val leftPadPx = 42.dp.toPx()
            val rightPadPx = 8.dp.toPx()
            val topPadPx = 10.dp.toPx()
            val bottomLabelHeightPx = 22.dp.toPx()

            val chartLeft = leftPadPx
            val chartRight = size.width - rightPadPx
            val chartWidth = (chartRight - chartLeft).coerceAtLeast(1f)
            val chartTop = topPadPx
            val chartBottom = (size.height - bottomLabelHeightPx).coerceAtLeast(chartTop + 1f)
            val chartHeight = chartBottom - chartTop

            // Horizontal grid lines + Y-axis labels (top, mid, baseline)
            val gridFractions = floatArrayOf(1f, 0.5f, 0f)
            gridFractions.forEachIndexed { idx, frac ->
                val y = chartBottom - (chartHeight * frac)
                drawLine(
                    color = gridLineColor,
                    start = Offset(chartLeft, y),
                    end = Offset(chartRight, y),
                    strokeWidth = 1.dp.toPx(),
                )
                val measured = textMeasurer.measure(
                    text = yAxisLabels[idx],
                    style = axisTextStyle,
                )
                val labelY = (y - measured.size.height / 2f).coerceIn(0f, chartBottom - measured.size.height / 2f)
                val labelX = (chartLeft - 6.dp.toPx() - measured.size.width).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelX, labelY),
                )
            }

            // Bars
            val count = bars.size
            val slotWidth = chartWidth / count.toFloat()
            val barWidthRatio = when (timeframe) {
                StatsTimeframe.DAILY -> 0.58f
                StatsTimeframe.WEEKLY -> 0.50f
                StatsTimeframe.MONTHLY -> 0.62f
            }
            val barWidth = (slotWidth * barWidthRatio).coerceAtLeast(2.dp.toPx())
            val barCornerRadius = (barWidth * 0.35f).coerceAtMost(8.dp.toPx())
            val animProgress = revealProgress.value

            bars.forEachIndexed { idx, bar ->
                val slotLeft = chartLeft + idx * slotWidth
                val barLeft = slotLeft + (slotWidth - barWidth) / 2f

                if (selectedBarIndex == idx) {
                    drawRoundRect(
                        color = selectionHighlightColor,
                        topLeft = Offset(slotLeft + 1.dp.toPx(), chartTop),
                        size = Size((slotWidth - 2.dp.toPx()).coerceAtLeast(1f), chartHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                }

                val targetFraction = StatsChartScale.computeBarFraction(bar.valueMs, maxAxisMs)
                val animatedFraction = targetFraction * animProgress
                val barHeight = chartHeight * animatedFraction

                if (bar.valueMs > 0L && barHeight > 1.dp.toPx()) {
                    val isOverGoal = bar.metGoal == false && timeframe != StatsTimeframe.DAILY
                    val baseColor = if (isOverGoal) errorBarColor else primaryBarColor
                    val alpha = if (selectedBarIndex == null || selectedBarIndex == idx) 1f else 0.42f
                    drawRoundRect(
                        color = baseColor.copy(alpha = alpha),
                        topLeft = Offset(barLeft, chartBottom - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barCornerRadius, barCornerRadius),
                    )
                } else {
                    val tickHeight = 2.dp.toPx()
                    val alpha = if (selectedBarIndex == null || selectedBarIndex == idx) 0.75f else 0.35f
                    drawRoundRect(
                        color = emptyTickColor.copy(alpha = alpha),
                        topLeft = Offset(barLeft, chartBottom - tickHeight),
                        size = Size(barWidth, tickHeight),
                        cornerRadius = CornerRadius(tickHeight / 2f, tickHeight / 2f),
                    )
                }

                if (bar.showAxisLabel) {
                    val xMeasured = textMeasurer.measure(
                        text = bar.xLabel,
                        style = axisTextStyle,
                    )
                    val centerX = slotLeft + slotWidth / 2f
                    val xPos = (centerX - xMeasured.size.width / 2f)
                        .coerceIn(chartLeft, (size.width - xMeasured.size.width).coerceAtLeast(chartLeft))
                    val yPos = chartBottom + 4.dp.toPx()
                    drawText(
                        textLayoutResult = xMeasured,
                        topLeft = Offset(xPos, yPos),
                    )
                }
            }

            // Dashed daily goal / hourly pace reference line drawn over bars for clear legibility
            val refFraction = StatsChartScale.computeReferenceFraction(referenceLineMs, maxAxisMs)
            if (refFraction > 0f) {
                val refY = chartBottom - (chartHeight * refFraction)
                drawLine(
                    color = referenceColor,
                    start = Offset(chartLeft, refY),
                    end = Offset(chartRight, refY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect,
                )
            }
        }
    }
}

@Composable
private fun ChartInspectionHeader(
    timeframe: StatsTimeframe,
    selectedBar: ChartBarPoint?,
    referenceLineLabel: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectedBar == null) {
            Text(
                text = "Tap any bar to inspect details",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ScrollOutStatusPill(
                text = referenceLineLabel,
                containerColor = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
                tabularNumerals = true,
            )
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = selectedBar.detailTitle,
                    style = typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val valueStr = StatsChartScale.formatDurationMs(selectedBar.valueMs)
                val opensSuffix = if (selectedBar.hasTrackedOpens && selectedBar.opensCount != null) {
                    " • ${selectedBar.opensCount} opens"
                } else {
                    ""
                }
                Text(
                    text = "$valueStr$opensSuffix",
                    style = typography.titleSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                )
            }

            val badgePair = buildInspectionBadge(timeframe, selectedBar)
            val containerColor = when (badgePair.second) {
                BadgeTone.GOOD -> colorScheme.primaryContainer
                BadgeTone.OVER -> colorScheme.errorContainer
                BadgeTone.NEUTRAL -> colorScheme.surfaceVariant
            }
            val contentColor = when (badgePair.second) {
                BadgeTone.GOOD -> colorScheme.onPrimaryContainer
                BadgeTone.OVER -> colorScheme.onErrorContainer
                BadgeTone.NEUTRAL -> colorScheme.onSurfaceVariant
            }
            ScrollOutStatusPill(
                text = badgePair.first,
                containerColor = containerColor,
                contentColor = contentColor,
                tabularNumerals = true,
            )
        }
    }
}

private enum class BadgeTone {
    GOOD,
    OVER,
    NEUTRAL,
}

private fun buildInspectionBadge(
    timeframe: StatsTimeframe,
    bar: ChartBarPoint,
): Pair<String, BadgeTone> {
    if (bar.dataSource == DayDataSource.NO_DATA && bar.valueMs == 0L) {
        return "No usage recorded" to BadgeTone.NEUTRAL
    }
    if (timeframe == StatsTimeframe.DAILY) {
        val refMs = bar.goalReferenceMs ?: return StatsChartScale.formatDurationMs(bar.valueMs) to BadgeTone.NEUTRAL
        return if (bar.valueMs <= refMs) {
            "Within pace" to BadgeTone.GOOD
        } else {
            "Heavy hour" to BadgeTone.OVER
        }
    }
    val goalMs = bar.goalReferenceMs ?: return StatsChartScale.formatDurationMs(bar.valueMs) to BadgeTone.NEUTRAL
    val diffMs = goalMs - bar.valueMs
    return if (diffMs >= 0L) {
        "${StatsChartScale.formatDurationMs(diffMs)} under goal" to BadgeTone.GOOD
    } else {
        "${StatsChartScale.formatDurationMs(abs(diffMs))} over goal" to BadgeTone.OVER
    }
}
