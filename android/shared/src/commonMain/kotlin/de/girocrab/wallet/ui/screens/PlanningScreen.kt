package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.core.PlannedPayment
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.model.recordLabel
import de.girocrab.wallet.platform.inSentence
import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.BalanceTrendChart
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.formatShortDate
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen

@Composable
fun PlanningScreen(
    state: WalletUiState,
    onAddOrEditBudget: (WalletBudgetStatus?) -> Unit,
    onOpenBudgetDetail: (WalletBudgetStatus) -> Unit,
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Budgets, 1 = Planned & Recurring

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            SegmentedButton(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("Budgets") },
            )
            SegmentedButton(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text(tr("Payments", "Zahlungen")) },
            )
        }

        if (selectedSection == 0) {
            BudgetsTabContent(
                state = state,
                onAddOrEditBudget = onAddOrEditBudget,
                onOpenBudgetDetail = onOpenBudgetDetail,
            )
        } else {
            PlannedTabContent(state = state)
        }
    }
}

@Composable
private fun BudgetsTabContent(
    state: WalletUiState,
    onAddOrEditBudget: (WalletBudgetStatus?) -> Unit,
    onOpenBudgetDetail: (WalletBudgetStatus) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Budgets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Tap a budget for details", "Für Details antippen"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { onAddOrEditBudget(null) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("New budget", "Neues Budget"), maxLines = 1, softWrap = false)
                }
            }
        }

        if (state.walletBudgets.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = tr("No budgets yet", "Noch keine Budgets"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tr("Set a limit for groceries, eating out or anything else, and see how much is left.", "Leg fest, wie viel du zum Beispiel für Lebensmittel oder Restaurants ausgeben willst, und sieh, was noch übrig ist."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(state.walletBudgets, key = { it.id }) { budget ->
                val ratio = (budget.percent / 100.0).toFloat().coerceIn(0f, 1f)
                val statusColor = statusColor(budget.trackStatus)
                val scopeParts = buildList {
                    add(budget.period.label)
                    if (budget.categoryIds.isNotEmpty()) add("${budget.categoryIds.size} ${if (budget.categoryIds.size == 1) tr("category", "Kategorie") else tr("categories", "Kategorien")}")
                    if (budget.accountIds.isNotEmpty()) add("${budget.accountIds.size} ${if (budget.accountIds.size == 1) tr("account", "Konto") else tr("accounts", "Konten")}")
                    if (budget.tagIds.isNotEmpty()) add("${budget.tagIds.size} ${if (budget.tagIds.size == 1) tr("label", "Label") else tr("labels", "Labels")}")
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenBudgetDetail(budget) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = budget.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${budget.periodLabel} · ${scopeParts.joinToString(" · ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${budget.percent.toInt()}" + tr("%", " %"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            drawStopIndicator = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = statusColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = tr("Spent: ${formatMoney(budget.spentCents, budget.currency, state.privacyMode)}", "Ausgegeben: ${formatMoney(budget.spentCents, budget.currency, state.privacyMode)}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (budget.remainingCents >= 0) {
                                    tr("${formatMoney(budget.remainingCents, budget.currency, state.privacyMode)} left of ${formatMoney(budget.amountCents, budget.currency, state.privacyMode)}", "Noch ${formatMoney(budget.remainingCents, budget.currency, state.privacyMode)} von ${formatMoney(budget.amountCents, budget.currency, state.privacyMode)}")
                                } else {
                                    tr("Over by ${formatMoney(-budget.remainingCents, budget.currency, state.privacyMode)}", "${formatMoney(-budget.remainingCents, budget.currency, state.privacyMode)} zu viel")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (budget.remainingCents >= 0) MaterialTheme.colorScheme.onSurface else WalletExpenseRed,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannedTabContent(state: WalletUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.plannedPayments.isNotEmpty()) {
            item { ForecastCard(state) }
            item {
                Text(
                    text = tr("Coming up", "Demnächst"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                val sorted = remember(state.plannedPayments) { state.plannedPayments.sortedBy { it.date } }
                val soon = remember(sorted) { sorted.filter { it.date <= today().plusDays(30).toString() } }
                var showAll by rememberSaveable { mutableStateOf(false) }
                val shown = if (showAll || soon.isEmpty()) sorted else soon
                PaymentList {
                    shown.forEach { p ->
                        PaymentRow(recordLabel(p.counterparty.ifBlank { p.purpose }), "${formatShortDate(p.date)} · ${p.accountName}", p.amountCents, state)
                    }
                    if (shown.size < sorted.size || showAll) {
                        TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) tr("Only the next 30 days", "Nur die nächsten 30 Tage") else tr("Show later payments", "Spätere Zahlungen zeigen")) }
                    }
                }
            }
        }

        if (state.recurringSeries.isNotEmpty()) {
            item {
                Text(
                    text = tr("Repeats regularly", "Kommt regelmäßig"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                PaymentList {
                    state.recurringSeries.forEach { rec ->
                        val rhythm = rec.interval.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
                        PaymentRow(rec.name, listOf(rhythm, categoryLabel(rec.categoryName)).filter { it.isNotBlank() }.joinToString(" · "), rec.amountCents, state)
                    }
                }
            }
        }

        if (state.plannedPayments.isEmpty() && state.recurringSeries.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr("No upcoming payments detected yet", "Noch keine anstehenden Zahlungen erkannt"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr("Standing orders and recurring subscriptions appear here automatically.", "Daueraufträge und Abos erscheinen hier automatisch."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Balance at the end of each day from today on, if only [payments] happen. */
internal fun balanceForecast(nowCents: Long, payments: List<PlannedPayment>, days: Int): List<DailyBalance> {
    val byDate = payments.groupBy { it.date.take(10) }
    var balance = nowCents
    return (0..days).map { offset ->
        val date = today().plusDays(offset.toLong()).toString()
        if (offset > 0) balance += byDate[date].orEmpty().sumOf { it.amountCents }
        DailyBalance(date, balance)
    }
}

/** What the everyday accounts will hold in 30 days if only the payments listed below happen. */
@Composable
private fun ForecastCard(state: WalletUiState) {
    val everyday = state.accounts.filter {
        it.inTotal && it.kind in setOf(AccountKind.CHECKING, AccountKind.CASH, AccountKind.PAYMENT_SERVICE) &&
            (state.selectedAccountIds.isEmpty() || it.id in state.selectedAccountIds)
    }
    if (everyday.isEmpty()) return
    val ids = everyday.map { it.id }.toSet()
    val from = today().toString()
    val until = today().plusDays(30).toString()
    val payments = state.plannedPayments.filter { it.accountId in ids && it.date > from && it.date <= until }
    val now = everyday.sumOf { it.balanceCents }
    val later = now + payments.sumOf { it.amountCents }
    WalletDashboardCard(title = tr("In 30 days", "In 30 Tagen"), subtitle = tr("Everyday accounts after the payments below", "So viel bleibt nach den Zahlungen unten auf deinen Konten")) {
        BigAmount(
            formatMoney(later, state.primaryCurrency, state.privacyMode),
            if (later < 0L) WalletExpenseRed else MaterialTheme.colorScheme.onSurface,
        )
        val days = remember(now, payments) { balanceForecast(now, payments, 30) }
        days.firstOrNull { it.balanceCents < 0L }?.let {
            Text(
                tr("Goes below zero on ${formatShortDate(it.date)}", "Ab ${inSentence(formatShortDate(it.date))} im Minus"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = WalletExpenseRed,
            )
        }
        Hint(tr("Now ${formatMoney(now, state.primaryCurrency, state.privacyMode)}. Everyday spending isn't included.", "Aktuell ${formatMoney(now, state.primaryCurrency, state.privacyMode)}. Alltägliche Ausgaben sind nicht eingerechnet."))
        Spacer(Modifier.height(10.dp))
        BalanceTrendChart(
            points = days,
            privacyMode = state.privacyMode,
            currency = state.primaryCurrency,
            lineColor = WalletEmerald,
            chartHeight = 128.dp,
        )
    }
}

@Composable
private fun PaymentList(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { content() }
    }
}

@Composable
private fun PaymentRow(name: String, detail: String, amountCents: Long, state: WalletUiState) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            formatMoney(amountCents, state.primaryCurrency, state.privacyMode, showPlus = true),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (amountCents >= 0L) WalletIncomeGreen else WalletExpenseRed,
        )
    }
}
