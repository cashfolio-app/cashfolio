package de.girocrab.wallet.model

import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.PlannedPayment
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.daysBetween
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.isAfter
import de.girocrab.wallet.platform.isBefore
import de.girocrab.wallet.platform.minusDays
import de.girocrab.wallet.platform.monday
import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.platform.plusMonths
import de.girocrab.wallet.platform.plusWeeks
import de.girocrab.wallet.platform.shortName
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate

typealias CategorySpend = CategorySpending

enum class BudgetTrackStatus {
    ON_TRACK,
    TRENDING_OVER,
    OVER_BUDGET,
}

data class BudgetPeriodBar(
    val label: String,
    val spentCents: Long,
    val budgetCents: Long,
    val status: BudgetTrackStatus,
)

data class BudgetCumulativePoint(
    val dateIso: String,
    val spentCents: Long,
    val isForecast: Boolean,
)

data class BudgetAnalysisSnapshot(
    val periodStartIso: String,
    val periodEndIso: String,
    val periodLabel: String,
    val statusDateIso: String,
    val daysElapsed: Int,
    val totalDays: Int,
    val spentCents: Long,
    val remainingCents: Long,
    val avgDailyCents: Long,
    val plannedCents: Long,
    val otherEstimateCents: Long,
    val forecastedTotalCents: Long,
    val vsPastPeriodPct: Int?,
    val vsBudgetPct: Int?,
    val trackStatus: BudgetTrackStatus,
    val categorySlices: List<CategorySpend>,
    val subcategorySlicesByParentId: Map<Long, List<CategorySpend>> = emptyMap(),
    val labelSlices: List<CategorySpend>,
    val trendBars: List<BudgetPeriodBar>,
    val cumulativePoints: List<BudgetCumulativePoint>,
    val matchingBookings: List<Booking>,
)

object BudgetAnalytics {

    private val shortDateFmt = DatePattern("d MMM")
    private val shortDateYearFmt = DatePattern("d MMM yyyy")
    private val barDayFmt = DatePattern("d MMM")

    private val LabelPalette = listOf(
        "#00B87C",
        "#1E88E5",
        "#FFA000",
        "#8E24AA",
        "#E53935",
        "#00ACC1",
        "#F4511E",
        "#5E35B1",
    )

    fun periodBounds(
        period: BudgetPeriod,
        today: LocalDate,
        monthStartDay: Int,
        periodOffset: Int = 0,
    ): Pair<LocalDate, LocalDate> {
        return when (period) {
            BudgetPeriod.MONTHLY -> {
                val (baseStart, _) = WalletViewModel.billingMonthBounds(today, monthStartDay)
                val start = baseStart.plusMonths(periodOffset.toLong())
                val end = start.plusMonths(1).minusDays(1)
                start to end
            }
            BudgetPeriod.WEEKLY -> {
                val baseMon = today.monday()
                val start = baseMon.plusWeeks(periodOffset.toLong())
                start to start.plusDays(6)
            }
            BudgetPeriod.YEARLY -> {
                val yr = today.year + periodOffset
                LocalDate(yr, 1, 1) to LocalDate(yr, 12, 31)
            }
        }
    }

    fun formatPeriodLabel(
        period: BudgetPeriod,
        start: LocalDate,
        end: LocalDate,
        today: LocalDate,
        periodOffset: Int,
    ): String {
        if (period == BudgetPeriod.YEARLY) {
            return if (periodOffset == 0 && today < end) {
                tr("${start.format(shortDateFmt)} – Today", "${start.format(shortDateFmt)} – heute")
            } else {
                "${start.year}"
            }
        }
        if (periodOffset == 0 && !today.isBefore(start) && today.isBefore(end)) {
            return tr("${start.format(shortDateFmt)} – Today", "${start.format(shortDateFmt)} – heute")
        }
        return when {
            start.year != end.year -> "${start.format(shortDateYearFmt)} – ${end.format(shortDateYearFmt)}"
            start.year != today.year -> "${start.format(shortDateFmt)} – ${end.format(shortDateYearFmt)}"
            else -> "${start.format(shortDateFmt)} – ${end.format(shortDateFmt)}"
        }
    }

    private fun formatBarLabel(period: BudgetPeriod, start: LocalDate): String = when (period) {
        BudgetPeriod.MONTHLY -> start.month.shortName
        BudgetPeriod.WEEKLY -> start.format(barDayFmt)
        BudgetPeriod.YEARLY -> "${start.year}"
    }

