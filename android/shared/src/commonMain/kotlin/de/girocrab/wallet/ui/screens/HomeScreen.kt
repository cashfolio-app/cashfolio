package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.BankConnection
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.model.ComparisonMetric
import de.girocrab.wallet.model.SplitTransferLink
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.model.label
import de.girocrab.wallet.model.recordLabel
import de.girocrab.wallet.platform.nowMillis
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.sync.AutoSyncStatus
import de.girocrab.wallet.ui.components.ComparisonBefore
import de.girocrab.wallet.ui.components.ComparisonNow
import de.girocrab.wallet.ui.components.ComparisonYearAgo
import de.girocrab.wallet.ui.components.PeriodComparisonChart
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.formatShortDate
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue

@Composable
fun HomeScreen(
    state: WalletUiState,
    onSelectSingleAccount: (Long) -> Unit,
    onToggleAccount: (Long) -> Unit,
    onClearAccounts: () -> Unit,
    onAddAccountClick: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenPlanning: () -> Unit,
    onOpenBudgetDetail: (de.girocrab.wallet.model.WalletBudgetStatus) -> Unit,
    onOpenStatsTab: (StatsTab) -> Unit,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
    onEditAccountClick: (Account) -> Unit,
    onManageAccountsClick: () -> Unit,
    onFixBackup: () -> Unit,
    onSyncBank: (BankConnection) -> Unit,
    onRefreshPrices: () -> Unit,
    onOpenPortfolio: (Account) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val waitingBank = state.bankWaitingForUser(nowMillis() / 1000L)
        if (waitingBank != null) {
            item {
                NoticeCard(
                    icon = Icons.Rounded.Key,
                    title = tr("${waitingBank.displayName} needs you", "${waitingBank.displayName} braucht dich"),
                    text = tr("Tap to get new bookings. You may have to approve it.", "Tippe, um neue Buchungen zu holen. Vielleicht musst du das freigeben."),
                    onClick = { onSyncBank(waitingBank) },
                )
            }
        }
        if (state.autoBackup?.overdue == true) {
            item {
                NoticeCard(
                    icon = Icons.Rounded.CloudOff,
                    title = tr("Your backup is not working", "Dein Backup klappt nicht"),
                    text = tr("Tap to choose the folder again in the settings.", "Tippe, um den Ordner in den Einstellungen neu zu wählen."),
                    onClick = onFixBackup,
                )
            }
        }

        // Accounts come first: they filter everything below and must not move when tapped
        item {
            AccountsCard(
                state = state,
                onSelect = onSelectSingleAccount,
                onToggle = onToggleAccount,
                onClear = onClearAccounts,
                onAdd = onAddAccountClick,
                onEdit = onEditAccountClick,
                onManage = onManageAccountsClick,
                onOpenRecords = onOpenRecords,
            )
        }

        // Only when an investment account is selected
        val investmentAccount = state.accounts.firstOrNull {
            it.id in state.selectedAccountIds &&
                (it.kind == de.girocrab.wallet.core.AccountKind.TIME_DEPOSIT || it.kind == de.girocrab.wallet.core.AccountKind.BROKERAGE)
        }
        if (investmentAccount != null) {
            val visiblePositions = state.trackedPositions.filter { it.accountId in state.selectedAccountIds }
            val availCash = state.investmentCashByAccount
                .filterKeys { it in state.selectedAccountIds }
                .values
                .sum()
            item {
                PortfolioOverviewCard(
                    positions = visiblePositions,
                    availableCashCents = availCash,
                    currency = investmentAccount.currency,
                    privacyMode = state.privacyMode,
                    isRefreshing = state.isRefreshingPrices,
                    onRefreshPrices = onRefreshPrices,
                    onManagePositions = { onOpenPortfolio(investmentAccount) },
                )
            }
        }

        item {
            val one = state.selectedAccountIds.singleOrNull()?.let { id -> state.accounts.firstOrNull { it.id == id } }
            WalletDashboardCard(
                title = one?.name ?: if (state.selectedAccountIds.isEmpty()) tr("Net worth", "Vermögen") else tr("${state.selectedAccountIds.size} accounts", "${state.selectedAccountIds.size} Konten"),
                subtitle = state.activePeriodLabel,
                onClick = { onOpenStatsTab(StatsTab.NET_WORTH) },
            ) { NetWorthTrend(state, 112) }
        }

        if (state.spendingByCategory.isNotEmpty()) {
            item {
                WalletDashboardCard(
                    title = tr("Spending", "Ausgaben"),
                    subtitle = state.activePeriodLabel,
                    onClick = { onOpenStatsTab(StatsTab.SPENDING) },
                ) {
                    val total = state.spendingByCategory.sumOf { it.amountCents }
                    SpendingChange(total, state)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SpendingDonutChart(
                            items = state.spendingByCategory,
                            totalCents = total,
                            currency = state.primaryCurrency,
                            privacyMode = state.privacyMode,
                            size = 142.dp,
                            strokeWidth = 20.dp,
                            centerLabel = tr("Spent", "Ausgegeben"),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.spendingByCategory.take(5).forEach { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(parseHexColor(item.colorHex)))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        percent(item.amountCents, total),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.walletBudgets.isNotEmpty()) {
            item {
                BudgetsPreviewCard(
                    state = state,
                    onClick = onOpenPlanning,
                    onBudgetClick = onOpenBudgetDetail,
                )
            }
        }

        item {
            PeriodComparisonCard(state, startWith = ComparisonMetric.EXPENSES, onClick = { onOpenStatsTab(StatsTab.IN_AND_OUT) })
        }

        if (state.spendingNature.totalCents > 0L) {
            item { NeedsAndWantsCard(state, onClick = { onOpenStatsTab(StatsTab.SPENDING) }) }
        }

        if (state.plannedPayments.isNotEmpty()) {
            item {
                WalletDashboardCard(title = tr("Coming up", "Demnächst"), onClick = onOpenPlanning) {
                    state.plannedPayments.sortedBy { it.date }.take(3).forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formatShortDate(p.date),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(92.dp),
                            )
                            Text(
                                recordLabel(p.counterparty.ifBlank { p.purpose }),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatMoney(p.amountCents, state.primaryCurrency, state.privacyMode, showPlus = true),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (p.amountCents >= 0L) WalletIncomeGreen else WalletExpenseRed,
                            )
                        }
                    }
                }
            }
        }

        item {
            val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
            val splitLinksByUuid = remember(state.splitTransferLinks) { state.splitTransferLinks.associateBy { it.splitUuid } }
            val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
            LastRecordsCard(
                bookings = state.bookings.take(5),
                splitsByBookingId = state.splitsByBookingId,
                categoriesById = categoriesById,
                splitLinksByUuid = splitLinksByUuid,
                accountsById = accountsById,
                privacyMode = state.privacyMode,
                onShowMore = onOpenRecords,
                onBookingClick = onBookingClick,
                onCategoryIconClick = onCategoryIconClick,
            )
        }
    }
}

