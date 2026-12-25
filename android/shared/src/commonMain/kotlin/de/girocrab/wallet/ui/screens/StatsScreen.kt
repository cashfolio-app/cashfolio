package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.model.ActiveFilter
import de.girocrab.wallet.model.CategorySpending
import de.girocrab.wallet.model.FilterTemplate
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.label
import de.girocrab.wallet.platform.shortName
import de.girocrab.wallet.platform.isGerman
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.BalanceTrendChart
import de.girocrab.wallet.ui.components.CashFlowTrendChart
import de.girocrab.wallet.ui.components.ColumnTrackBarChart
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountKindIcon
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.components.withDistinctColors
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.datetime.Month

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: WalletUiState,
    onSelectStatsTab: (StatsTab) -> Unit,
    onBookingClick: (Booking) -> Unit = {},
    onOpenCategory: (Long?) -> Unit = {},
    onOpenCategoryRecords: (Long?) -> Unit = {},
    onApplyTemplate: (FilterTemplate?) -> Unit = {},
    onClearAllFilters: () -> Unit = {},
    onRemoveFilter: (ActiveFilter) -> Unit = {},
) {
    val tabs = StatsTab.entries
    val selectedIdx = tabs.indexOf(state.selectedStatsTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = selectedIdx) { tabs.size }
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedIdx) {
        if (pagerState.currentPage != selectedIdx) pagerState.animateScrollToPage(selectedIdx)
    }
    LaunchedEffect(pagerState.settledPage) {
        val swipedTab = tabs[pagerState.settledPage]
        if (swipedTab != state.selectedStatsTab) onSelectStatsTab(swipedTab)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            tabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = pagerState.currentPage == idx,
                    onClick = {
                        onSelectStatsTab(tab)
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                )
            }
        }
        FilterChipsBar(
            state = state,
            forRecords = false,
            onApplyTemplate = onApplyTemplate,
            onClearAllFilters = onClearAllFilters,
            onRemoveFilter = onRemoveFilter,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
        )
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 88.dp),
            ) {
                item {
                    when (tabs[page]) {
                        StatsTab.SPENDING -> SpendingTab(state, onBookingClick, onOpenCategory, onOpenCategoryRecords)
                        StatsTab.IN_AND_OUT -> InAndOutTab(state, onOpenCategoryRecords)
                        StatsTab.NET_WORTH -> NetWorthTab(state)
                    }
                }
            }
        }
    }
}

// ---- Spending -----------------------------------------------------------------------------------

