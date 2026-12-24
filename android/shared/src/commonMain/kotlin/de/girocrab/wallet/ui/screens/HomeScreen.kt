package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.model.ComparisonMetric
import de.girocrab.wallet.model.SplitTransferLink
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.platform.nowMillis
import de.girocrab.wallet.ui.components.BalanceTrendChart
import de.girocrab.wallet.ui.components.ComparisonBlue
import de.girocrab.wallet.ui.components.ComparisonRose
import de.girocrab.wallet.ui.components.ComparisonYellow
import de.girocrab.wallet.ui.components.PeriodComparisonChart
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountKindIcon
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
import kotlinx.datetime.Month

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
    onRefreshPrices: () -> Unit,
    onOpenPortfolio: (Account) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. My Accounts (3 per row, multi-select, RECORDS + Manage)
        item {
            MyAccountsCard(
                accounts = state.accounts,
                bankConnections = state.bankConnections,
                manualAccountIds = state.manualAccountIds,
                trackedPositions = state.trackedPositions,
                archivedCount = state.archivedAccounts.size,
                selectedAccountIds = state.selectedAccountIds,
                privacyMode = state.privacyMode,
                onSelectSingleAccount = onSelectSingleAccount,
                onToggleAccount = onToggleAccount,
                onClearAccounts = onClearAccounts,
                onAddAccountClick = onAddAccountClick,
                onEditAccountClick = onEditAccountClick,
                onOpenRecords = onOpenRecords,
                onManageAccountsClick = onManageAccountsClick,
            )
        }

        // 1b. Investments & ETFs Portfolio Card (shown only when an Investment account is selected)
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

        // 2. Cash Flow
        item {
            CashFlowSummaryCard(
                incomeCents = state.periodIncomeCents,
                expenseCents = state.periodExpenseCents,
                currency = state.primaryCurrency,
                rangeLabel = state.activePeriodLabel,
                privacyMode = state.privacyMode,
                onShowMore = { onOpenStatsTab(StatsTab.CASH_FLOW) },
            )
        }

        // 3. Period to Period Comparison
        item {
            PeriodComparisonCard(
                state = state,
                onShowMore = { onOpenStatsTab(StatsTab.SPENDING) },
            )
        }

        // 4. Balance Trend
        item {
            BalanceOverviewCard(
                state = state,
                onShowMore = { onOpenStatsTab(StatsTab.BALANCE) },
            )
        }

        // 5. Expenses Structure
        item {
            SpendingStructureCard(
                state = state,
                onShowMore = { onOpenStatsTab(StatsTab.SPENDING) },
            )
        }

        // 6. The Nature of Spending
        item {
            NatureOfSpendingCard(
                state = state,
                onShowMore = { onOpenStatsTab(StatsTab.SPENDING) },
            )
        }

        // 7. Budgets Snapshot (if any exist)
        if (state.walletBudgets.isNotEmpty()) {
            item {
                BudgetsPreviewCard(
                    state = state,
                    onClick = onOpenPlanning,
                    onBudgetClick = onOpenBudgetDetail,
                )
            }
        }

        // 8. Last Records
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
private fun MyAccountsCard(
    accounts: List<Account>,
    bankConnections: List<de.girocrab.wallet.core.BankConnection>,
    manualAccountIds: Set<Long>,
    trackedPositions: List<de.girocrab.wallet.investments.TrackedPosition>,
    archivedCount: Int,
    selectedAccountIds: Set<Long>,
    privacyMode: Boolean,
    onSelectSingleAccount: (Long) -> Unit,
    onToggleAccount: (Long) -> Unit,
    onClearAccounts: () -> Unit,
    onAddAccountClick: () -> Unit,
    onEditAccountClick: (Account) -> Unit,
    onOpenRecords: () -> Unit,
    onManageAccountsClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val singleSelected = if (selectedAccountIds.size == 1) {
        accounts.firstOrNull { it.id in selectedAccountIds }
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "My Accounts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            // 3-column grid of account tiles
            val tiles: List<Account?> = accounts + listOf(null) // null = "+ Add" tile
            tiles.chunked(3).forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEachIndexed { colIdx, account ->
                        val globalIdx = rowIdx * 3 + colIdx
                        if (account != null) {
                            val isSelected = account.id in selectedAccountIds
                            val tileColor = accountTileColor(account, globalIdx)
                            val nowSec = nowMillis() / 1000L
                            val isBankSynced = account.connectionId != null || account.id !in manualAccountIds
                            val accPositions = trackedPositions.filter { it.accountId == account.id }
                            val statusLightColor: Color? = when {
                                isBankSynced -> {
                                    val connSync = bankConnections.firstOrNull { it.id == account.connectionId }?.lastSyncUnix ?: 0L
                                    val fetched = maxOf(account.lastFetchUnix ?: 0L, connSync)
                                    when {
                                        fetched <= 0L -> Color(0xFFFF5252) // red: never synced
                                        nowSec - fetched <= 3 * 86_400L -> Color(0xFF69F0AE) // green: fresh
                                        else -> Color(0xFFFFCA28) // amber: stale
                                    }
                                }
                                accPositions.isNotEmpty() -> {
                                    val latest = accPositions.maxOfOrNull { it.updatedUnix } ?: 0L
                                    if (latest > 0L && nowSec - latest <= 3 * 86_400L) {
                                        Color(0xFF69F0AE)
                                    } else {
                                        Color(0xFFFFCA28)
                                    }
                                }
                                else -> null
                            }
                            AccountTile(
                                account = account,
                                tileColor = tileColor,
                                statusLightColor = statusLightColor,
                                isSelected = isSelected,
                                dimmed = selectedAccountIds.isNotEmpty() && !isSelected,
                                privacyMode = privacyMode,
                                onClick = { onSelectSingleAccount(account.id) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleAccount(account.id)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            AddAccountTile(
                                onClick = onAddAccountClick,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (selectedAccountIds.isNotEmpty()) {
                val n = selectedAccountIds.size
                Surface(
                    onClick = onClearAccounts,
                    shape = RoundedCornerShape(20.dp),
                    color = WalletEmerald.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "$n selected account${if (n == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WalletEmerald,
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear selection",
                            tint = WalletEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Card footer: Account Detail / Manage on the left, Records on the right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        if (singleSelected != null) {
                            onEditAccountClick(singleSelected)
                        } else {
                            onManageAccountsClick()
                        }
                    },
                ) {
                    Text(
                        text = if (singleSelected != null) "ACCOUNT DETAIL" else "MANAGE",
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onOpenRecords) {
                    Text(
                        text = if (selectedAccountIds.isEmpty()) "RECORDS" else "RECORDS (${selectedAccountIds.size})",
                        fontWeight = FontWeight.Bold,
                        color = WalletEmerald,
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = WalletEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountTile(
    account: Account,
    tileColor: Color,
    statusLightColor: Color?,
    isSelected: Boolean,
    dimmed: Boolean,
    privacyMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (dimmed) {
        lerp(tileColor, MaterialTheme.colorScheme.surface, 0.62f)
    } else {
        tileColor
    }
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(10.dp),
            color = bg,
            shadowElevation = when {
                isSelected -> 4.dp
                dimmed -> 0.dp
                else -> 1.dp
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = accountKindIcon(account.kind),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = formatMoney(account.balanceCents, account.currency, privacyMode),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (statusLightColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusLightColor),
                )
            }
        }
    }
}

@Composable
private fun AddAccountTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add account",
                tint = WalletEmerald,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Add",
                style = MaterialTheme.typography.labelSmall,
                color = WalletEmerald,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun BalanceOverviewCard(
    state: WalletUiState,
    onShowMore: () -> Unit,
) {
    val title = when (state.selectedAccountIds.size) {
        0 -> "Balance Trend"
        1 -> state.accounts.firstOrNull { it.id in state.selectedAccountIds }?.name ?: "Balance Trend"
        else -> "Selected (${state.selectedAccountIds.size} accounts)"
    }
    WalletDashboardCard(
        title = title,
        subtitle = state.activePeriodLabel,
        trailing = {
            TextButton(onClick = onShowMore) {
                Text("Show more")
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
    ) {
        Text(
            text = formatMoney(state.totalBalanceCents, state.primaryCurrency, state.privacyMode),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        BalanceTrendChart(
            points = state.dayBalances,
            privacyMode = state.privacyMode,
            currency = state.primaryCurrency,
        )
    }
}

@Composable
private fun CashFlowSummaryCard(
    incomeCents: Long,
    expenseCents: Long,
    currency: String,
    rangeLabel: String,
    privacyMode: Boolean,
    onShowMore: () -> Unit,
) {
    val net = incomeCents - expenseCents
    val maxFlow = maxOf(incomeCents, expenseCents, 1L).toFloat()

    WalletDashboardCard(
        title = "Cash Flow",
        subtitle = rangeLabel,
        onClick = onShowMore,
        trailing = {
            Text(
                text = formatMoney(net, currency, privacyMode, showPlus = true),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (net >= 0) WalletIncomeGreen else WalletExpenseRed,
            )
        },
    ) {
        FlowBarRow(
            label = "Income",
            amountText = formatMoney(incomeCents, currency, privacyMode),
            progress = (incomeCents / maxFlow).coerceIn(0f, 1f),
            color = WalletIncomeGreen,
        )
        Spacer(Modifier.height(10.dp))
        FlowBarRow(
            label = "Expenses",
            amountText = formatMoney(-expenseCents, currency, privacyMode),
            progress = (expenseCents / maxFlow).coerceIn(0f, 1f),
            color = WalletExpenseRed,
        )
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onShowMore) {
                Text("Show more")
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun FlowBarRow(
    label: String,
    amountText: String,
    progress: Float,
    color: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = amountText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun PeriodComparisonCard(
    state: WalletUiState,
    onShowMore: (() -> Unit)? = null,
) {
    var metric by remember { mutableStateOf(ComparisonMetric.CASH_FLOW) }
    val series = state.periodComparison.forMetric(metric)

    WalletDashboardCard(
        title = "Period to Period Comparison",
        subtitle = state.activePeriodLabel,
        onClick = onShowMore,
        trailing = if (onShowMore != null) {
            {
                TextButton(onClick = onShowMore) {
                    Text("Show more")
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            null
        },
    ) {
        // Segmented toggle: Cash flow | Expenses | Income
        WalletSegmentedToggle(
            options = ComparisonMetric.entries.map { it.label },
            selectedIndex = ComparisonMetric.entries.indexOf(metric).coerceAtLeast(0),
            onSelect = { idx -> metric = ComparisonMetric.entries[idx] },
        )

        Spacer(Modifier.height(6.dp))

        // 3-line legend: Blue (Current), Rose (Previous), Yellow (Last year)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ComparisonLegendItem("Current", series.currentTotalCents, ComparisonBlue, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
            ComparisonLegendItem("Previous", series.previousTotalCents, ComparisonRose, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
            ComparisonLegendItem("Last year", series.lastYearTotalCents, ComparisonYellow, state.primaryCurrency, state.privacyMode, Modifier.weight(1f))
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
fun NatureOfSpendingCard(
    state: WalletUiState,
    onShowMore: (() -> Unit)? = null,
) {
    val nature = state.spendingNature
    val total = nature.totalCents.coerceAtLeast(1L).toFloat()
    val needsShare = nature.needsCents / total
    val wantsShare = nature.wantsCents / total
    val savingsShare = nature.savingsCents / total

    WalletDashboardCard(
        title = "The Nature of Spending",
        subtitle = "Needs · Wants · Savings",
        onClick = onShowMore,
        trailing = if (onShowMore != null) {
            {
                TextButton(onClick = onShowMore) {
                    Text("Show more")
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            null
        },
    ) {
        if (nature.totalCents == 0L) {
            Text(
                text = "No spending recorded in this period",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // 3-segment stacked bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (needsShare > 0.01f) {
                    Box(modifier = Modifier.weight(needsShare).fillMaxSize().background(WalletTransferBlue))
                }
                if (wantsShare > 0.01f) {
                    Box(modifier = Modifier.weight(wantsShare).fillMaxSize().background(WalletAmber))
                }
                if (savingsShare > 0.01f) {
                    Box(modifier = Modifier.weight(savingsShare).fillMaxSize().background(WalletEmerald))
                }
            }
            Spacer(Modifier.height(10.dp))
            NatureRow("Needs", nature.needsCents, needsShare, WalletTransferBlue, state.primaryCurrency, state.privacyMode)
            Spacer(Modifier.height(6.dp))
            NatureRow("Wants", nature.wantsCents, wantsShare, WalletAmber, state.primaryCurrency, state.privacyMode)
            Spacer(Modifier.height(6.dp))
            NatureRow("Savings & Investments", nature.savingsCents, savingsShare, WalletEmerald, state.primaryCurrency, state.privacyMode)
        }
    }
}

@Composable
private fun NatureRow(
    label: String,
    cents: Long,
    share: Float,
    color: Color,
    currency: String,
    privacyMode: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = "${formatMoney(cents, currency, privacyMode)} (${(share * 100).toInt()}%)",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SpendingStructureCard(
    state: WalletUiState,
    onShowMore: () -> Unit,
) {
    WalletDashboardCard(
        title = "Expenses Structure",
        subtitle = state.activePeriodLabel,
        onClick = onShowMore,
        trailing = {
            TextButton(onClick = onShowMore) {
                Text("Show more")
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
    ) {
        if (state.spendingByCategory.isEmpty()) {
            Text(
                text = "No expenses in this period",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SpendingDonutChart(
                    items = state.spendingByCategory,
                    totalCents = state.spendingByCategory.sumOf { it.amountCents },
                    currency = state.primaryCurrency,
                    privacyMode = state.privacyMode,
                    size = 132.dp,
                    strokeWidth = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.spendingByCategory.take(4).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(item.colorHex)),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${(item.share * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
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
        subtitle = "Month starts day ${state.monthStartDay}",
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.walletBudgets.take(3).forEach { b ->
                val ratio = (b.percent / 100.0).toFloat().coerceIn(0f, 1f)
                val barColor = when {
                    b.percent >= 100.0 -> WalletExpenseRed
                    b.percent >= 80.0 -> WalletAmber
                    else -> WalletEmerald
                }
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
        title = "Last Records",
        subtitle = "Latest activity",
        trailing = {
            TextButton(onClick = onShowMore) {
                Text("Show more")
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
    ) {
        if (bookings.isEmpty()) {
            Text(
                text = "No records yet. Tap + to add your first expense or income!",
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
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Card(
        modifier = mod,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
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
    val title = booking.merchantName.ifBlank { booking.counterparty.ifBlank { "Transaction" } }
    val subtitleParts = buildList {
        if (isSplit) {
            add("Split ($splitCount parts)")
        } else {
            add(booking.categoryName.ifBlank { "Uncategorized" })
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
                        contentDescription = if (isSelected) "Selected" else if (isSplit) "Split transaction" else "Change category",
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
                            contentDescription = "Confirmed",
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
                                text = "Split · $splitCount",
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
                val notePreview = booking.note.trim().ifBlank { booking.purpose.trim() }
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
                        spCat != null -> spCat.editName.ifBlank { spCat.name }
                        else -> "Uncategorized"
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