    /** What will be spent by the end: known payments ahead, or more if spending goes on as it did so far. */
    fun forecastCents(spentCents: Long, daysElapsed: Int, remainingDays: Int, plannedCents: Long): Long {
        if (remainingDays <= 0) return spentCents
        return spentCents + maxOf(plannedCents, spentCents / daysElapsed.coerceAtLeast(1) * remainingDays)
    }

    fun classifyTrackStatus(
        spentCents: Long,
        forecastedTotalCents: Long,
        budgetCents: Long,
    ): BudgetTrackStatus {
        if (budgetCents <= 0L) return BudgetTrackStatus.ON_TRACK
        return when {
            spentCents > budgetCents -> BudgetTrackStatus.OVER_BUDGET
            forecastedTotalCents > budgetCents -> BudgetTrackStatus.TRENDING_OVER
            else -> BudgetTrackStatus.ON_TRACK
        }
    }

    fun emptySnapshot(
        budget: WalletBudgetStatus,
        monthStartDay: Int,
        periodOffset: Int = 0,
        today: LocalDate = today(),
    ): BudgetAnalysisSnapshot {
        val (start, end) = periodBounds(budget.period, today, monthStartDay, periodOffset)
        val totalDays = (daysBetween(start, end) + 1L).toInt().coerceAtLeast(1)
        val effectiveEnd = if (periodOffset == 0) minOf(end, today) else end
        val daysElapsed = if (effectiveEnd.isBefore(start)) {
            1
        } else {
            (daysBetween(start, effectiveEnd) + 1L).toInt().coerceIn(1, totalDays)
        }
        return BudgetAnalysisSnapshot(
            periodStartIso = start.toString(),
            periodEndIso = end.toString(),
            periodLabel = formatPeriodLabel(budget.period, start, end, today, periodOffset),
            statusDateIso = effectiveEnd.toString(),
            daysElapsed = daysElapsed,
            totalDays = totalDays,
            spentCents = 0L,
            remainingCents = budget.amountCents,
            avgDailyCents = 0L,
            plannedCents = 0L,
            otherEstimateCents = 0L,
            forecastedTotalCents = 0L,
            vsPastPeriodPct = null,
            vsBudgetPct = if (budget.amountCents > 0L) -100 else null,
            trackStatus = BudgetTrackStatus.ON_TRACK,
            categorySlices = emptyList(),
            subcategorySlicesByParentId = emptyMap(),
            labelSlices = emptyList(),
            trendBars = ((periodOffset - 4)..periodOffset).map { off ->
                val (bs, _) = periodBounds(budget.period, today, monthStartDay, off)
                BudgetPeriodBar(
                    label = formatBarLabel(budget.period, bs),
                    spentCents = 0L,
                    budgetCents = budget.amountCents,
                    status = BudgetTrackStatus.ON_TRACK,
                )
            },
            cumulativePoints = emptyList(),
            matchingBookings = emptyList(),
        )
    }

    private data class EffectiveExpense(
        val date: LocalDate,
        val booking: Booking,
        val amountCents: Long, // positive magnitude
        val categoryId: Long?,
        val categoryName: String,
        val categoryColorHex: String,
        val categorySymbol: String,
    )