@Composable
private fun SpendingTab(
    state: WalletUiState,
    onBookingClick: (Booking) -> Unit,
    onOpenCategory: (Long?) -> Unit,
    onOpenCategoryRecords: (Long?) -> Unit,
) {
    val catById = remember(state.categories) { state.categories.associateBy { it.id } }
    val splitLinks = remember(state.splitTransferLinks) { state.splitTransferLinks.associateBy { it.splitUuid } }
    val expenses = remember(state.bookings, state.categories) { withoutTransfers(state).filter { it.amountCents < 0L } }

    var byLabel by remember { mutableStateOf(false) }
    val openCategoryId = state.statsCategoryId
    val openCategory = openCategoryId?.let { catById[it] }

    fun isIn(categoryId: Long?, ancestorId: Long): Boolean {
        val seen = HashSet<Long>()
        var current = categoryId
        while (current != null && seen.add(current)) {
            if (current == ancestorId) return true
            current = catById[current]?.parentId
        }
        return false
    }

    val items = remember(expenses, state.spendingByCategory, state.splitsByBookingId, splitLinks, catById, byLabel, openCategoryId) {
        val openId = openCategoryId
        when {
            byLabel -> spendingByLabel(state, expenses)
            openId == null -> state.spendingByCategory
            else -> {
                val sums = mutableMapOf<Long, Long>()
                for (b in expenses) {
                    val parts = state.splitsByBookingId[b.id].orEmpty()
                        .filter { it.amountCents < 0L && it.uuid !in splitLinks && !it.note.startsWith("⇄") }
                    val amounts = if (b.splitCount > 0u) parts.map { it.categoryId to it.amountCents } else listOf(b.categoryId to b.amountCents)
                    for ((id, cents) in amounts) if (id != null && isIn(id, openId)) sums[id] = (sums[id] ?: 0L) + abs(cents)
                }
                val total = sums.values.sum().coerceAtLeast(1L)
                sums.entries.sortedByDescending { it.value }.map { (id, cents) ->
                    val c = catById.getValue(id)
                    val name = c.label
                    CategorySpending(id, if (id == openId) tr("$name (general)", "$name (allgemein)") else name, c.colorHex, c.sfSymbol, cents, cents.toFloat() / total)
                }.withDistinctColors()
            }
        }
    }
    val total = if (byLabel) expenses.sumOf { -it.amountCents } else items.sumOf { it.amountCents }

    /** Opens the subcategories, or the records if there are none. */
    fun openItem(item: CategorySpending): (() -> Unit)? {
        val id = item.categoryId
        return when {
            byLabel || id == null -> null
            openCategoryId == null && state.categories.any { it.parentId == id } -> ({ onOpenCategory(id) })
            else -> ({ onOpenCategoryRecords(id) })
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WalletDashboardCard(
            title = openCategory?.label ?: tr("Spent", "Ausgegeben"),
            subtitle = state.activePeriodLabel,
            trailing = if (openCategoryId == null) null else {
                {
                    TextButton(onClick = { onOpenCategory(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("All categories", "Alle Kategorien"))
                    }
                }
            },
        ) {
            BigAmount(formatMoney(total, state.primaryCurrency, state.privacyMode))
            if (openCategoryId == null && !byLabel) SpendingChange(total, state)
            if (openCategoryId == null) {
                Spacer(Modifier.height(12.dp))
                WalletSegmentedToggle(
                    options = listOf(tr("By category", "Nach Kategorie"), tr("By label", "Nach Label")),
                    selectedIndex = if (byLabel) 1 else 0,
                    onSelect = { byLabel = it == 1 },
                )
            }
            Spacer(Modifier.height(14.dp))
            if (items.isEmpty()) {
                Hint(tr("Nothing spent in this period.", "In diesem Zeitraum nichts ausgegeben."))
            } else {
                // Records can carry several labels, so labels don't add up to a whole
                if (!byLabel) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                        SpendingDonutChart(
                            items = items,
                            totalCents = total,
                            currency = state.primaryCurrency,
                            privacyMode = state.privacyMode,
                            size = 196.dp,
                            strokeWidth = 28.dp,
                            centerLabel = openCategory?.label ?: tr("Spent", "Ausgegeben"),
                            onSliceClick = { slice -> openItem(slice)?.invoke() },
                            onCenterClick = { onOpenCategory(null) },
                        )
                    }
                }
                items.forEach { item ->
                    AmountRow(
                        name = item.name,
                        detail = percent(item.amountCents, total),
                        amount = formatMoney(item.amountCents, state.primaryCurrency, state.privacyMode),
                        color = parseHexColor(item.colorHex),
                        icon = if (byLabel) null else categoryIcon(item.symbol, item.name),
                        onClick = openItem(item),
                    )
                }
                if (openCategoryId != null) {
                    TextButton(onClick = { onOpenCategoryRecords(openCategoryId) }) { Text(tr("See all records", "Alle Buchungen ansehen")) }
                }
            }
        }

        val months = remember(expenses, openCategoryId, catById) {
            expenses.filter { openCategoryId == null || isIn(it.categoryId, openCategoryId) }
                .groupBy { it.bookingDate.take(7) }.entries.sortedBy { it.key }
                .map { (month, list) -> monthLabel(month) to list.sumOf { abs(it.amountCents) } }
        }
        if (months.size > 2) {
            WalletDashboardCard(title = tr("Month by month", "Monat für Monat")) {
                ColumnTrackBarChart(
                    bars = months, barColor = WalletEmerald, privacyMode = state.privacyMode,
                    currency = state.primaryCurrency, chartHeight = 96.dp,
                )
            }
        }

        if (openCategoryId == null && state.spendingNature.totalCents > 0L) NeedsAndWantsCard(state)

        val biggest = remember(expenses, openCategoryId, catById) {
            expenses.filter { openCategoryId == null || isIn(it.categoryId, openCategoryId) }.sortedBy { it.amountCents }.take(5)
        }
        if (biggest.isNotEmpty()) {
            WalletDashboardCard(title = tr("Biggest expenses", "Größte Ausgaben")) {
                val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
                biggest.forEachIndexed { idx, b ->
                    RecordRow(
                        booking = b,
                        splits = state.splitsByBookingId[b.id].orEmpty(),
                        categoriesById = catById,
                        splitLinksByUuid = splitLinks,
                        accountsById = accountsById,
                        privacyMode = state.privacyMode,
                        showDate = true,
                        onClick = { onBookingClick(b) },
                    )
                    if (idx < biggest.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun NeedsAndWantsCard(state: WalletUiState, onClick: (() -> Unit)? = null) {
    val split = state.spendingNature
    WalletDashboardCard(title = tr("Essentials and extras", "Notwendiges und Extras"), subtitle = tr("${state.activePeriodLabel}, estimated from your categories", "${state.activePeriodLabel}, anhand deiner Kategorien geschätzt"), onClick = onClick) {
        val rows = listOf(
            Triple(tr("Essentials", "Notwendiges"), split.needsCents, WalletTransferBlue),
            Triple("Extras", split.wantsCents, WalletAmber),
            Triple(tr("Put aside", "Zurückgelegt"), split.savingsCents, WalletEmerald),
        ).filter { it.second > 0L }
        ShareBar(rows.map { it.third to it.second })
        Spacer(Modifier.height(8.dp))
        rows.forEach { (name, cents, color) ->
            AmountRow(name, percent(cents, split.totalCents), formatMoney(cents, state.primaryCurrency, state.privacyMode), color)
        }
    }
}

private fun spendingByLabel(state: WalletUiState, expenses: List<Booking>): List<CategorySpending> {
    val tagById = (state.tags + state.archivedTags).associateBy { it.id }
    val total = expenses.sumOf { -it.amountCents }.coerceAtLeast(1L)
    return expenses.flatMap { b -> (b.tags.map { it.id as Long? }.ifEmpty { listOf(null) }).map { it to b } }
        .groupBy({ it.first }, { it.second })
        .map { (id, list) ->
            val tag = id?.let { tagById[it] }
            val cents = list.sumOf { -it.amountCents }
            CategorySpending(id, tag?.name ?: tr("No label", "Ohne Label"), tag?.colorHex?.ifBlank { null } ?: "#8B8F94", "", cents, cents.toFloat() / total)
        }
        .sortedByDescending { it.amountCents }
}

// ---- In & out -----------------------------------------------------------------------------------

@Composable
private fun InAndOutTab(state: WalletUiState, onOpenCategoryRecords: (Long?) -> Unit) {
    val income = state.periodIncomeCents
    val spent = state.periodExpenseCents
    val left = income - spent
    var addUp by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WalletDashboardCard(title = if (left >= 0L) tr("Left over", "Übrig") else tr("Overspent", "Zu viel ausgegeben"), subtitle = state.activePeriodLabel) {
            BigAmount(formatMoney(abs(left), state.primaryCurrency, state.privacyMode), if (left >= 0L) WalletIncomeGreen else WalletExpenseRed)
            if (income > 0L) {
                Hint(if (left >= 0L) tr("You kept ${percent(left, income)} of your income.", "Du hast ${percent(left, income)} deiner Einnahmen behalten.") else tr("You spent ${percent(-left, income)} more than you earned.", "Du hast ${percent(-left, income)} mehr ausgegeben als eingenommen."))
            }
            Spacer(Modifier.height(12.dp))
            InOutBars(state)
            if (state.dayBalances.size > 1) {
                Spacer(Modifier.height(10.dp))
                Hint(tr("On average ${formatMoney(spent / state.dayBalances.size, state.primaryCurrency, state.privacyMode)} spent per day.", "Im Schnitt ${formatMoney(spent / state.dayBalances.size, state.primaryCurrency, state.privacyMode)} Ausgaben pro Tag."))
            }
        }
        PeriodComparisonCard(state)
        if (state.cashflow.size > 1) {
            WalletDashboardCard(title = tr("Month by month", "Monat für Monat")) {
                WalletSegmentedToggle(options = listOf(tr("Each month", "Pro Monat"), tr("Added up", "Aufsummiert")), selectedIndex = addUp, onSelect = { addUp = it })
                Spacer(Modifier.height(12.dp))
                CashFlowTrendChart(
                    periods = state.cashflow, cumulative = addUp == 1, privacyMode = state.privacyMode,
                    currency = state.primaryCurrency, chartHeight = 168.dp,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (addUp == 0) {
                        LegendDot(tr("In", "Einnahmen"), WalletIncomeGreen)
                        LegendDot(tr("Out", "Ausgaben"), WalletExpenseRed)
                    }
                    LegendDot(tr("Left over", "Übrig"), MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        val catById = remember(state.categories) { state.categories.associateBy { it.id } }
        val sources = remember(state.bookings, catById) {
            withoutTransfers(state).filter { it.amountCents > 0L }
                .groupBy { it.categoryId }
                .map { (id, list) -> id?.let { catById[it] } to list.sumOf { it.amountCents } }
                .sortedByDescending { it.second }
        }
        if (sources.isNotEmpty()) {
            WalletDashboardCard(title = tr("Income sources", "Woher dein Geld kommt")) {
                sources.forEach { (category: Category?, cents) ->
                    val name = category?.label ?: tr("Uncategorized", "Ohne Kategorie")
                    AmountRow(
                        name = name,
                        detail = percent(cents, sources.sumOf { it.second }),
                        amount = formatMoney(cents, state.primaryCurrency, state.privacyMode),
                        color = parseHexColor(category?.colorHex, Color(0xFF8B8F94)),
                        icon = categoryIcon(category?.sfSymbol, name),
                        onClick = category?.let { { onOpenCategoryRecords(it.id) } },
                    )
                }
            }
        }
    }
}

/** Income and spending of the period as two bars on the same scale. */
@Composable
internal fun InOutBars(state: WalletUiState) {
    val max = maxOf(state.periodIncomeCents, state.periodExpenseCents, 1L)
    listOf(
        Triple(tr("In", "Einnahmen"), state.periodIncomeCents, WalletIncomeGreen),
        Triple(tr("Out", "Ausgaben"), state.periodExpenseCents, WalletExpenseRed),
    ).forEach { (label, cents, color) ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(if (isGerman) 80.dp else 36.dp), maxLines = 1)
            Box(
                Modifier.weight(1f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(Modifier.fillMaxWidth(cents.toFloat() / max).fillMaxHeight().clip(CircleShape).background(color))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                formatMoney(cents, state.primaryCurrency, state.privacyMode),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// ---- Net worth ----------------------------------------------------------------------------------

@Composable
private fun NetWorthTab(state: WalletUiState) {
    // Same rule as the total: accounts the user excluded don't count here either
    val shown = state.accounts.filter { state.selectedAccountIds.isEmpty() || it.id in state.selectedAccountIds }
    val counted = shown.filter { it.inTotal }
    val owned = counted.filter { it.balanceCents > 0L }
    val owed = counted.filter { it.balanceCents < 0L }.sortedBy { it.balanceCents }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WalletDashboardCard(title = tr("Net worth", "Vermögen"), subtitle = state.activePeriodLabel) { NetWorthTrend(state, 176) }

        if (owned.isNotEmpty()) {
            val total = owned.sumOf { it.balanceCents }
            WalletDashboardCard(title = tr("What you own", "Was du hast"), trailing = { CardTotal(total, state) }) {
                val groups = owned.groupBy { groupName(it.kind) }.entries.sortedByDescending { g -> g.value.sumOf { it.balanceCents } }
                ShareBar(groups.map { groupColor(it.key) to it.value.sumOf { a -> a.balanceCents } })
                groups.forEach { (group, accounts) ->
                    val sum = accounts.sumOf { it.balanceCents }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot(group, groupColor(group))
                        Spacer(Modifier.weight(1f))
                        Text(percent(sum, total), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    accounts.sortedByDescending { it.balanceCents }.forEach { AccountAmountRow(it, state) }
                }
            }
        }
        if (owed.isNotEmpty()) {
            WalletDashboardCard(title = tr("What you owe", "Was du schuldest"), trailing = { CardTotal(owed.sumOf { it.balanceCents }, state) }) {
                owed.forEach { AccountAmountRow(it, state) }
            }
        }
        val byCurrency = counted.groupBy { it.currency.ifBlank { state.primaryCurrency } }
            .mapValues { (_, accounts) -> accounts.sumOf { it.balanceCents } }
        if (byCurrency.size > 1) {
            WalletDashboardCard(title = tr("By currency", "Nach Währung")) {
                val colors = listOf(WalletEmerald, WalletTransferBlue, WalletAmber, Color(0xFF7E57C2), Color(0xFF00ACC1))
                byCurrency.entries.sortedByDescending { it.key == state.primaryCurrency }.forEachIndexed { idx, (currency, cents) ->
                    AmountRow(currency, "", formatMoney(cents, currency, state.privacyMode), colors[idx % colors.size])
                }
            }
        }
        val left = shown.size - counted.size
        if (left > 0) Hint(if (left == 1) tr("1 account isn't counted in your total.", "1 Konto zählt nicht zur Gesamtsumme.") else tr("$left accounts aren't counted in your total.", "$left Konten zählen nicht zur Gesamtsumme."))
    }
}

/** Current total, its change over the period and the curve. */
@Composable
internal fun NetWorthTrend(state: WalletUiState, chartHeight: Int) {
    val days = remember(state.dayBalances) { state.dayBalances.sortedBy { it.date } }
    val end = days.lastOrNull()?.balanceCents ?: state.totalBalanceCents
    BigAmount(formatMoney(end, state.primaryCurrency, state.privacyMode))
    if (days.size > 1) {
        val change = end - days.first().balanceCents
        Text(
            text = tr("${formatMoney(change, state.primaryCurrency, state.privacyMode, showPlus = true)} in this period", "${formatMoney(change, state.primaryCurrency, state.privacyMode, showPlus = true)} in diesem Zeitraum"),
            style = MaterialTheme.typography.bodyMedium,
            color = if (change >= 0L) WalletIncomeGreen else WalletExpenseRed,
        )
    }
    Spacer(Modifier.height(10.dp))
    BalanceTrendChart(
        points = state.dayBalances, privacyMode = state.privacyMode, currency = state.primaryCurrency,
        lineColor = WalletEmerald, chartHeight = chartHeight.dp,
    )
}

@Composable
private fun AccountAmountRow(account: Account, state: WalletUiState) {
    AmountRow(
        name = account.name,
        detail = "",
        amount = formatMoney(account.balanceCents, account.currency, state.privacyMode),
        color = accountTileColor(account, state.accounts.indexOf(account).coerceAtLeast(0)),
        icon = accountKindIcon(account.kind),
    )
}

private fun groupName(kind: AccountKind) = when (kind) {
    AccountKind.BROKERAGE, AccountKind.TIME_DEPOSIT -> tr("Invested", "Angelegt")
    AccountKind.SAVINGS, AccountKind.BUILDING_SAVINGS -> tr("Savings", "Erspartes")
    else -> tr("Everyday money", "Konten und Bargeld")
}

private fun groupColor(group: String) = when (group) {
    tr("Invested", "Angelegt") -> WalletTransferBlue
    tr("Savings", "Erspartes") -> WalletEmerald
    else -> WalletAmber
}

// ---- Shared parts -------------------------------------------------------------------------------

private fun withoutTransfers(state: WalletUiState): List<Booking> {
    val neutral = state.categories.filter { it.effectiveRole == CategoryRole.NEUTRAL }.map { it.id }.toSet()
    return state.bookings.filter {
        it.categoryId !in neutral && !it.counterparty.startsWith("Transfer → ") && !it.counterparty.startsWith("Transfer ← ")
    }
}

internal fun percent(part: Long, whole: Long): String {
    if (whole <= 0L) return "0 %"
    val value = part * 100.0 / whole
    return if (part > 0L && value < 1.0) "< 1 %" else "${kotlin.math.round(value).toInt()} %"
}

private fun monthLabel(yearMonth: String): String =
    yearMonth.takeLast(2).toIntOrNull()?.takeIf { it in 1..12 }?.let { "${Month(it).shortName} ${yearMonth.take(4)}" } ?: yearMonth

@Composable
internal fun BigAmount(text: String, color: Color = MaterialTheme.colorScheme.onSurface) =
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)

@Composable
private fun CardTotal(cents: Long, state: WalletUiState) =
    Text(formatMoney(cents, state.primaryCurrency, state.privacyMode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
internal fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** How much more or less was spent than in the period before, if there was one. */
@Composable
internal fun SpendingChange(spentCents: Long, state: WalletUiState) {
    val previous = state.periodComparison.expenses.previousTotalCents
    if (previous > 0L) ChangeSentence(spentCents - previous, state, moreIsGood = false)
}

@Composable
private fun ChangeSentence(change: Long, state: WalletUiState, moreIsGood: Boolean) {
    val amount = formatMoney(abs(change), state.primaryCurrency, state.privacyMode)
    Text(
        text = when {
            change == 0L -> tr("Same as the period before", "Genauso viel wie im Zeitraum davor")
            change > 0L -> tr("$amount more than the period before", "$amount mehr als im Zeitraum davor")
            else -> tr("$amount less than the period before", "$amount weniger als im Zeitraum davor")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = when {
            change == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
            (change > 0L) == moreIsGood -> WalletIncomeGreen
            else -> WalletExpenseRed
        },
    )
}

/** One bar split by share. */
@Composable
internal fun ShareBar(parts: List<Pair<Color, Long>>) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1L).toFloat()
    Row(
        modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.filter { it.second > 0L }.forEach { (color, cents) ->
            Box(Modifier.weight((cents / total).coerceAtLeast(0.008f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
internal fun AmountRow(
    name: String,
    detail: String,
    amount: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
        } else {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClick != null) {
            Icon(
                Icons.Rounded.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
