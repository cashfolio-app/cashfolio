package de.girocrab.wallet.ui.components

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.core.PeriodCashflow
import de.girocrab.wallet.model.CategorySpending
import de.girocrab.wallet.model.ComparisonMetricSeries
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.daysBetween
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.platform.shortName
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlin.math.pow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

private val shortDayFmt = DatePattern("d MMM")
private val fullDayFmt = DatePattern("d MMM yyyy")

private fun formatChartDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(shortDayFmt) }.getOrDefault(iso.take(10))

private fun formatChartFullDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(fullDayFmt) }.getOrDefault(iso.take(10))

private fun formatMonthKey(key: String, includeYear: Boolean = false): String {
    val m = key.takeLast(2).toIntOrNull() ?: return key
    val mName = runCatching { Month(m).shortName }.getOrDefault(key)
    val yr = key.take(4)
    return if (includeYear && yr.length == 4) "$mName '${yr.takeLast(2)}" else mName
}

/**
 * Fritsch–Carlson monotone cubic Hermite spline.
 * Passes through every exact data point with smooth continuous slopes,
 * stays flat on flat stretches, and never overshoots local peaks or valleys.
 */
/**
 * MPAndroidChart-style HORIZONTAL_BEZIER curve:
 * horizontal tangents at every data point, never overshoots, crisp S-curves on steps.
 */
private fun buildSmoothLinePath(pts: List<Offset>): Path {
    val path = Path()
    val n = pts.size
    if (n == 0) return path
    path.moveTo(pts[0].x, pts[0].y)
    if (n == 1) return path
    for (i in 0 until n - 1) {
        val p0 = pts[i]
        val p1 = pts[i + 1]
        val midX = (p0.x + p1.x) / 2f
        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }
    return path
}

private fun niceAxisBounds(rawMin: Float, rawMax: Float, ticks: Int = 4): Pair<Float, Float> {
    val span = (rawMax - rawMin).coerceAtLeast(100f)
    val rawStep = span / (ticks - 1).coerceAtLeast(1)
    val mag = 10.0.pow(kotlin.math.floor(kotlin.math.log10(rawStep.toDouble()))).toFloat()
    val norm = rawStep / mag
    val niceNorm = when {
        norm <= 1f -> 1f
        norm <= 2f -> 2f
        norm <= 2.5f -> 2.5f
        norm <= 5f -> 5f
        else -> 10f
    }
    val step = niceNorm * mag
    val niceMin = kotlin.math.floor(rawMin / step) * step
    val niceMax = kotlin.math.ceil(rawMax / step) * step
    return niceMin to niceMax.coerceAtLeast(niceMin + step)
}