    fun computeBudgetAnalysis(
        budget: WalletBudgetStatus,
        bookings: List<Booking>,
        splitsByBookingId: Map<Long, List<TransactionSplit>> = emptyMap(),
        categories: List<Category> = emptyList(),
        plannedPayments: List<PlannedPayment> = emptyList(),
        splitTransferUuids: Set<String> = emptySet(),
        today: LocalDate = today(),
        monthStartDay: Int = 25,
        periodOffset: Int = 0,
    ): BudgetAnalysisSnapshot {
        val (periodStart, periodEnd) = periodBounds(budget.period, today, monthStartDay, periodOffset)
        val totalDays = (daysBetween(periodStart, periodEnd) + 1L).toInt().coerceAtLeast(1)
        val effectiveEnd = if (periodOffset == 0) minOf(periodEnd, today) else periodEnd
        val daysElapsed = if (effectiveEnd.isBefore(periodStart)) {
            0
        } else {
            (daysBetween(periodStart, effectiveEnd) + 1L).toInt().coerceIn(1, totalDays)
        }
        val remainingDays = (totalDays - daysElapsed).coerceAtLeast(0)

        val catById = categories.associateBy { it.id }
        val neutralCatIds = categories
            .filter {
                it.role == CategoryRole.NEUTRAL ||
                    it.editName.equals("Transfer", ignoreCase = true) ||
                    it.editName.equals("Transfer, withdraw", ignoreCase = true)
            }
            .map { it.id }
            .toSet()

        fun isNeutralTransfer(b: Booking): Boolean =
            (b.categoryId != null && b.categoryId in neutralCatIds) ||
                b.counterparty.startsWith("Transfer → ") ||
                b.counterparty.startsWith("Transfer ← ")

        fun rootCategoryId(catId: Long?): Long? {
            var cur = catId ?: return null
            val seen = HashSet<Long>()
            while (seen.add(cur)) {
                val p = catById[cur]?.parentId ?: return cur
                if (catById[p] == null) return cur
                cur = p
            }
            return cur
        }

        // Pre-filter and split-expand all bookings matching budget scope (accounts, tags, categories, non-neutral expenses)
        val allMatchingExpenses = mutableListOf<EffectiveExpense>()
        val matchingBookingDates = mutableListOf<Pair<LocalDate, Booking>>()

        for (tx in bookings) {
            if (tx.amountCents >= 0L || isNeutralTransfer(tx)) continue
            if (budget.accountIds.isNotEmpty() && tx.accountId !in budget.accountIds) continue
            if (budget.tagIds.isNotEmpty() && tx.tags.none { it.id in budget.tagIds }) continue
            val txDate = runCatching { LocalDate.parse(tx.bookingDate.take(10)) }.getOrNull() ?: continue

            val parts = splitsByBookingId[tx.id].orEmpty()
            if (parts.isNotEmpty()) {
                var matchedAnyPart = false
                for (sp in parts) {
                    if (sp.amountCents >= 0L) continue
                    if (sp.uuid in splitTransferUuids || sp.note.startsWith("⇄")) continue
                    if (sp.categoryId != null && sp.categoryId in neutralCatIds) continue
                    if (budget.categoryIds.isNotEmpty() &&
                        (sp.categoryId == null || sp.categoryId !in budget.categoryIds)
                    ) {
                        continue
                    }
                    matchedAnyPart = true
                    val spCat = sp.categoryId?.let { catById[it] }
                    allMatchingExpenses.add(
                        EffectiveExpense(
                            date = txDate,
                            booking = tx,
                            amountCents = abs(sp.amountCents),
                            categoryId = sp.categoryId,
                            categoryName = spCat?.editName?.ifBlank { spCat.name } ?: "",
                            categoryColorHex = spCat?.colorHex ?: "",
                            categorySymbol = spCat?.sfSymbol ?: "",
                        ),
                    )
                }
                if (matchedAnyPart) {
                    matchingBookingDates.add(txDate to tx)
                }
            } else {
                if (budget.categoryIds.isNotEmpty() &&
                    (tx.categoryId == null || tx.categoryId !in budget.categoryIds)
                ) {
                    continue
                }
                val cat = tx.categoryId?.let { catById[it] }
                allMatchingExpenses.add(
                    EffectiveExpense(
                        date = txDate,
                        booking = tx,
                        amountCents = abs(tx.amountCents),
                        categoryId = tx.categoryId,
                        categoryName = cat?.editName?.ifBlank { cat.name } ?: tx.categoryName,
                        categoryColorHex = cat?.colorHex?.ifBlank { tx.categoryColorHex } ?: tx.categoryColorHex,
                        categorySymbol = cat?.sfSymbol?.ifBlank { tx.categorySymbol } ?: tx.categorySymbol,
                    ),
                )
                matchingBookingDates.add(txDate to tx)
            }
        }

        // Selected period expenses & matching bookings
        val selectedExpenses = allMatchingExpenses.filter { !it.date.isBefore(periodStart) && !it.date.isAfter(effectiveEnd) }
        val matchingBookings = matchingBookingDates
            .filter { (d, _) -> !d.isBefore(periodStart) && !d.isAfter(effectiveEnd) }
            .sortedWith(compareByDescending<Pair<LocalDate, Booking>> { it.first }.thenByDescending { it.second.id })
            .map { it.second }

        val spentCents = selectedExpenses.sumOf { it.amountCents }
        val remainingCents = budget.amountCents - spentCents
        val avgDailyCents = spentCents / daysElapsed.coerceAtLeast(1)

        // Planned payments for remaining days in the current period
        // They have no category or labels, so a limited budget only counts payees it already had expenses from.
        val payees = allMatchingExpenses.map { it.booking.counterparty.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val limited = budget.categoryIds.isNotEmpty() || budget.tagIds.isNotEmpty()
        val plannedCents = if (remainingDays > 0) {
            plannedPayments
                .asSequence()
                .filter { !limited || it.counterparty.trim().lowercase() in payees }
                .filter { it.amountCents < 0L }
                .filter { budget.accountIds.isEmpty() || it.accountId in budget.accountIds }
                .filter { p ->
                    val d = runCatching { LocalDate.parse(p.date.take(10)) }.getOrNull() ?: return@filter false
                    d.isAfter(effectiveEnd) && !d.isAfter(periodEnd)
                }
                .sumOf { abs(it.amountCents) }
        } else {
            0L
        }

        val forecastedTotalCents = forecastCents(spentCents, daysElapsed, remainingDays, plannedCents)
        val otherEstimateCents = forecastedTotalCents - spentCents - plannedCents
        val trackStatus = classifyTrackStatus(spentCents, forecastedTotalCents, budget.amountCents)

        // vs past period to date
        val (prevStart, prevEnd) = periodBounds(budget.period, today, monthStartDay, periodOffset - 1)
        val prevCutoff = minOf(prevEnd, prevStart.plusDays((daysElapsed - 1).coerceAtLeast(0).toLong()))
        val prevSpentToDate = allMatchingExpenses
            .filter { !it.date.isBefore(prevStart) && !it.date.isAfter(prevCutoff) }
            .sumOf { it.amountCents }
        val vsPastPeriodPct = if (prevSpentToDate > 0L) {
            (((spentCents - prevSpentToDate).toDouble() / prevSpentToDate.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        // vs budget (forecasted vs budget)
        val vsBudgetPct = if (budget.amountCents > 0L) {
            (((forecastedTotalCents - budget.amountCents).toDouble() / budget.amountCents.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        // Category slices rolled up to top-level root categories (matching StatsScreen.kt)
        // plus per-parent subcategory slices for interactive "Go deeper" drill-down.
        val catGroups = mutableMapOf<Long?, MutableList<EffectiveExpense>>()
        for (exp in selectedExpenses) {
            val key = rootCategoryId(exp.categoryId)
            catGroups.getOrPut(key) { mutableListOf() }.add(exp)
        }
        val catTotal = selectedExpenses.sumOf { it.amountCents }.coerceAtLeast(1L)
        val categorySlices = catGroups.entries.map { (catId, list) ->
            val cat = catId?.let { catById[it] }
            val first = list.first()
            val sum = list.sumOf { it.amountCents }
            CategorySpending(
                categoryId = catId,
                name = cat?.label ?: categoryLabel(first.categoryName).ifBlank { tr("Uncategorized", "Ohne Kategorie") },
                colorHex = cat?.colorHex?.ifBlank { first.categoryColorHex } ?: first.categoryColorHex.ifBlank { "#78909C" },
                symbol = cat?.sfSymbol?.ifBlank { first.categorySymbol } ?: first.categorySymbol,
                amountCents = sum,
                share = sum.toFloat() / catTotal.toFloat(),
            )
        }.sortedByDescending { it.amountCents }

        val subcategorySlicesByParentId = buildMap<Long, List<CategorySpend>> {
            for ((parentId, parentExpenses) in catGroups) {
                if (parentId == null) continue
                val parentTotal = parentExpenses.sumOf { it.amountCents }.coerceAtLeast(1L)
                val subGroups = parentExpenses.groupBy { it.categoryId }
                val subList = subGroups.entries.map { (subId, list) ->
                    val cat = subId?.let { catById[it] }
                    val first = list.first()
                    val sum = list.sumOf { it.amountCents }
                    CategorySpending(
                        categoryId = subId,
                        name = cat?.label ?: categoryLabel(first.categoryName).ifBlank { tr("Uncategorized", "Ohne Kategorie") },
                        colorHex = cat?.colorHex?.ifBlank { first.categoryColorHex } ?: first.categoryColorHex.ifBlank { "#78909C" },
                        symbol = cat?.sfSymbol?.ifBlank { first.categorySymbol } ?: first.categorySymbol,
                        amountCents = sum,
                        share = sum.toFloat() / parentTotal.toFloat(),
                    )
                }.sortedByDescending { it.amountCents }
                put(parentId, subList)
            }
        }

        // Label slices
        val labelAmounts = mutableMapOf<Long?, Triple<String, String, Long>>() // id -> (name, color, amount)
        for (exp in selectedExpenses) {
            val tags = exp.booking.tags
            if (tags.isEmpty()) {
                val cur = labelAmounts[null]
                labelAmounts[null] = Triple(tr("No label", "Ohne Label"), "#90A4AE", (cur?.third ?: 0L) + exp.amountCents)
            } else {
                for (t in tags) {
                    val cur = labelAmounts[t.id]
                    val color = t.colorHex.ifBlank { LabelPalette[(abs(t.id) % LabelPalette.size).toInt()] }
                    labelAmounts[t.id] = Triple(t.name, color, (cur?.third ?: 0L) + exp.amountCents)
                }
            }
        }
        val labelTotal = labelAmounts.values.sumOf { it.third }.coerceAtLeast(1L)
        val labelSlices = labelAmounts.entries.map { (tagId, triple) ->
            CategorySpending(
                categoryId = tagId,
                name = triple.first,
                colorHex = triple.second,
                symbol = "",
                amountCents = triple.third,
                share = triple.third.toFloat() / labelTotal.toFloat(),
            )
        }.sortedByDescending { it.amountCents }

        // 5-period trend bars ending at periodOffset
        val trendBars = ((periodOffset - 4)..periodOffset).map { off ->
            val (bStart, bEnd) = periodBounds(budget.period, today, monthStartDay, off)
            val bEffEnd = if (off == 0) minOf(bEnd, today) else bEnd
            val barSpent = allMatchingExpenses
                .filter { !it.date.isBefore(bStart) && !it.date.isAfter(bEffEnd) }
                .sumOf { it.amountCents }
            val barForecast = if (off == periodOffset) {
                forecastedTotalCents
            } else if (off == 0 && today.isBefore(bEnd)) {
                val bTotalDays = (daysBetween(bStart, bEnd) + 1L).toInt().coerceAtLeast(1)
                val bElapsed = (daysBetween(bStart, bEffEnd) + 1L).toInt().coerceIn(1, bTotalDays)
                val bAvg = barSpent / bElapsed.coerceAtLeast(1)
                barSpent + bAvg * (bTotalDays - bElapsed).coerceAtLeast(0)
            } else {
                barSpent
            }
            BudgetPeriodBar(
                label = formatBarLabel(budget.period, bStart),
                spentCents = barSpent,
                budgetCents = budget.amountCents,
                status = classifyTrackStatus(barSpent, barForecast, budget.amountCents),
            )
        }

        // Cumulative points: daily actual up to effectiveEnd + linear forecast tail to periodEnd
        val dailySpend = HashMap<LocalDate, Long>()
        for (exp in selectedExpenses) {
            dailySpend[exp.date] = (dailySpend[exp.date] ?: 0L) + exp.amountCents
        }
        val cumulativePoints = mutableListOf<BudgetCumulativePoint>()
        var running = 0L
        var cursor = periodStart
        while (!cursor.isAfter(effectiveEnd)) {
            running += dailySpend[cursor] ?: 0L
            cumulativePoints.add(
                BudgetCumulativePoint(
                    dateIso = cursor.toString(),
                    spentCents = running,
                    isForecast = false,
                ),
            )
            cursor = cursor.plusDays(1)
        }
        if (remainingDays > 0 && effectiveEnd.isBefore(periodEnd)) {
            val deltaForecast = (forecastedTotalCents - spentCents).coerceAtLeast(0L)
            for (step in 1..remainingDays) {
                val d = effectiveEnd.plusDays(step.toLong())
                val projected = spentCents + ((deltaForecast.toDouble() * step) / remainingDays.toDouble()).roundToLong()
                cumulativePoints.add(
                    BudgetCumulativePoint(
                        dateIso = d.toString(),
                        spentCents = projected,
                        isForecast = true,
                    ),
                )
            }
        }

        return BudgetAnalysisSnapshot(
            periodStartIso = periodStart.toString(),
            periodEndIso = periodEnd.toString(),
            periodLabel = formatPeriodLabel(budget.period, periodStart, periodEnd, today, periodOffset),
            statusDateIso = effectiveEnd.toString(),
            daysElapsed = daysElapsed,
            totalDays = totalDays,
            spentCents = spentCents,
            remainingCents = remainingCents,
            avgDailyCents = avgDailyCents,
            plannedCents = plannedCents,
            otherEstimateCents = otherEstimateCents,
            forecastedTotalCents = forecastedTotalCents,
            vsPastPeriodPct = vsPastPeriodPct,
            vsBudgetPct = vsBudgetPct,
            trackStatus = trackStatus,
            categorySlices = categorySlices,
            subcategorySlicesByParentId = subcategorySlicesByParentId,
            labelSlices = labelSlices,
            trendBars = trendBars,
            cumulativePoints = cumulativePoints,
            matchingBookings = matchingBookings,
        )
    }
}
