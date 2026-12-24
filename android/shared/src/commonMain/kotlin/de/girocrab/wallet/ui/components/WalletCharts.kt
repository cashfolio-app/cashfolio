package de.girocrab.wallet.ui.components

import kotlin.math.pow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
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
                text = "Not enough balance history yet",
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
        selectedIdx?.let { idx ->
            val pt = sorted[idx]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(lineColor.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(lineColor),
                    )
                    Text(
                        text = formatChartFullDate(pt.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMoney(pt.balanceCents, currency, privacyMode),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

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
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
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

val ComparisonBlue = Color(0xFF1E88E5)
val ComparisonRose = Color(0xFFE91E63)
val ComparisonYellow = Color(0xFFFFB300)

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
                text = "Not enough data to compare periods",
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
        return "Day ${(kotlin.math.round(frac * (maxPoints - 1)).toInt() + 1)}"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        selectedFrac?.let { frac ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = interpolatedDateLabel(frac),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cur.isNotEmpty()) {
                    val v = cur[indexForFrac(cur, frac)]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(ComparisonBlue))
                        Text(formatMoney(v, currency, privacyMode), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (prev.isNotEmpty() && prev.any { it != 0L }) {
                    val v = prev[indexForFrac(prev, frac)]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(ComparisonRose))
                        Text(formatMoney(v, currency, privacyMode), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                    }
                }
                if (ly.isNotEmpty() && ly.any { it != 0L }) {
                    val v = ly[indexForFrac(ly, frac)]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(ComparisonYellow))
                        Text(formatMoney(v, currency, privacyMode), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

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

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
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
                        color = ComparisonYellow,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                // Rose: previous period
                if (prevPts.isNotEmpty()) {
                    drawPath(
                        path = buildSmoothLinePath(prevPts),
                        color = ComparisonRose,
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
                            colors = listOf(ComparisonBlue.copy(alpha = 0.22f), ComparisonBlue.copy(alpha = 0.0f)),
                        ),
                    )
                    drawPath(
                        path = curPath,
                        color = ComparisonBlue,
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
                        lyPts to ComparisonYellow,
                        prevPts to ComparisonRose,
                        curPts to ComparisonBlue,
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
    centerLabel: String = "Total",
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
                name = "Other (${tail.size})",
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

@Composable
fun MonthlyCashflowBarChart(
    periods: List<PeriodCashflow>,
    privacyMode: Boolean,
    modifier: Modifier = Modifier,
    currency: String = "EUR",
    chartHeight: Dp = 152.dp,
) {
    if (periods.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "No cash flow data yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val rawMax = periods.maxOf { maxOf(it.incomeCents, it.expenseCents) }.coerceAtLeast(100L).toFloat()
    val (_, maxVal) = niceAxisBounds(0f, rawMax, ticks = 4)
    val yTicks = List(4) { i -> maxVal * (3 - i) / 3f }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val spansYears = periods.first().key.take(4) != periods.last().key.take(4)
    var selectedIdx by remember(periods) { mutableStateOf<Int?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        selectedIdx?.let { idx ->
            val p = periods[idx]
            val net = p.incomeCents - p.expenseCents
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatMonthKey(p.key, includeYear = true),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "+${formatMoney(p.incomeCents, currency, privacyMode)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = WalletIncomeGreen,
                )
                Text(
                    text = formatMoney(-p.expenseCents, currency, privacyMode),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = WalletExpenseRed,
                )
                Text(
                    text = "Net ${formatMoney(net, currency, privacyMode, showPlus = true)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (net >= 0) WalletIncomeGreen else WalletExpenseRed,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            // Left Y-axis labels aligned 1:1 with horizontal gridlines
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
                        text = if (tick <= 0f) "0" else formatCompactAmount(tick.toLong(), privacyMode),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(periods) {
                        detectTapGestures { offset ->
                            val groupW = size.width.toFloat() / periods.size.coerceAtLeast(1)
                            val idx = (offset.x / groupW).toInt().coerceIn(0, periods.lastIndex)
                            selectedIdx = if (selectedIdx == idx) null else idx
                        }
                    },
            ) {
                val padTop = 6.dp.toPx()
                val padBottom = 6.dp.toPx()
                val plotH = size.height - padTop - padBottom
                val groupWidth = size.width / periods.size
                val barWidth = (groupWidth * 0.28f).coerceAtMost(20.dp.toPx())
                val gap = 3.dp.toPx()
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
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

                val baselineY = size.height - padBottom
                periods.forEachIndexed { idx, period ->
                    val centerX = groupWidth * idx + groupWidth / 2f
                    val incHeight = ((period.incomeCents / maxVal) * plotH).coerceIn(0f, plotH)
                    val expHeight = ((period.expenseCents / maxVal) * plotH).coerceIn(0f, plotH)
                    val alpha = if (selectedIdx != null && selectedIdx != idx) 0.35f else 1f

                    if (incHeight > 0f) {
                        drawRoundRect(
                            color = WalletIncomeGreen.copy(alpha = alpha),
                            topLeft = Offset(centerX - barWidth - gap / 2f, baselineY - incHeight),
                            size = Size(barWidth, incHeight),
                            cornerRadius = radius,
                        )
                    }
                    if (expHeight > 0f) {
                        drawRoundRect(
                            color = WalletExpenseRed.copy(alpha = alpha),
                            topLeft = Offset(centerX + gap / 2f, baselineY - expHeight),
                            size = Size(barWidth, expHeight),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            periods.forEachIndexed { idx, p ->
                val isSelected = selectedIdx == idx
                Text(
                    text = formatMonthKey(p.key, includeYear = spansYears),
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Segmented toggle (e.g. Trend | Cumulative, Categories | Labels, All | Must | Need | Want).
 */
@Composable
fun WalletSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF4C8BF5),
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
 * Horizontal colored progress bar row (used in Balance by Accounts, Cash Flow, Nature of Spending).
 */
@Composable
fun WalletHorizontalBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    barHeight: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerInput(label) { detectTapGestures { onClick() } }
                        .padding(vertical = 2.dp)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(4.dp))
                .background(trackColor),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                )
            }
        }
    }
}

/**
 * Cash flow trend chart:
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
            Text("No cash flow data yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        selectedIdx?.let { idx ->
            val p = periods[idx]
            val net = if (cumulative) cumulativeNet[idx] else (p.incomeCents - p.expenseCents)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(formatMonthKey(p.key, includeYear = true), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                if (!cumulative) {
                    Text("+${formatMoney(p.incomeCents, currency, privacyMode)}", style = MaterialTheme.typography.labelSmall, color = WalletIncomeGreen, fontWeight = FontWeight.SemiBold)
                    Text(formatMoney(-p.expenseCents, currency, privacyMode), style = MaterialTheme.typography.labelSmall, color = WalletExpenseRed, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = "${if (cumulative) "Cum." else "Net"} ${formatMoney(net, currency, privacyMode, showPlus = true)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (net >= 0) WalletIncomeGreen else WalletExpenseRed,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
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
                    brush = Brush.verticalGradient(listOf(ComparisonBlue.copy(alpha = 0.25f), ComparisonBlue.copy(alpha = 0f))),
                )
                drawPath(
                    path = path,
                    color = ComparisonBlue,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                selectedIdx?.let { idx ->
                    val pt = pts[idx]
                    drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = pt)
                    drawCircle(color = ComparisonBlue, radius = 3.5.dp.toPx(), center = pt)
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
        selectedIdx?.let { idx ->
            val (lbl, cents) = bars[idx]
            Text(
                text = "$lbl: ${formatMoney(cents, currency, privacyMode)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = barColor,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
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

/**
 * Stacked monthly bar chart for The Nature of Spending (Red = Must, Amber = Need, Green = Want).
 */
data class NatureMonthBar(
    val label: String,
    val mustCents: Long,
    val needCents: Long,
    val wantCents: Long,
) {
    val totalCents: Long get() = mustCents + needCents + wantCents
}

@Composable
fun NatureStackedBarChart(
    bars: List<NatureMonthBar>,
    filterMode: Int, // 0=All, 1=Must, 2=Need, 3=Want
    privacyMode: Boolean,
    currency: String = "EUR",
    modifier: Modifier = Modifier,
    chartHeight: Dp = 112.dp,
) {
    if (bars.isEmpty()) return
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val maxVal = bars.maxOf { b ->
        when (filterMode) {
            1 -> b.mustCents
            2 -> b.needCents
            3 -> b.wantCents
            else -> b.totalCents
        }
    }.coerceAtLeast(100L).toFloat()
    var selectedIdx by remember(bars, filterMode) { mutableStateOf<Int?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        selectedIdx?.let { idx ->
            val b = bars[idx]
            val amt = when (filterMode) {
                1 -> b.mustCents
                2 -> b.needCents
                3 -> b.wantCents
                else -> b.totalCents
            }
            Text(
                text = "${b.label}: ${formatMoney(amt, currency, privacyMode)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .pointerInput(bars, filterMode) {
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
            bars.forEachIndexed { idx, b ->
                val left = idx * colW + gap / 2f
                val alpha = if (selectedIdx != null && selectedIdx != idx) 0.35f else 1f
                drawRect(color = trackColor, topLeft = Offset(left, 0f), size = Size(barW, size.height))
                var curY = size.height
                fun drawSeg(cents: Long, color: Color) {
                    val h = (cents.toFloat() / maxVal) * size.height
                    if (h > 0f) {
                        drawRect(color = color.copy(alpha = alpha), topLeft = Offset(left, curY - h), size = Size(barW, h))
                        curY -= h
                    }
                }
                if (filterMode == 0 || filterMode == 1) drawSeg(b.mustCents, WalletExpenseRed)
                if (filterMode == 0 || filterMode == 2) drawSeg(b.needCents, WalletAmber)
                if (filterMode == 0 || filterMode == 3) drawSeg(b.wantCents, WalletIncomeGreen)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(bars.first().label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (bars.size >= 3) {
                Text(bars[bars.size / 2].label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(bars.last().label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Balance forecast waterfall chart:
 * Starting balance | Planned payments | Expected Spending | Expected Income | Ending Balance
 */
@Composable
fun BalanceForecastWaterfallChart(
    startingCents: Long,
    plannedNetCents: Long,
    expectedSpendingCents: Long, // positive magnitude
    expectedIncomeCents: Long,   // positive magnitude
    privacyMode: Boolean,
    currency: String = "EUR",
    modifier: Modifier = Modifier,
    chartHeight: Dp = 148.dp,
) {
    val endingCents = startingCents + plannedNetCents - expectedSpendingCents + expectedIncomeCents
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val afterPlanned = startingCents + plannedNetCents
    val afterSpend = afterPlanned - expectedSpendingCents
    val allLevels = listOf(0L, startingCents, afterPlanned, afterSpend, endingCents)
    val rawMin = minOf(allLevels.minOrNull() ?: 0L, 0L).toFloat()
    val rawMax = maxOf(allLevels.maxOrNull() ?: 100L, 100L).toFloat()
    val span = (rawMax - rawMin).coerceAtLeast(100f)

    data class ColSpec(val label: String, val from: Long, val to: Long, val display: Long, val color: Color)
    val cols = listOf(
        ColSpec("Starting\nbalance", 0L, startingCents, startingCents, if (startingCents >= 0) WalletIncomeGreen else WalletExpenseRed),
        ColSpec("Planned\npayments", startingCents, afterPlanned, plannedNetCents, if (plannedNetCents >= 0) WalletIncomeGreen else WalletExpenseRed),
        ColSpec("Expected\nSpending", afterPlanned, afterSpend, -expectedSpendingCents, WalletExpenseRed),
        ColSpec("Expected\nIncome", afterSpend, endingCents, expectedIncomeCents, WalletIncomeGreen),
        ColSpec("Ending\nBalance", 0L, endingCents, endingCents, ComparisonBlue),
    )
    var selectedIdx by remember(startingCents, plannedNetCents, expectedSpendingCents, expectedIncomeCents) { mutableStateOf<Int?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        selectedIdx?.let { idx ->
            val c = cols[idx]
            Text(
                text = "${c.label.replace('\n', ' ')}: ${formatMoney(c.display, currency, privacyMode, showPlus = idx in 1..3)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = c.color,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .pointerInput(cols) {
                    detectTapGestures { offset ->
                        val colW = size.width.toFloat() / cols.size
                        val idx = (offset.x / colW).toInt().coerceIn(0, cols.lastIndex)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                },
        ) {
            val padTop = 8.dp.toPx()
            val padBottom = 8.dp.toPx()
            val plotH = size.height - padTop - padBottom
            for (i in 0..3) {
                val y = padTop + plotH * (i / 3f)
                drawLine(color = gridColor.copy(alpha = 0.5f), start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            fun yOf(v: Long): Float = padTop + plotH * (1f - ((v.toFloat() - rawMin) / span).coerceIn(0f, 1f))
            val colW = size.width / cols.size
            val barW = (colW * 0.62f).coerceAtMost(42.dp.toPx())
            cols.forEachIndexed { idx, c ->
                val cx = colW * idx + colW / 2f
                val y1 = yOf(c.from)
                val y2 = yOf(c.to)
                val top = minOf(y1, y2)
                val h = kotlin.math.abs(y2 - y1).coerceAtLeast(if (c.display != 0L) 3.dp.toPx() else 0f)
                val alpha = if (selectedIdx != null && selectedIdx != idx) 0.4f else 1f
                if (h > 0f) {
                    drawRect(color = c.color.copy(alpha = alpha), topLeft = Offset(cx - barW / 2f, top), size = Size(barW, h))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            cols.forEach { c ->
                Text(
                    text = c.label,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