@Composable
fun PeriodComparisonCard(
    state: WalletUiState,
    startWith: ComparisonMetric = ComparisonMetric.CASH_FLOW,
    onClick: (() -> Unit)? = null,
) {
    var metric by remember { mutableStateOf(startWith) }
    // Without records from a year ago there is nothing to compare with
    val hasLastYear = state.periodComparison.run { income.lastYearTotalCents != 0L || expenses.lastYearTotalCents != 0L }
    val series = state.periodComparison.forMetric(metric).let { if (hasLastYear) it else it.copy(lastYearCumulative = emptyList()) }

    WalletDashboardCard(
        title = tr("Compared with before", "Im Vergleich"),
        subtitle = state.activePeriodLabel,
        onClick = onClick,
    ) {
        WalletSegmentedToggle(
            options = ComparisonMetric.entries.map { it.label },
            selectedIndex = ComparisonMetric.entries.indexOf(metric).coerceAtLeast(0),
            onSelect = { idx -> metric = ComparisonMetric.entries[idx] },
        )

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ComparisonLegendItem(tr("Now", "Jetzt"), series.currentTotalCents, ComparisonNow, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
            ComparisonLegendItem(tr("Before", "Davor"), series.previousTotalCents, ComparisonBefore, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
            if (hasLastYear) ComparisonLegendItem(tr("A year ago", "Vor einem Jahr"), series.lastYearTotalCents, ComparisonYearAgo, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
        }

        Spacer(Modifier.height(8.dp))
        PeriodComparisonChart(
            series = series,
            privacyMode = state.privacyMode,
            currency = state.primaryCurrency,
            startDateIso = state.periodComparison.startDateIso,
            midDateIso = state.periodComparison.midDateIso,
            endDateIso = state.periodComparison.endDateIso,
        )
    }
}

@Composable
private fun ComparisonLegendItem(
    label: String,
    cents: Long,
    color: Color,
    currency: String,
    privacyMode: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = formatMoney(cents, currency, privacyMode),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BudgetsPreviewCard(
    state: WalletUiState,
    onClick: () -> Unit,
    onBudgetClick: (de.girocrab.wallet.model.WalletBudgetStatus) -> Unit,
) {
    WalletDashboardCard(
        title = "Budgets",
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.walletBudgets.take(3).forEach { b ->
                val ratio = (b.percent / 100.0).toFloat().coerceIn(0f, 1f)
                val barColor = statusColor(b.trackStatus)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onBudgetClick(b) }
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = b.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${formatMoney(b.spentCents, b.currency, state.privacyMode)} / ${formatMoney(b.amountCents, b.currency, state.privacyMode)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LastRecordsCard(
    bookings: List<Booking>,
    splitsByBookingId: Map<Long, List<TransactionSplit>> = emptyMap(),
    categoriesById: Map<Long, Category> = emptyMap(),
    splitLinksByUuid: Map<String, SplitTransferLink> = emptyMap(),
    accountsById: Map<Long, Account> = emptyMap(),
    privacyMode: Boolean,
    onShowMore: () -> Unit,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
) {
    WalletDashboardCard(
        title = tr("Latest records", "Letzte Buchungen"),
        trailing = {
            TextButton(onClick = onShowMore) {
                Text(tr("All records", "Alle Buchungen"))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
    ) {
        if (bookings.isEmpty()) {
            Text(
                text = tr("No records yet. Tap + to add your first expense or income!", "Noch keine Buchungen. Tippe auf +, um deine erste Ausgabe oder Einnahme einzutragen."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            bookings.forEachIndexed { idx, booking ->
                RecordRow(
                    booking = booking,
                    splits = splitsByBookingId[booking.id].orEmpty(),
                    categoriesById = categoriesById,
                    splitLinksByUuid = splitLinksByUuid,
                    accountsById = accountsById,
                    privacyMode = privacyMode,
                    showDate = true,
                    onClick = { onBookingClick(booking) },
                    onCategoryIconClick = { onCategoryIconClick(booking) },
                )
                if (idx < bookings.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 52.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountsCard(
    state: WalletUiState,
    onSelect: (Long) -> Unit,
    onToggle: (Long) -> Unit,
    onClear: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Account) -> Unit,
    onManage: () -> Unit,
    onOpenRecords: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val selected = state.selectedAccountIds
    WalletDashboardCard(
        title = tr("Accounts", "Konten"),
        subtitle = formatMoney(state.totalBalanceCents, state.primaryCurrency, state.privacyMode) +
            if (selected.isEmpty()) tr(" in total", " insgesamt") else tr(" selected", " ausgewählt"),
        trailing = {
            Row {
                if (selected.isEmpty()) {
                    TextButton(onClick = onManage) { Text(tr("Manage", "Verwalten")) }
                } else {
                    selected.singleOrNull()?.let { id -> state.accounts.firstOrNull { it.id == id } }?.let { account ->
                        TextButton(onClick = { onEdit(account) }) { Text(tr("Edit", "Bearbeiten")) }
                    }
                    TextButton(onClick = onClear) { Text(tr("Clear filter", "Alle zeigen")) }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.accounts.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                    row.forEach { account ->
                        AccountCard(
                            account = account,
                            color = accountTileColor(account, state.accounts.indexOf(account)),
                            selected = account.id in selected,
                            hint = syncHint(state, account),
                            privacyMode = state.privacyMode,
                            onClick = { onSelect(account.id) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggle(account.id)
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (selected.isEmpty()) {
            TextButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("Add account", "Konto hinzufügen"))
            }
        } else {
            TextButton(onClick = onOpenRecords) {
                Text(if (selected.size == 1) tr("Records of this account", "Buchungen dieses Kontos") else tr("Records of these accounts", "Buchungen dieser Konten"))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Tinted in the account's color, filled while the account is selected as a filter. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountCard(
    account: Account,
    color: Color,
    selected: Boolean,
    hint: String?,
    privacyMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) color else color.copy(alpha = 0.13f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            account.name,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(5.dp))
        Spacer(Modifier.weight(1f))
        val balance = formatMoney(account.balanceCents, account.currency, privacyMode)
        Text(
            balance,
            style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.sp),
            fontSize = if (balance.length > 12) 12.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The first bank that gets no new bookings until the user does something. */
internal fun WalletUiState.bankWaitingForUser(nowUnix: Long): BankConnection? = bankConnections.firstOrNull {
    !it.allAccountsArchived && when (autoSyncStatus[it.id]) {
        AutoSyncStatus.NEEDS_USER -> true
        // Every time would be too much for a bank that always asks
        AutoSyncStatus.MANUAL_ONLY -> nowUnix - (it.lastSyncUnix ?: 0L) > 3 * 86_400L
        else -> false
    }
}

@Composable
private fun NoticeCard(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = WalletAmber.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = WalletAmber)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Says something only if a balance may be out of date. */
private fun syncHint(state: WalletUiState, account: Account): String? {
    val now = nowMillis() / 1000L
    val positions = state.trackedPositions.filter { it.accountId == account.id }
    val updated = when {
        account.connectionId != null || account.id !in state.manualAccountIds ->
            maxOf(account.lastFetchUnix ?: 0L, state.bankConnections.firstOrNull { it.id == account.connectionId }?.lastSyncUnix ?: 0L)
        positions.isNotEmpty() -> positions.maxOf { it.updatedUnix }
        else -> return null
    }
    val days = (now - updated) / 86_400L
    return when {
        updated <= 0L -> tr("Not synced", "Kein Abruf")
        days > 3L -> tr("$days days old", "$days Tage alt")
        else -> null
    }
}

@Composable
fun WalletDashboardCard(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val mod = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Card(
        modifier = mod,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                trailing?.invoke()
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordRow(
    booking: Booking,
    splits: List<TransactionSplit> = emptyList(),
    categoriesById: Map<Long, Category> = emptyMap(),
    splitLinksByUuid: Map<String, SplitTransferLink> = emptyMap(),
    accountsById: Map<Long, Account> = emptyMap(),
    privacyMode: Boolean,
    showDate: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onCategoryIconClick: (() -> Unit)? = null,
) {
    val isSplit = booking.splitCount > 0u || splits.isNotEmpty()
    val splitCount = if (splits.isNotEmpty()) splits.size else booking.splitCount.toInt()
    val catColor = if (isSplit) WalletTransferBlue else parseHexColor(booking.categoryColorHex, Color(0xFF78909C))
    val title = recordLabel(booking.merchantName.ifBlank { booking.counterparty }).ifBlank { tr("Transaction", "Buchung") }
    val subtitleParts = buildList {
        if (isSplit) {
            add(tr("Split ($splitCount parts)", "Aufgeteilt ($splitCount Teile)"))
        } else {
            add(categoryLabel(booking.categoryName).ifBlank { tr("Uncategorized", "Ohne Kategorie") })
        }
        add(booking.accountName)
        if (showDate) add(formatShortDate(booking.bookingDate))
    }
    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = if (isSelected) 6.dp else 0.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) WalletEmerald else catColor.copy(alpha = 0.16f))
                        .then(
                            if (onCategoryIconClick != null && !isSelected) {
                                Modifier.clickable(onClick = onCategoryIconClick)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            isSelected -> Icons.Rounded.CheckCircle
                            isSplit -> Icons.AutoMirrored.Rounded.CallSplit
                            else -> categoryIcon(booking.categorySymbol, booking.categoryName)
                        },
                        contentDescription = if (isSelected) tr("Selected", "Ausgewählt") else if (isSplit) tr("Split transaction", "Aufgeteilte Buchung") else tr("Change category", "Kategorie ändern"),
                        tint = if (isSelected) Color.White else catColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (booking.checked && !isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(rowBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = tr("Confirmed", "Geprüft"),
                            tint = WalletEmerald,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (booking.checked) FontWeight.Medium else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isSplit) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WalletTransferBlue.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = tr("Split · $splitCount", "Aufgeteilt · $splitCount"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = WalletTransferBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = subtitleParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val notePreview = booking.note.trim().ifBlank { recordLabel(booking.purpose).trim() }
                if (notePreview.isNotBlank() && !notePreview.equals(title, ignoreCase = true)) {
                    Text(
                        text = "\"$notePreview\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (booking.tags.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        booking.tags.take(3).forEach { tag ->
                            val tagColor = parseHexColor(tag.colorHex, WalletEmerald)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = tagColor.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tagColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (booking.tags.size > 3) {
                            Text(
                                text = "+${booking.tags.size - 3}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatMoney(booking.amountCents, booking.currency, privacyMode, showPlus = true),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (booking.amountCents >= 0) WalletIncomeGreen else WalletExpenseRed,
            )
        }

        if (splits.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                splits.forEach { sp ->
                    val splitLink = splitLinksByUuid[sp.uuid]
                    val isTransferPart = splitLink != null || sp.note.startsWith("⇄")
                    val spCat = sp.categoryId?.let { categoriesById[it] }
                    val dotColor = when {
                        isTransferPart -> WalletTransferBlue
                        spCat != null -> parseHexColor(spCat.colorHex, WalletEmerald)
                        else -> Color(0xFF78909C)
                    }
                    val targetAccName = splitLink?.targetAccountId?.let { accountsById[it]?.name }
                    val label = when {
                        targetAccName != null -> "⇄ $targetAccName"
                        sp.note.startsWith("⇄") -> sp.note
                        spCat != null -> spCat.label
                        else -> tr("Uncategorized", "Ohne Kategorie")
                    }
                    val cleanNote = if (sp.note.startsWith("⇄")) "" else sp.note
                    val extraNote = if (cleanNote.isNotBlank()) " · $cleanNote" else ""
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label + extraNote,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isTransferPart) WalletTransferBlue else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatMoney(sp.amountCents, booking.currency, privacyMode, showPlus = true),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                isTransferPart -> WalletTransferBlue
                                sp.amountCents >= 0 -> WalletIncomeGreen
                                else -> WalletExpenseRed
                            },
                        )
                    }
                }
            }
        }
    }
}