@Composable
fun BalanceTrendChart(
    points: List<DailyBalance>,
    privacyMode: Boolean,
    modifier: Modifier = Modifier,
    currency: String = "EUR",
    lineColor: Color = WalletTransferBlue,
    chartHeight: Dp = 152.dp,
) {
    if (points.size < 2) {
        Box(modifier = modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            Text(
                text = tr("Not enough balance history yet", "Noch nicht genug Daten für einen Verlauf"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val sorted = remember(points) { points.sortedBy { it.date } }
    val values = remember(sorted) { sorted.map { it.balanceCents.toFloat() } }
    val xFractions = remember(sorted) {
        val days = sorted.map { runCatching { LocalDate.parse(it.date.take(10)).toEpochDays() }.getOrNull() }
        val minDay = days.firstOrNull()
        val maxDay = days.lastOrNull()
        if (days.all { it != null } && minDay != null && maxDay != null && maxDay > minDay) {
            val daySpan = (maxDay - minDay).toFloat()
            days.map { ((it!! - minDay) / daySpan).coerceIn(0f, 1f) }
        } else {
            val denom = (sorted.size - 1).coerceAtLeast(1).toFloat()
            sorted.indices.map { it / denom }
        }
    }
    val (minVal, maxVal) = niceAxisBounds(values.min(), values.max(), ticks = 4)
    val span = (maxVal - minVal).coerceAtLeast(100f)
    val yTicks = List(4) { i -> maxVal - (span * i / 3f) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    var selectedIdx by remember(sorted) { mutableStateOf<Int?>(null) }

    fun nearestIndexForX(x: Float, width: Float): Int {
        if (width <= 0f) return 0
        val frac = (x / width).coerceIn(0f, 1f)
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in xFractions.indices) {
            val dist = kotlin.math.abs(xFractions[i] - frac)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
        return bestIdx
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            // Left Y-Axis Labels aligned 1:1 with the 4 horizontal gridlines
            Column(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                yTicks.forEach { tick ->
                    Text(
                        text = formatCompactAmount(tick.toLong(), privacyMode),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            // Plot Canvas (top/bottom inset matches half of 11.sp label height = 6.dp)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(sorted) {
                            detectTapGestures { offset ->
                                val idx = nearestIndexForX(offset.x, size.width.toFloat())
                                selectedIdx = if (selectedIdx == idx) null else idx
                            }
                        }
                        .pointerInput(sorted) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    selectedIdx = nearestIndexForX(offset.x, size.width.toFloat())
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    selectedIdx = nearestIndexForX(change.position.x, size.width.toFloat())
                                },
                                onDragEnd = { selectedIdx = null },
                                onDragCancel = { selectedIdx = null },
                            )
                        },
                ) {
                    val padTop = 6.dp.toPx()
                    val padBottom = 6.dp.toPx()
                    val plotH = size.height - padTop - padBottom
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    for (i in 0..3) {
                        val y = padTop + plotH * (i / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i < 3) dash else null,
                        )
                    }

                    val pts = values.mapIndexed { idx, v ->
                        val x = xFractions[idx] * size.width
                        val normalized = ((v - minVal) / span).coerceIn(0f, 1f)
                        val y = padTop + plotH * (1f - normalized)
                        Offset(x, y)
                    }
                    val linePath = buildSmoothLinePath(pts)
                    val fillPath = buildSmoothLinePath(pts).apply {
                        lineTo(pts.last().x, size.height - padBottom)
                        lineTo(pts.first().x, size.height - padBottom)
                        close()
                    }
                    val lastPt = pts.last()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.0f)),
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )

                    selectedIdx?.let { idx ->
                        val pt = pts[idx]
                        drawLine(
                            color = lineColor.copy(alpha = 0.55f),
                            start = Offset(pt.x, padTop),
                            end = Offset(pt.x, size.height - padBottom),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                        )
                        drawCircle(color = lineColor.copy(alpha = 0.22f), radius = 8.dp.toPx(), center = pt)
                        drawCircle(color = surfaceColor, radius = 4.8.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 3.4.dp.toPx(), center = pt)
                    }
                }
                selectedIdx?.let { idx ->
                    ChartBubble(anchor = xFractions[idx]) {
                        BubbleTitle(formatChartFullDate(sorted[idx].date))
                        BubbleValue(formatMoney(sorted[idx].balanceCents, currency, privacyMode))
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        // X-Axis Labels aligned under plot area
        val spansYears = sorted.first().date.take(4) != sorted.last().date.take(4)
        val xFmt = if (spansYears) DatePattern("d MMM yy") else shortDayFmt
        fun fmtX(iso: String): String = runCatching { LocalDate.parse(iso.take(10)).format(xFmt) }.getOrDefault(iso.take(10))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val midPoint = sorted[sorted.size / 2]
            Text(
                text = fmtX(sorted.first().date),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = fmtX(midPoint.date),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = fmtX(sorted.last().date),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

val ComparisonNow = Color(0xFF00A36F)
val ComparisonBefore = Color(0xFF7E57C2)
val ComparisonYearAgo = Color(0xFFF2A33A)

@Composable
fun PeriodComparisonChart(
    series: ComparisonMetricSeries,
    privacyMode: Boolean,
    modifier: Modifier = Modifier,
    currency: String = "EUR",
    startDateIso: String = "",
    midDateIso: String = "",
    endDateIso: String = "",
    chartHeight: Dp = 152.dp,
) {
    val cur = series.currentCumulative
    val prev = series.previousCumulative
    val ly = series.lastYearCumulative
    val allVals = (cur + prev + ly)
    if (allVals.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
            Text(
                text = tr("Not enough data to compare periods", "Noch nicht genug Daten für einen Vergleich"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val rawMin = minOf(allVals.minOrNull() ?: 0L, 0L).toFloat()
    val rawMax = maxOf(allVals.maxOrNull() ?: 0L, 100L).toFloat()
    val (minVal, maxVal) = niceAxisBounds(rawMin, rawMax, ticks = 4)
    val span = (maxVal - minVal).coerceAtLeast(100f)
    val yTicks = List(4) { i -> maxVal - (span * i / 3f) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val maxPoints = maxOf(cur.size, prev.size, ly.size).coerceAtLeast(2)
    var selectedFrac by remember(series) { mutableStateOf<Float?>(null) }

    fun indexForFrac(list: List<Long>, frac: Float): Int =
        ((list.size - 1).coerceAtLeast(0) * frac).let { kotlin.math.round(it).toInt() }.coerceIn(0, (list.size - 1).coerceAtLeast(0))

    fun interpolatedDateLabel(frac: Float): String {
        val s = runCatching { LocalDate.parse(startDateIso.take(10)) }.getOrNull()
        val e = runCatching { LocalDate.parse(endDateIso.take(10)) }.getOrNull()
        if (s != null && e != null) {
            val days = daysBetween(s, e)
            val d = s.plusDays(kotlin.math.round(days * frac).toLong())
            return d.format(shortDayFmt)
        }
        return tr("Day ${(kotlin.math.round(frac * (maxPoints - 1)).toInt() + 1)}", "Tag ${(kotlin.math.round(frac * (maxPoints - 1)).toInt() + 1)}")
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            Column(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                yTicks.forEach { tick ->
                    Text(
                        text = formatCompactAmount(tick.toLong(), privacyMode),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(series) {
                            detectTapGestures { offset ->
                                val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                selectedFrac = if (selectedFrac != null && kotlin.math.abs(selectedFrac!! - f) < 0.05f) null else f
                            }
                        }
                        .pointerInput(series) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    selectedFrac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    selectedFrac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                },
                                onDragEnd = { selectedFrac = null },
                                onDragCancel = { selectedFrac = null },
                            )
                        },
                ) {
                    val padTop = 6.dp.toPx()
                    val padBottom = 6.dp.toPx()
                    val plotH = size.height - padTop - padBottom
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    for (i in 0..3) {
                        val y = padTop + plotH * (i / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i < 3) dash else null,
                        )
                    }

                    // Draw crisp zero baseline when negative values exist
                    if (minVal < 0f && maxVal > 0f) {
                        val zeroY = padTop + plotH * (1f - ((0f - minVal) / span))
                        drawLine(
                            color = gridColor.copy(alpha = 0.9f),
                            start = Offset(0f, zeroY),
                            end = Offset(size.width, zeroY),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                    }

                    fun toOffsets(points: List<Long>): List<Offset> {
                        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                        return points.mapIndexed { idx, v ->
                            val x = idx * stepX
                            val y = padTop + plotH * (1f - ((v.toFloat() - minVal) / span).coerceIn(0f, 1f))
                            Offset(x, y)
                        }
                    }

                    val lyPts = if (ly.size >= 2 && ly.any { it != 0L }) toOffsets(ly) else emptyList()
                    val prevPts = if (prev.size >= 2 && prev.any { it != 0L }) toOffsets(prev) else emptyList()
                    val curPts = if (cur.size >= 2) toOffsets(cur) else emptyList()

                    // Yellow: same period last year
                    if (lyPts.isNotEmpty()) {
                        drawPath(
                            path = buildSmoothLinePath(lyPts),
                            color = ComparisonYearAgo,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    // Rose: previous period
                    if (prevPts.isNotEmpty()) {
                        drawPath(
                            path = buildSmoothLinePath(prevPts),
                            color = ComparisonBefore,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    // Blue: current period (on top, with a light area fill)
                    if (curPts.isNotEmpty()) {
                        val curPath = buildSmoothLinePath(curPts)
                        val curFill = buildSmoothLinePath(curPts).apply {
                            lineTo(curPts.last().x, size.height - padBottom)
                            lineTo(curPts.first().x, size.height - padBottom)
                            close()
                        }
                        drawPath(
                            path = curFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(ComparisonNow.copy(alpha = 0.22f), ComparisonNow.copy(alpha = 0.0f)),
                            ),
                        )
                        drawPath(
                            path = curPath,
                            color = ComparisonNow,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    selectedFrac?.let { frac ->
                        val crossX = frac * size.width
                        drawLine(
                            color = gridColor.copy(alpha = 0.9f),
                            start = Offset(crossX, padTop),
                            end = Offset(crossX, size.height - padBottom),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                        )
                        listOf(
                            lyPts to ComparisonYearAgo,
                            prevPts to ComparisonBefore,
                            curPts to ComparisonNow,
                        ).forEach { (pts, color) ->
                            if (pts.isNotEmpty()) {
                                val idx = ((pts.size - 1) * frac).let { kotlin.math.round(it).toInt() }.coerceIn(0, pts.lastIndex)
                                val pt = pts[idx]
                                drawCircle(color = surfaceColor, radius = 4.5.dp.toPx(), center = pt)
                                drawCircle(color = color, radius = 3.2.dp.toPx(), center = pt)
                            }
                        }
                    }
                }
                selectedFrac?.let { frac ->
                    ChartBubble(anchor = frac) {
                        BubbleTitle(interpolatedDateLabel(frac))
                        listOf(cur to ComparisonNow, prev to ComparisonBefore, ly to ComparisonYearAgo).forEach { (points, color) ->
                            if (points.isNotEmpty() && (points === cur || points.any { it != 0L })) {
                                BubbleValue(formatMoney(points[indexForFrac(points, frac)], currency, privacyMode), dot = color)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (startDateIso.isNotBlank()) formatChartDate(startDateIso) else "",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (midDateIso.isNotBlank()) formatChartDate(midDateIso) else "",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (endDateIso.isNotBlank()) formatChartDate(endDateIso) else "",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SpendingDonutChart(
    items: List<CategorySpending>,
    totalCents: Long,
    currency: String,
    privacyMode: Boolean,
    size: Dp = 148.dp,
    strokeWidth: Dp = 22.dp,
    selectedCategoryId: Long? = null,
    centerLabel: String = tr("Total", "Gesamt"),
    onSliceClick: ((CategorySpending) -> Unit)? = null,
    onCenterClick: (() -> Unit)? = null,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    // Group tail beyond 7 slices into "Other" so the ring always sums to 100% (360°)
    val visibleItems = remember(items) {
        if (items.size <= 8) {
            items
        } else {
            val head = items.take(7)
            val tail = items.drop(7)
            val tailAmount = tail.sumOf { it.amountCents }
            val tailShare = tail.sumOf { it.share.toDouble() }.toFloat().coerceAtLeast(0f)
            head + CategorySpending(
                categoryId = Long.MIN_VALUE,
                name = tr("Other (${tail.size})", "Weitere (${tail.size})"),
                colorHex = "#90A4AE",
                symbol = "",
                amountCents = tailAmount,
                share = tailShare,
            )
        }
    }
    val selectedSlice = selectedCategoryId?.let { id -> visibleItems.firstOrNull { it.categoryId == id } }
    val displayLabel = selectedSlice?.name ?: centerLabel
    val displayAmount = selectedSlice?.amountCents ?: totalCents

    Box(
        modifier = Modifier
            .size(size)
            .then(
                if ((onSliceClick != null || onCenterClick != null) && visibleItems.isNotEmpty()) {
                    Modifier.pointerInput(visibleItems, onCenterClick) {
                        detectTapGestures { tapOffset ->
                            val cx = this.size.width / 2f
                            val cy = this.size.height / 2f
                            val dx = tapOffset.x - cx
                            val dy = tapOffset.y - cy
                            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                            val outerR = minOf(cx, cy)
                            val innerR = (outerR - strokeWidth.toPx() * 1.5f).coerceAtLeast(0f)
                            if (dist < innerR) {
                                onCenterClick?.invoke()
                                return@detectTapGestures
                            }
                            if (dist > outerR || onSliceClick == null) return@detectTapGestures
                            var angle = (kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI).toFloat() + 90f
                            if (angle < 0f) angle += 360f
                            var acc = 0f
                            for (slice in visibleItems) {
                                val sweep = slice.share * 360f
                                if (angle >= acc && angle <= acc + sweep) {
                                    if (slice.categoryId != Long.MIN_VALUE) {
                                        onSliceClick(slice)
                                    }
                                    break
                                }
                                acc += sweep
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            if (visibleItems.isEmpty()) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                var startAngle = -90f
                val gap = if (visibleItems.size > 1) 2.0f else 0f
                visibleItems.forEach { slice ->
                    val sweep = (slice.share * 360f - gap).coerceAtLeast(1.5f)
                    val isSelected = selectedCategoryId != null && slice.categoryId == selectedCategoryId
                    val isDimmed = selectedCategoryId != null && !isSelected
                    val sliceColor = parseHexColor(slice.colorHex).let { c ->
                        if (isDimmed) c.copy(alpha = 0.35f) else c
                    }
                    drawArc(
                        color = sliceColor,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (isSelected) strokePx * 1.15f else strokePx, cap = StrokeCap.Butt),
                    )
                    startAngle += slice.share * 360f
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = strokeWidth + 6.dp),
        ) {
            Text(
                text = displayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
            Text(
                text = formatMoney(displayAmount, currency, privacyMode),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Switches between a few views of the same data.
 */
@Composable
fun WalletSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = WalletEmerald,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(2.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) activeColor else Color.Transparent)
                    .pointerInput(idx) {
                        detectTapGestures { onSelect(idx) }
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Money in and out per month:
 * - `cumulative = false`: diverging bars (green Income UP, red Expenses DOWN) inside subtle column tracks
 *   with a smooth net Cash Flow line overlaid on top.
 * - `cumulative = true`: cumulative smooth net Cash Flow area chart.
 */
@Composable
fun CashFlowTrendChart(
    periods: List<PeriodCashflow>,
    cumulative: Boolean,
    privacyMode: Boolean,
    currency: String = "EUR",
    modifier: Modifier = Modifier,
    chartHeight: Dp = 172.dp,
) {
    if (periods.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            Text(tr("No cash flow data yet", "Noch keine Einnahmen oder Ausgaben"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val lineColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surface
    val spansYears = periods.first().key.take(4) != periods.last().key.take(4)
    var selectedIdx by remember(periods, cumulative) { mutableStateOf<Int?>(null) }

    val cumulativeNet = remember(periods) {
        var acc = 0L
        periods.map { p ->
            acc += (p.incomeCents - p.expenseCents)
            acc
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(periods, cumulative) {
                        detectTapGestures { offset ->
                            val colW = size.width.toFloat() / periods.size.coerceAtLeast(1)
                            val idx = (offset.x / colW).toInt().coerceIn(0, periods.lastIndex)
                            selectedIdx = if (selectedIdx == idx) null else idx
                        }
                    },
            ) {
                val padTop = 8.dp.toPx()
                val padBottom = 8.dp.toPx()
                val plotH = size.height - padTop - padBottom
                val colW = size.width / periods.size.coerceAtLeast(1)
                val gap = 4.dp.toPx()
                val barW = (colW - gap).coerceAtLeast(4.dp.toPx())

                if (!cumulative) {
                    val maxAbs = periods.maxOf { maxOf(it.incomeCents, it.expenseCents, kotlin.math.abs(it.incomeCents - it.expenseCents)) }
                        .coerceAtLeast(100L)
                        .toFloat()
                    val zeroY = padTop + plotH / 2f
                    val halfH = plotH / 2f

                    val netPts = mutableListOf<Offset>()
                    periods.forEachIndexed { idx, p ->
                        val left = idx * colW + gap / 2f
                        val cx = left + barW / 2f
                        val alpha = if (selectedIdx != null && selectedIdx != idx) 0.38f else 1f
                        // Subtle full-height column track
                        drawRect(color = trackColor, topLeft = Offset(left, padTop), size = Size(barW, plotH))
                        // Green Income bar UP from zero
                        val incH = (p.incomeCents / maxAbs) * halfH
                        if (incH > 0f) {
                            drawRect(color = WalletIncomeGreen.copy(alpha = alpha), topLeft = Offset(left, zeroY - incH), size = Size(barW, incH))
                        }
                        // Red Expense bar DOWN from zero
                        val expH = (p.expenseCents / maxAbs) * halfH
                        if (expH > 0f) {
                            drawRect(color = WalletExpenseRed.copy(alpha = alpha), topLeft = Offset(left, zeroY), size = Size(barW, expH))
                        }
                        val net = (p.incomeCents - p.expenseCents).toFloat()
                        val netY = zeroY - (net / maxAbs) * halfH
                        netPts.add(Offset(cx, netY.coerceIn(padTop, size.height - padBottom)))
                    }

                    if (netPts.size >= 2) {
                        drawPath(
                            path = buildSmoothLinePath(netPts),
                            color = lineColor,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    selectedIdx?.let { idx ->
                        val pt = netPts[idx]
                        drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = pt)
                    }
                } else {
                    val rawMin = minOf(cumulativeNet.minOrNull() ?: 0L, 0L).toFloat()
                    val rawMax = maxOf(cumulativeNet.maxOrNull() ?: 0L, 100L).toFloat()
                    val (minVal, maxVal) = niceAxisBounds(rawMin, rawMax, ticks = 4)
                    val span = (maxVal - minVal).coerceAtLeast(100f)
                    val pts = cumulativeNet.mapIndexed { idx, v ->
                        val x = idx * colW + colW / 2f
                        val y = padTop + plotH * (1f - ((v.toFloat() - minVal) / span).coerceIn(0f, 1f))
                        Offset(x, y)
                    }
                    val path = buildSmoothLinePath(pts)
                    val fill = buildSmoothLinePath(pts).apply {
                        lineTo(pts.last().x, size.height - padBottom)
                        lineTo(pts.first().x, size.height - padBottom)
                        close()
                    }
                    drawPath(
                        path = fill,
                        brush = Brush.verticalGradient(listOf(ComparisonNow.copy(alpha = 0.25f), ComparisonNow.copy(alpha = 0f))),
                    )
                    drawPath(
                        path = path,
                        color = ComparisonNow,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    selectedIdx?.let { idx ->
                        val pt = pts[idx]
                        drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = pt)
                        drawCircle(color = ComparisonNow, radius = 3.5.dp.toPx(), center = pt)
                    }
                }
            }
            selectedIdx?.let { idx ->
                val p = periods[idx]
                val net = if (cumulative) cumulativeNet[idx] else (p.incomeCents - p.expenseCents)
                ChartBubble(anchor = (idx + 0.5f) / periods.size, columnShare = 1f / periods.size) {
                    BubbleTitle(formatMonthKey(p.key, includeYear = true))
                    if (!cumulative) {
                        BubbleValue("+${formatMoney(p.incomeCents, currency, privacyMode)}", color = WalletIncomeGreen)
                        BubbleValue(formatMoney(-p.expenseCents, currency, privacyMode), color = WalletExpenseRed)
                    }
                    BubbleValue("${if (cumulative) tr("Total", "Gesamt") else "Net"} ${formatMoney(net, currency, privacyMode, showPlus = true)}")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val mid = periods[periods.size / 2]
            Text(formatMonthKey(periods.first().key, includeYear = true), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (periods.size >= 3) {
                Text(formatMonthKey(mid.key, includeYear = spansYears), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(formatMonthKey(periods.last().key, includeYear = true), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Compact column-track bar chart (used for Spending TREND and Planned Payments Timeline).
 */
@Composable
fun ColumnTrackBarChart(
    bars: List<Pair<String, Long>>, // (label, cents)
    barColor: Color,
    privacyMode: Boolean,
    currency: String = "EUR",
    modifier: Modifier = Modifier,
    chartHeight: Dp = 76.dp,
) {
    if (bars.isEmpty()) return
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val maxVal = bars.maxOf { it.second }.coerceAtLeast(100L).toFloat()
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            val colW = size.width.toFloat() / bars.size.coerceAtLeast(1)
                            val idx = (offset.x / colW).toInt().coerceIn(0, bars.lastIndex)
                            selectedIdx = if (selectedIdx == idx) null else idx
                        }
                    },
            ) {
                val colW = size.width / bars.size.coerceAtLeast(1)
                val gap = 4.dp.toPx()
                val barW = (colW - gap).coerceAtLeast(3.dp.toPx())
                bars.forEachIndexed { idx, (_, cents) ->
                    val left = idx * colW + gap / 2f
                    val alpha = if (selectedIdx != null && selectedIdx != idx) 0.35f else 1f
                    drawRect(color = trackColor, topLeft = Offset(left, 0f), size = Size(barW, size.height))
                    val h = (cents.toFloat() / maxVal) * size.height
                    if (h > 0f) {
                        drawRect(color = barColor.copy(alpha = alpha), topLeft = Offset(left, size.height - h), size = Size(barW, h))
                    }
                }
            }
            selectedIdx?.let { idx ->
                val (label, cents) = bars[idx]
                ChartBubble(anchor = (idx + 0.5f) / bars.size, columnShare = 1f / bars.size) {
                    BubbleTitle(label)
                    BubbleValue(formatMoney(cents, currency, privacyMode))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(bars.first().first, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (bars.size >= 3) {
                Text(bars[bars.size / 2].first, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(bars.last().first, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Subcategories often share their parent's color: gives repeated colors lighter shades so slices stay apart. */
fun List<CategorySpending>.withDistinctColors(): List<CategorySpending> {
    val used = mutableMapOf<String, Int>()
    return map { item ->
        val key = item.colorHex.uppercase()
        val repeat = used.getOrElse(key) { 0 }
        used[key] = repeat + 1
        if (repeat == 0) return@map item
        val shade = lerp(parseHexColor(item.colorHex), Color.White, (repeat * 0.18f).coerceAtMost(0.72f))
        item.copy(colorHex = "#" + (shade.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0'))
    }
}

/**
 * The value at the touched place, floating over the chart so that nothing below moves. It sits beside [anchor]
 * (0 = left edge, 1 = right edge) on the side with more room, so the touched point or column stays visible.
 */
@Composable
private fun ChartBubble(anchor: Float, columnShare: Float = 0f, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            // Not a Surface, which would keep touches from the chart
            Column(
                modifier = Modifier
                    .testTag("chart-bubble")
                    .shadow(4.dp, shape)
                    .background(MaterialTheme.colorScheme.surface, shape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
                content = content,
            )
        },
    ) { measurables, constraints ->
        val bubble = measurables.single().measure(Constraints(maxWidth = constraints.maxWidth))
        val x = anchor * constraints.maxWidth
        val gap = columnShare / 2f * constraints.maxWidth + 10.dp.toPx()
        val left = if (anchor <= 0.5f) x + gap else x - gap - bubble.width
        layout(constraints.maxWidth, constraints.maxHeight) {
            bubble.place(left.toInt().coerceIn(0, (constraints.maxWidth - bubble.width).coerceAtLeast(0)), 0)
        }
    }
}

@Composable
private fun BubbleTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

@Composable
private fun BubbleValue(text: String, color: Color = MaterialTheme.colorScheme.onSurface, dot: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (dot != null) Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}
