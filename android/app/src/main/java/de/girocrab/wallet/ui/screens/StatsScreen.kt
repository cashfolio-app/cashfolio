package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.girocrab.wallet.model.CategorySpending
import de.girocrab.wallet.model.FilterTemplate
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.ui.components.BalanceForecastWaterfallChart
import de.girocrab.wallet.ui.components.BalanceTrendChart
import de.girocrab.wallet.ui.components.CashFlowTrendChart
import de.girocrab.wallet.ui.components.ColumnTrackBarChart
import de.girocrab.wallet.ui.components.ComparisonBlue
import de.girocrab.wallet.ui.components.NatureMonthBar
import de.girocrab.wallet.ui.components.NatureStackedBarChart
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.WalletHorizontalBarRow
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlinx.coroutines.launch
import uniffi.girocrab_core.AccountKind
import uniffi.girocrab_core.Booking
import uniffi.girocrab_core.CategoryRole
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun StatsScreen(
    state: WalletUiState,
    onSelectStatsTab: (StatsTab) -> Unit,
    onBookingClick: (Booking) -> Unit = {},
    onOpenCategoryRecords: (Long?) -> Unit = {},
    onApplyTemplate: (FilterTemplate?) -> Unit = {},
    onClearAllFilters: () -> Unit = {},
    onOpenFilterSheet: () -> Unit = {},
) {
    val tabs = StatsTab.entries
    val selectedIdx = tabs.indexOf(state.selectedStatsTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = selectedIdx) { tabs.size }
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedIdx) {
        if (pagerState.currentPage != selectedIdx) {
            pagerState.animateScrollToPage(selectedIdx)
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        val swipedTab = tabs[pagerState.settledPage]
        if (swipedTab != state.selectedStatsTab) {
            onSelectStatsTab(swipedTab)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Statistics tabs: Balance | Outlook | Cash-flow | Spending | Credit | Reports | Assets
        ScrollableTabRow(
            selectedTabIndex = pagerState.currentPage,
            edgePadding = 10.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            tabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = pagerState.currentPage == idx,
                    onClick = {
                        onSelectStatsTab(tab)
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    text = {
                        Text(
                            text = tab.label,
                            fontWeight = if (pagerState.currentPage == idx) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                )
            }
        }

        InstantFilterTemplatesBar(
            state = state,
            onApplyTemplate = onApplyTemplate,
            onClearAllFilters = onClearAllFilters,
            onOpenFilterSheet = onOpenFilterSheet,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { pageIdx ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tabs[pageIdx]) {
                    StatsTab.BALANCE -> item { BalanceTabContent(state) }
                    StatsTab.OUTLOOK -> item { OutlookTabContent(state) }
                    StatsTab.CASH_FLOW -> item { CashFlowTabContent(state) }
                    StatsTab.SPENDING -> item {
                        SpendingTabContent(
                            state = state,
                            onBookingClick = onBookingClick,
                            onOpenCategoryRecords = onOpenCategoryRecords,
                        )
                    }
                    StatsTab.CREDIT -> item { CreditTabContent() }
                    StatsTab.REPORTS -> item {
                        ReportsTabContent(
                            state = state,
                            onOpenCategoryRecords = onOpenCategoryRecords,
                        )
                    }
                    StatsTab.ASSETS -> item { AssetsTabContent(state) }
                }
            }
        }
    }
}

// =========================================================================
// TAB 1: BALANCE (Balance Trend | Balance by Accounts | Balance by Currencies)
// =========================================================================

@Composable
private fun BalanceTabContent(state: WalletUiState) {
    val sortedDays = remember(state.dayBalances) { state.dayBalances.sortedBy { it.date } }
    val startBalance = sortedDays.firstOrNull()?.balanceCents ?: state.totalBalanceCents
    val endBalance = sortedDays.lastOrNull()?.balanceCents ?: state.totalBalanceCents
    val delta = endBalance - startBalance
    val deltaPct = if (abs(startBalance) > 0L) ((delta.toDouble() / abs(startBalance).toDouble()) * 100.0).toInt() else 0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WalletDashboardCard(
            title = "Balance Trend",
            subtitle = "Do I have more money than before?",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(
                        text = state.activePeriodLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMoney(endBalance, state.primaryCurrency, state.privacyMode),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "vs past period",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${if (deltaPct >= 0) "+" else ""}$deltaPct%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (delta >= 0) WalletIncomeGreen else WalletExpenseRed,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            BalanceTrendChart(
                points = state.dayBalances,
                privacyMode = state.privacyMode,
                currency = state.primaryCurrency,
                chartHeight = 176.dp,
            )
        }

        // Balance by Accounts (horizontal colored bars sorted descending)
        val sortedAccounts = remember(state.accounts) {
            state.accounts.sortedByDescending { it.balanceCents }
        }
        val maxAccAbs = sortedAccounts.maxOfOrNull { abs(it.balanceCents) }?.coerceAtLeast(1L) ?: 1L
        WalletDashboardCard(
            title = "Balance by Accounts",
            subtitle = "In which accounts do I have most of my money?",
        ) {
            Text(
                text = formatMoney(state.totalBalanceCents, state.primaryCurrency, state.privacyMode),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sortedAccounts.forEachIndexed { idx, acc ->
                    val origIdx = state.accounts.indexOfFirst { it.id == acc.id }.coerceAtLeast(idx)
                    WalletHorizontalBarRow(
                        label = acc.name,
                        valueText = formatMoney(acc.balanceCents, acc.currency, state.privacyMode),
                        fraction = (abs(acc.balanceCents).toFloat() / maxAccAbs.toFloat()).coerceIn(0f, 1f),
                        barColor = accountTileColor(acc, origIdx),
                    )
                }
            }
            if (state.archivedAccounts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "+ ${state.archivedAccounts.size} archived account${if (state.archivedAccounts.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Balance by Currencies
        val byCurrency = remember(state.accounts) {
            state.accounts.groupBy { it.currency.ifBlank { "EUR" } }
                .mapValues { (_, list) -> list.sumOf { it.balanceCents } }
                .entries
                .sortedByDescending { abs(it.value) }
        }
        val totalCurrAbs = byCurrency.sumOf { abs(it.value) }.coerceAtLeast(1L).toFloat()
        val currColors = listOf(Color(0xFF00BCD4), ComparisonBlue, WalletEmerald, WalletAmber, Color(0xFFAB47BC))
        WalletDashboardCard(
            title = "Balance by Currencies",
            subtitle = "How much do I have in foreign currencies?",
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                byCurrency.forEachIndexed { idx, (_, sum) ->
                    val share = (abs(sum) / totalCurrAbs).coerceAtLeast(0.02f)
                    Box(
                        modifier = Modifier
                            .weight(share)
                            .fillMaxSize()
                            .background(currColors[idx % currColors.size]),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            byCurrency.forEachIndexed { idx, (curr, sum) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(currColors[idx % currColors.size]),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(curr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = formatMoney(sum, curr, state.privacyMode),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// =========================================================================
// TAB 2: OUTLOOK (Planned Payments by Category | Timeline | Balance Forecast)
// =========================================================================

@Composable
private fun OutlookTabContent(state: WalletUiState) {
    val plannedTotal = state.plannedPayments.sumOf { abs(it.amountCents) }
    val plannedByCategory = remember(state.plannedPayments, state.recurringSeries) {
        if (state.plannedPayments.isNotEmpty()) {
            state.plannedPayments.groupBy { it.counterparty.ifBlank { it.purpose.ifBlank { "Planned" } } }
                .mapValues { (_, list) -> list.sumOf { abs(it.amountCents) } }
                .entries
                .sortedByDescending { it.value }
                .take(6)
        } else {
            state.recurringSeries.groupBy { it.name.ifBlank { "Recurring" } }
                .mapValues { (_, list) -> list.sumOf { abs(it.amountCents) } }
                .entries
                .sortedByDescending { it.value }
                .take(6)
        }
    }
    val timelineBars = remember(state.plannedPayments) {
        state.plannedPayments.groupBy { it.date.take(7) }
            .entries
            .sortedBy { it.key }
            .map { (ym, list) ->
                val m = ym.takeLast(2).toIntOrNull()
                val lbl = m?.let {
                    runCatching { "${Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${ym.take(4)}" }.getOrDefault(ym)
                } ?: ym
                lbl to list.sumOf { abs(it.amountCents) }
            }
    }
    val plannedNet = state.plannedPayments.sumOf { it.amountCents }
    val expectedSpend = state.recurringSeries.filter { it.amountCents < 0L }.sumOf { abs(it.amountCents) }
    val expectedInc = state.recurringSeries.filter { it.amountCents > 0L }.sumOf { it.amountCents }
    val endingForecast = state.totalBalanceCents + plannedNet - expectedSpend + expectedInc

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WalletDashboardCard(
            title = "Planned Payments by Category",
            subtitle = "What are my top bills / payments in the next period?",
        ) {
            Text(
                text = state.activePeriodLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatMoney(if (plannedTotal > 0L) plannedTotal else expectedSpend, state.primaryCurrency, state.privacyMode),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            if (plannedByCategory.isEmpty()) {
                Text("No upcoming planned payments yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val maxCat = plannedByCategory.maxOf { it.value }.coerceAtLeast(1L).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    plannedByCategory.forEach { (name, amt) ->
                        WalletHorizontalBarRow(
                            label = name,
                            valueText = formatMoney(amt, state.primaryCurrency, state.privacyMode),
                            fraction = amt / maxCat,
                            barColor = Color(0xFF0097A7),
                        )
                    }
                }
            }
        }

        WalletDashboardCard(
            title = "Planned Payments Timeline",
            subtitle = "When and how much do I have to pay in the next period?",
        ) {
            if (timelineBars.isEmpty()) {
                Text("No scheduled payments on the timeline yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ColumnTrackBarChart(
                    bars = timelineBars,
                    barColor = Color(0xFF0097A7),
                    privacyMode = state.privacyMode,
                    currency = state.primaryCurrency,
                    chartHeight = 128.dp,
                )
            }
        }

        WalletDashboardCard(
            title = "Balance Forecast",
            subtitle = "Will I have enough money to pay my bills?",
        ) {
            Text(
                text = state.activePeriodLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatMoney(endingForecast, state.primaryCurrency, state.privacyMode),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            BalanceForecastWaterfallChart(
                startingCents = state.totalBalanceCents,
                plannedNetCents = plannedNet,
                expectedSpendingCents = expectedSpend,
                expectedIncomeCents = expectedInc,
                privacyMode = state.privacyMode,
                currency = state.primaryCurrency,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendSquare("Positive", WalletIncomeGreen)
                LegendSquare("Negative", WalletExpenseRed)
                LegendSquare("Forecast", ComparisonBlue)
            }
        }
    }
}

// =========================================================================
// TAB 3: CASH FLOW (Cash Flow | Cash Flow Trend | Period to Period Comparison)
// =========================================================================

@Composable
private fun CashFlowTabContent(state: WalletUiState) {
    val net = state.periodIncomeCents - state.periodExpenseCents
    val prevNet = state.periodComparison.cashFlow.previousTotalCents
    val vsPct = if (abs(prevNet) > 0L) (((net - prevNet).toDouble() / abs(prevNet).toDouble()) * 100.0).toInt() else 0
    val maxBar = maxOf(state.periodIncomeCents, state.periodExpenseCents, 1L).toFloat()
    var trendMode by remember { mutableIntStateOf(0) } // 0 = Trend, 1 = Cumulative

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WalletDashboardCard(
            title = "Cash Flow",
            subtitle = "Am I spending less than I make?",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(state.activePeriodLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = formatMoney(net, state.primaryCurrency, state.privacyMode, showPlus = true),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (prevNet != 0L) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("vs past period", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${if (vsPct >= 0) "+" else ""}$vsPct%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (vsPct >= 0) WalletIncomeGreen else WalletExpenseRed,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            WalletHorizontalBarRow(
                label = "Income",
                valueText = formatMoney(state.periodIncomeCents, state.primaryCurrency, state.privacyMode),
                fraction = state.periodIncomeCents / maxBar,
                barColor = WalletIncomeGreen,
            )
            Spacer(Modifier.height(8.dp))
            WalletHorizontalBarRow(
                label = "Expenses",
                valueText = formatMoney(-state.periodExpenseCents, state.primaryCurrency, state.privacyMode),
                fraction = state.periodExpenseCents / maxBar,
                barColor = WalletExpenseRed,
            )
        }

        WalletDashboardCard(
            title = "Cash Flow Trend",
            subtitle = "In which periods was I saving more or less money?",
        ) {
            WalletSegmentedToggle(
                options = listOf("Trend", "Cumulative"),
                selectedIndex = trendMode,
                onSelect = { trendMode = it },
            )
            Spacer(Modifier.height(10.dp))
            CashFlowTrendChart(
                periods = state.cashflow,
                cumulative = trendMode == 1,
                privacyMode = state.privacyMode,
                currency = state.primaryCurrency,
                chartHeight = 168.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendSquare("Cash flow", MaterialTheme.colorScheme.onSurface)
                if (trendMode == 0) {
                    LegendSquare("Incomes", WalletIncomeGreen)
                    LegendSquare("Expenses", WalletExpenseRed)
                }
            }
        }

        PeriodComparisonCard(state = state)
    }
}

// =========================================================================
// TAB 4: SPENDING (Spending by Categories/Labels + Trend + Top 5 | Nature)
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendingTabContent(
    state: WalletUiState,
    onBookingClick: (Booking) -> Unit,
    onOpenCategoryRecords: (Long?) -> Unit,
) {
    val catById = remember(state.categories) { state.categories.associateBy { it.id } }
    val splitLinksByUuid = remember(state.splitTransferLinks) { state.splitTransferLinks.associateBy { it.splitUuid } }
    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val neutralCatIds = remember(state.categories) {
        state.categories
            .filter {
                it.role == CategoryRole.NEUTRAL ||
                    it.editName.equals("Transfer", ignoreCase = true) ||
                    it.editName.equals("Transfer, withdraw", ignoreCase = true)
            }
            .map { it.id }
            .toSet()
    }
    val allExpenses = remember(state.bookings, neutralCatIds) {
        state.bookings.filter { b ->
            b.amountCents < 0L &&
                (b.categoryId == null || b.categoryId !in neutralCatIds) &&
                !b.counterparty.startsWith("Transfer → ") &&
                !b.counterparty.startsWith("Transfer ← ")
        }
    }

    var groupMode by remember { mutableIntStateOf(0) } // 0 = Categories, 1 = Labels
    var drilledParentId by remember { mutableStateOf<Long?>(null) }
    var drilledUncategorized by remember { mutableStateOf(false) }
    var selectedSliceId by remember { mutableStateOf<Long?>(null) }
    var natureFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Must, 2=Need, 3=Want

    fun isUnderCategory(catId: Long?, ancestorId: Long): Boolean {
        var cur = catId ?: return false
        val seen = HashSet<Long>()
        while (seen.add(cur)) {
            if (cur == ancestorId) return true
            cur = catById[cur]?.parentId ?: return false
        }
        return false
    }

    // Label breakdown for Labels toggle
    val labelSpending = remember(allExpenses) {
        val map = mutableMapOf<Long?, MutableList<Booking>>()
        for (b in allExpenses) {
            if (b.tags.isEmpty()) {
                map.getOrPut(null) { mutableListOf() }.add(b)
            } else {
                b.tags.forEach { t -> map.getOrPut(t.id) { mutableListOf() }.add(b) }
            }
        }
        val tagById = (state.tags + state.archivedTags).associateBy { it.id }
        val total = map.values.sumOf { list -> list.sumOf { abs(it.amountCents) } }.coerceAtLeast(1L)
        map.entries.map { (tid, list) ->
            val t = tid?.let { tagById[it] }
            val sum = list.sumOf { abs(it.amountCents) }
            CategorySpending(
                categoryId = tid,
                name = t?.name ?: "No label",
                colorHex = t?.colorHex?.ifBlank { "#78909C" } ?: "#78909C",
                symbol = "",
                amountCents = sum,
                share = sum.toFloat() / total.toFloat(),
            )
        }.sortedByDescending { it.amountCents }
    }

    val drilledParent = drilledParentId?.let { catById[it] }

    val subItems = remember(allExpenses, state.splitsByBookingId, splitLinksByUuid, drilledParentId, catById, neutralCatIds) {
        val pid = drilledParentId ?: return@remember emptyList()
        val sums = mutableMapOf<Long?, Long>()
        for (b in allExpenses) {
            val parts = state.splitsByBookingId[b.id]
            if (!parts.isNullOrEmpty()) {
                for (sp in parts) {
                    if (sp.amountCents >= 0L || sp.uuid in splitLinksByUuid || sp.note.startsWith("⇄")) continue
                    if (sp.categoryId != null && sp.categoryId in neutralCatIds) continue
                    if (isUnderCategory(sp.categoryId, pid)) {
                        sums[sp.categoryId] = (sums[sp.categoryId] ?: 0L) + abs(sp.amountCents)
                    }
                }
            } else if (isUnderCategory(b.categoryId, pid)) {
                sums[b.categoryId] = (sums[b.categoryId] ?: 0L) + abs(b.amountCents)
            }
        }
        val total = sums.values.sum().coerceAtLeast(1L)
        sums.entries.map { (cid, sum) ->
            val c = cid?.let { catById[it] }
            CategorySpending(
                categoryId = cid,
                name = c?.editName?.ifBlank { c.name } ?: "General",
                colorHex = c?.colorHex?.ifBlank { "#78909C" } ?: "#78909C",
                symbol = c?.sfSymbol ?: "",
                amountCents = sum,
                share = sum.toFloat() / total.toFloat(),
            )
        }.sortedByDescending { it.amountCents }
    }

    val activeItems = when {
        groupMode == 1 -> labelSpending
        drilledParentId != null -> subItems
        else -> state.spendingByCategory
    }
    val activeTotal = activeItems.sumOf { it.amountCents }

    val matchingBookings = remember(allExpenses, state.splitsByBookingId, splitLinksByUuid, groupMode, drilledParentId, drilledUncategorized, selectedSliceId, catById) {
        if (groupMode == 1) {
            when (val tid = selectedSliceId) {
                null -> allExpenses
                else -> allExpenses.filter { b -> b.tags.any { it.id == tid } }
            }
        } else {
            fun bookingMatchesCat(b: Booking, targetId: Long, includeDescendants: Boolean): Boolean {
                val parts = state.splitsByBookingId[b.id]
                return if (!parts.isNullOrEmpty()) {
                    parts.any { sp ->
                        sp.uuid !in splitLinksByUuid && !sp.note.startsWith("⇄") &&
                            if (includeDescendants) isUnderCategory(sp.categoryId, targetId) else sp.categoryId == targetId
                    }
                } else {
                    if (includeDescendants) isUnderCategory(b.categoryId, targetId) else b.categoryId == targetId
                }
            }
            when {
                selectedSliceId != null -> allExpenses.filter { bookingMatchesCat(it, selectedSliceId!!, includeDescendants = drilledParentId == null) }
                drilledParentId != null -> allExpenses.filter { bookingMatchesCat(it, drilledParentId!!, includeDescendants = true) }
                drilledUncategorized -> allExpenses.filter { b ->
                    val parts = state.splitsByBookingId[b.id]
                    if (!parts.isNullOrEmpty()) parts.any { it.uuid !in splitLinksByUuid && !it.note.startsWith("⇄") && it.categoryId == null } else b.categoryId == null
                }
                else -> allExpenses
            }
        }.sortedByDescending { abs(it.amountCents) }
    }

    val trendBars = remember(matchingBookings) {
        matchingBookings.groupBy { it.bookingDate.take(7) }
            .entries
            .sortedBy { it.key }
            .map { (ym, list) ->
                val m = ym.takeLast(2).toIntOrNull()
                val lbl = m?.let {
                    runCatching { "${Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${ym.take(4)}" }.getOrDefault(ym)
                } ?: ym
                lbl to list.sumOf { abs(it.amountCents) }
            }
    }

    val prevExp = state.periodComparison.expenses.previousTotalCents
    val expPct = if (prevExp > 0L) (((activeTotal - prevExp).toDouble() / prevExp.toDouble()) * 100.0).toInt() else 0

    // Nature of Spending monthly stacked bars + top categories
    fun natureBucket(catName: String): Int {
        val n = catName.lowercase()
        return when {
            listOf("rent", "housing", "energy", "utilit", "insur", "tax", "loan", "mortgage", "health", "grocer", "transport").any { it in n } -> 1 // Must
            listOf("cloth", "shoe", "phone", "internet", "software", "vehicle", "fuel", "home", "garden", "education").any { it in n } -> 2 // Need
            else -> 3 // Want
        }
    }

    val natureBars = remember(allExpenses) {
        allExpenses.groupBy { it.bookingDate.take(7) }
            .entries
            .sortedBy { it.key }
            .map { (ym, list) ->
                var must = 0L
                var need = 0L
                var want = 0L
                for (b in list) {
                    val amt = abs(b.amountCents)
                    when (natureBucket(b.categoryName)) {
                        1 -> must += amt
                        2 -> need += amt
                        else -> want += amt
                    }
                }
                val m = ym.takeLast(2).toIntOrNull()
                val lbl = m?.let {
                    runCatching { "${Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${ym.take(4)}" }.getOrDefault(ym)
                } ?: ym
                NatureMonthBar(lbl, must, need, want)
            }
    }

    val natureFilteredCategories = remember(allExpenses, natureFilter) {
        val map = mutableMapOf<String, Pair<Long, Int>>() // name -> (cents, bucket)
        for (b in allExpenses) {
            val name = b.categoryName.ifBlank { "Uncategorized" }
            val bucket = natureBucket(name)
            if (natureFilter != 0 && bucket != natureFilter) continue
            val prev = map[name]?.first ?: 0L
            map[name] = (prev + abs(b.amountCents)) to bucket
        }
        map.entries.sortedByDescending { it.value.first }.take(10)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WalletDashboardCard(
            title = if (drilledParent != null) drilledParent.editName.ifBlank { drilledParent.name } else "Spending by Categories or Labels",
            subtitle = if (drilledParent != null) "Subcategories · Tap a slice to filter" else "Where does my money go?",
            trailing = if (drilledParentId != null || drilledUncategorized) {
                {
                    TextButton(
                        onClick = {
                            drilledParentId = null
                            drilledUncategorized = false
                            selectedSliceId = null
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("All")
                    }
                }
            } else {
                null
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(state.activePeriodLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = formatMoney(activeTotal, state.primaryCurrency, state.privacyMode),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (prevExp > 0L && drilledParentId == null && groupMode == 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("vs past period", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${if (expPct >= 0) "+" else ""}$expPct%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (expPct <= 0) WalletIncomeGreen else WalletExpenseRed,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            WalletSegmentedToggle(
                options = listOf("Categories", "Labels"),
                selectedIndex = groupMode,
                onSelect = {
                    groupMode = it
                    drilledParentId = null
                    drilledUncategorized = false
                    selectedSliceId = null
                },
            )

            if (activeItems.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("No spending recorded in this period.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Spacer(Modifier.height(10.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SpendingDonutChart(
                        items = activeItems,
                        totalCents = activeTotal,
                        currency = state.primaryCurrency,
                        privacyMode = state.privacyMode,
                        size = 176.dp,
                        strokeWidth = 28.dp,
                        selectedCategoryId = selectedSliceId,
                        centerLabel = if (drilledParent != null) drilledParent.editName else "Total",
                        onSliceClick = { slice ->
                            selectedSliceId = if (selectedSliceId == slice.categoryId) null else slice.categoryId
                        },
                        onCenterClick = {
                            if (selectedSliceId != null) {
                                selectedSliceId = null
                            } else if (drilledParentId != null || drilledUncategorized) {
                                drilledParentId = null
                                drilledUncategorized = false
                            }
                        },
                    )
                    if (groupMode == 0 && drilledParentId == null && selectedSliceId != null) {
                        OutlinedButton(
                            onClick = {
                                drilledParentId = selectedSliceId
                                selectedSliceId = null
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .height(32.dp),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Text("Go deeper", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                // Compact colored dot legend (tappable)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    activeItems.take(10).forEach { cat ->
                        val c = parseHexColor(cat.colorHex)
                        val chosen = selectedSliceId != null && selectedSliceId == cat.categoryId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (chosen) c.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    if (groupMode == 0 && drilledParentId == null && chosen && cat.categoryId != null) {
                                        drilledParentId = cat.categoryId
                                        selectedSliceId = null
                                    } else {
                                        selectedSliceId = if (chosen) null else cat.categoryId
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(c))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                                color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (trendBars.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Text("TREND", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    ColumnTrackBarChart(
                        bars = trendBars,
                        barColor = Color(0xFF4C8BF5),
                        privacyMode = state.privacyMode,
                        currency = state.primaryCurrency,
                        chartHeight = 68.dp,
                    )
                }

                if (matchingBookings.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("TOP 5 EXPENSES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    val top5 = matchingBookings.take(5)
                    top5.forEachIndexed { idx, b ->
                        RecordRow(
                            booking = b,
                            splits = state.splitsByBookingId[b.id].orEmpty(),
                            categoriesById = catById,
                            splitLinksByUuid = splitLinksByUuid,
                            accountsById = accountsById,
                            privacyMode = state.privacyMode,
                            showDate = true,
                            onClick = { onBookingClick(b) },
                        )
                        if (idx < top5.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    TextButton(onClick = { onOpenCategoryRecords(selectedSliceId ?: drilledParentId) }) {
                        Text("SHOW MORE", color = Color(0xFF4C8BF5), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Card 2: The Nature of Spending (All | Must | Need | Want + stacked bars + Top Categories)
        WalletDashboardCard(
            title = "The Nature of Spending",
            subtitle = "How much must I pay, need to pay, or I just want to spend?",
        ) {
            val natureTotal = natureFilteredCategories.sumOf { it.value.first }
            Text(state.activePeriodLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = formatMoney(natureTotal, state.primaryCurrency, state.privacyMode),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            WalletSegmentedToggle(
                options = listOf("All", "Must", "Need", "Want"),
                selectedIndex = natureFilter,
                onSelect = { natureFilter = it },
            )
            Spacer(Modifier.height(10.dp))
            if (natureBars.isNotEmpty()) {
                NatureStackedBarChart(
                    bars = natureBars,
                    filterMode = natureFilter,
                    privacyMode = state.privacyMode,
                    currency = state.primaryCurrency,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendSquare("Must", WalletExpenseRed)
                    LegendSquare("Need", WalletAmber)
                    LegendSquare("Want", WalletIncomeGreen)
                }
            }
            if (natureFilteredCategories.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("TOP CATEGORIES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                val maxCat = natureFilteredCategories.maxOf { it.value.first }.coerceAtLeast(1L).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    natureFilteredCategories.forEach { (name, pair) ->
                        val (amt, bucket) = pair
                        val c = when (bucket) {
                            1 -> WalletExpenseRed
                            2 -> WalletAmber
                            else -> WalletIncomeGreen
                        }
                        WalletHorizontalBarRow(
                            label = name,
                            valueText = formatMoney(amt, state.primaryCurrency, state.privacyMode),
                            fraction = amt / maxCat,
                            barColor = c,
                            barHeight = 14.dp,
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 5: CREDIT (Empty placeholder for now)
// =========================================================================

@Composable
private fun CreditTabContent() {
    WalletDashboardCard(
        title = "Credit",
        subtitle = "Credit limits & debt tracking",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CreditCard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = "Credit analytics coming soon",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// =========================================================================
// TAB 6: REPORTS (Cash Flow Table | Income & Expenses Book in EUR)
// =========================================================================

@Composable
private fun ReportsTabContent(
    state: WalletUiState,
    onOpenCategoryRecords: (Long?) -> Unit,
) {
    val catById = remember(state.categories) { state.categories.associateBy { it.id } }
    val neutralCatIds = remember(state.categories) {
        state.categories
            .filter {
                it.role == CategoryRole.NEUTRAL ||
                    it.editName.equals("Transfer", ignoreCase = true) ||
                    it.editName.equals("Transfer, withdraw", ignoreCase = true)
            }
            .map { it.id }
            .toSet()
    }
    val nonTransfer = remember(state.bookings, neutralCatIds) {
        state.bookings.filter { b ->
            (b.categoryId == null || b.categoryId !in neutralCatIds) &&
                !b.counterparty.startsWith("Transfer → ") &&
                !b.counterparty.startsWith("Transfer ← ")
        }
    }
    val incomeCount = nonTransfer.count { it.amountCents > 0L }
    val expenseCount = nonTransfer.count { it.amountCents < 0L }
    val daySpan = state.dayBalances.size.coerceAtLeast(1)
    val incAvgDay = state.periodIncomeCents / daySpan
    val expAvgDay = state.periodExpenseCents / daySpan
    val incAvgRec = if (incomeCount > 0) state.periodIncomeCents / incomeCount else 0L
    val expAvgRec = if (expenseCount > 0) state.periodExpenseCents / expenseCount else 0L
    val net = state.periodIncomeCents - state.periodExpenseCents

    // Income grouped by top-level category
    val incomeByCat = remember(nonTransfer, catById) {
        nonTransfer.filter { it.amountCents > 0L }
            .groupBy { b ->
                var cur = b.categoryId
                val seen = HashSet<Long>()
                while (cur != null && seen.add(cur)) {
                    val p = catById[cur]?.parentId ?: break
                    if (catById[p] == null) break
                    cur = p
                }
                cur
            }
            .entries
            .map { (cid, list) ->
                val c = cid?.let { catById[it] }
                Triple(cid, c?.editName?.ifBlank { c.name } ?: "Unknown Income", list.sumOf { it.amountCents })
            }
            .sortedByDescending { it.third }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Card 1: Cash Flow Table
        WalletDashboardCard(
            title = "Cash Flow Table",
            subtitle = "Am I spending too much?",
        ) {
            Text(state.activePeriodLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            TableRow("Quick overview", "Income", "Expenses", isHeader = true)
            TableRow("Count", "$incomeCount", "$expenseCount", striped = true)
            TableRow(
                "Average (Day)",
                formatMoney(incAvgDay, state.primaryCurrency, state.privacyMode),
                formatMoney(-expAvgDay, state.primaryCurrency, state.privacyMode),
            )
            TableRow(
                "Average (Record)",
                formatMoney(incAvgRec, state.primaryCurrency, state.privacyMode),
                formatMoney(-expAvgRec, state.primaryCurrency, state.privacyMode),
                striped = true,
            )
            TableRow(
                "Total",
                formatMoney(state.periodIncomeCents, state.primaryCurrency, state.privacyMode),
                formatMoney(-state.periodExpenseCents, state.primaryCurrency, state.privacyMode),
                boldValues = true,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Cash flow", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = formatMoney(net, state.primaryCurrency, state.privacyMode, showPlus = true),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (net >= 0) WalletIncomeGreen else WalletExpenseRed,
                )
            }
        }

        // Card 2: Income & Expenses Book in EUR
        WalletDashboardCard(
            title = "Income & Expenses Book in ${state.primaryCurrency}",
            subtitle = "Want to see where your money goes?",
        ) {
            Text(state.activePeriodLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = formatMoney(net, state.primaryCurrency, state.privacyMode, showPlus = true),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))

            // Income section
            BookSectionHeader("Income", formatMoney(state.periodIncomeCents, state.primaryCurrency, state.privacyMode), WalletIncomeGreen)
            incomeByCat.forEach { (cid, name, amt) ->
                val c = cid?.let { catById[it] }
                BookCategoryRow(
                    name = name,
                    amountText = formatMoney(amt, state.primaryCurrency, state.privacyMode),
                    color = parseHexColor(c?.colorHex, WalletAmber),
                    symbol = c?.sfSymbol ?: "",
                    onClick = { onOpenCategoryRecords(cid) },
                )
            }

            Spacer(Modifier.height(12.dp))

            // Expenses section
            BookSectionHeader("Expenses", formatMoney(-state.periodExpenseCents, state.primaryCurrency, state.privacyMode), WalletExpenseRed)
            state.spendingByCategory.forEach { cat ->
                BookCategoryRow(
                    name = cat.name,
                    amountText = formatMoney(-cat.amountCents, state.primaryCurrency, state.privacyMode),
                    color = parseHexColor(cat.colorHex, WalletTransferBlue),
                    symbol = cat.symbol,
                    onClick = { onOpenCategoryRecords(cat.categoryId) },
                )
            }
        }
    }
}

@Composable
private fun TableRow(
    col1: String,
    col2: String,
    col3: String,
    isHeader: Boolean = false,
    striped: Boolean = false,
    boldValues: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (striped) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = col1,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
            color = if (isHeader) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.2f),
        )
        Text(
            text = col2,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader || boldValues) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = col3,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader || boldValues) FontWeight.Bold else FontWeight.Medium,
            color = WalletExpenseRed,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BookSectionHeader(title: String, totalText: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(totalText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun BookCategoryRow(
    name: String,
    amountText: String,
    color: Color,
    symbol: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(symbol, name),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = amountText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

// =========================================================================
// TAB 7: ASSETS (Financial Assets —)
// =========================================================================

@Composable
private fun AssetsTabContent(state: WalletUiState) {
    val investmentAccounts = remember(state.accounts) {
        state.accounts.filter { it.kind == AccountKind.BROKERAGE || it.kind == AccountKind.TIME_DEPOSIT }
            .sortedByDescending { it.balanceCents }
    }
    val otherAccounts = remember(state.accounts) {
        state.accounts.filter { it.kind != AccountKind.BROKERAGE && it.kind != AccountKind.TIME_DEPOSIT }
            .sortedByDescending { it.balanceCents }
    }
    val totalAssets = state.accounts.filter { it.inTotal }.sumOf { it.balanceCents }.coerceAtLeast(0L)
    val totalInvestments = investmentAccounts.filter { it.inTotal }.sumOf { it.balanceCents }.coerceAtLeast(0L)
    val totalOther = otherAccounts.filter { it.inTotal }.sumOf { it.balanceCents }.coerceAtLeast(0L)
    val investedPct = if (totalAssets > 0L) ((totalInvestments.toDouble() / totalAssets.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0
    val otherPct = if (totalAssets > 0L) ((totalOther.toDouble() / totalAssets.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0

    WalletDashboardCard(
        title = "Financial Assets",
        subtitle = "What percentage of my financial assets are invested?",
    ) {
        Text("TODAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val ringColor = Color(0xFF9CCC65)
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val inset = stroke / 2f
                    val sz = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = sz,
                        style = Stroke(width = stroke),
                    )
                    if (investedPct > 0) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (investedPct / 100f) * 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                        )
                    }
                }
                Text("$investedPct%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ringColor)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    Text("Total financial assets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(totalAssets, state.primaryCurrency, state.privacyMode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("Investments", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(totalInvestments, state.primaryCurrency, state.privacyMode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        AssetGroupRow("INVESTMENTS", formatMoney(totalInvestments, state.primaryCurrency, state.privacyMode), "$investedPct%", WalletIncomeGreen, isHeader = true)
        investmentAccounts.forEach { acc ->
            val pct = if (totalAssets > 0L) ((acc.balanceCents.toDouble() / totalAssets.toDouble()) * 100.0).toInt() else 0
            AssetGroupRow(
                label = acc.name,
                amountText = formatMoney(acc.balanceCents, acc.currency, state.privacyMode),
                badgeText = "$pct%",
                badgeColor = if (pct > 0) WalletIncomeGreen else MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))
        AssetGroupRow("OTHER FINANCIAL ASSETS", formatMoney(totalOther, state.primaryCurrency, state.privacyMode), "$otherPct%", WalletIncomeGreen, isHeader = true)
        otherAccounts.forEach { acc ->
            val pct = if (totalAssets > 0L) ((acc.balanceCents.toDouble() / totalAssets.toDouble()) * 100.0).toInt() else 0
            AssetGroupRow(
                label = acc.name,
                amountText = formatMoney(acc.balanceCents, acc.currency, state.privacyMode),
                badgeText = "$pct%",
                badgeColor = when {
                    acc.balanceCents < 0L -> WalletExpenseRed
                    pct > 0 -> WalletIncomeGreen
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            )
        }
    }
}

@Composable
private fun AssetGroupRow(
    label: String,
    amountText: String,
    badgeText: String,
    badgeColor: Color,
    isHeader: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isHeader) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (isHeader) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = amountText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(10.dp))
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = badgeColor,
            modifier = Modifier.width(52.dp),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (badgeColor == MaterialTheme.colorScheme.surfaceVariant) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }
    }
    if (!isHeader) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
}

@Composable
private fun LegendSquare(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
