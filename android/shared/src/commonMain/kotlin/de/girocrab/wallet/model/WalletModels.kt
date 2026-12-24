package de.girocrab.wallet.model

import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.BankConnection
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryBudgetStatus
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.core.PeriodCashflow
import de.girocrab.wallet.core.PlannedPayment
import de.girocrab.wallet.core.PossibleDuplicate
import de.girocrab.wallet.core.RecurringSeries
import de.girocrab.wallet.core.Tag
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.investments.TrackedPosition
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.sync.BankSyncState
import de.girocrab.wallet.sync.Psd2UiState
import kotlinx.datetime.Month

enum class WalletTab(val label: String) {
    HOME("Home"),
    RECORDS("Records"),
    PLANNING("Planning"),
    STATS("Stats"),
}

enum class StatsTab(val label: String) {
    BALANCE("Balance"),
    OUTLOOK("Outlook"),
    CASH_FLOW("Cash-flow"),
    SPENDING("Spending"),
    CREDIT("Credit"),
    REPORTS("Reports"),
    ASSETS("Assets"),
}

enum class RecordType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Transfer"),
}

enum class TimeRange(val label: String) {
    // Left pager tab (rolling)
    DAYS_7("7D"),
    DAYS_30("30D"),
    WEEKS_12("12W"),
    MONTHS_6("6M"),
    YEAR_1("1Y"),
    // Middle pager tab (steppable dropdown)
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    THIS_YEAR("This Year"),
    // Right pager tab (custom date range)
    CUSTOM("Date Range"),
}

enum class RecordFilterDirection(val label: String) {
    ALL("All"),
    EXPENSE("Expenses"),
    INCOME("Income"),
}

data class CategorySpending(
    val categoryId: Long?,
    val name: String,
    val colorHex: String,
    val symbol: String,
    val amountCents: Long, // positive magnitude
    val share: Float,
)

data class SpendingNatureSummary(
    val needsCents: Long = 0L,
    val wantsCents: Long = 0L,
    val savingsCents: Long = 0L,
) {
    val totalCents: Long get() = needsCents + wantsCents + savingsCents
}

enum class ComparisonMetric(val label: String) {
    CASH_FLOW("Cash flow"),
    EXPENSES("Expenses"),
    INCOME("Income"),
}

data class ComparisonMetricSeries(
    val currentTotalCents: Long = 0L,
    val previousTotalCents: Long = 0L,
    val lastYearTotalCents: Long = 0L,
    val currentCumulative: List<Long> = emptyList(),
    val previousCumulative: List<Long> = emptyList(),
    val lastYearCumulative: List<Long> = emptyList(),
)

data class PeriodComparisonData(
    val cashFlow: ComparisonMetricSeries = ComparisonMetricSeries(),
    val expenses: ComparisonMetricSeries = ComparisonMetricSeries(),
    val income: ComparisonMetricSeries = ComparisonMetricSeries(),
    val startDateIso: String = "",
    val midDateIso: String = "",
    val endDateIso: String = "",
) {
    fun forMetric(metric: ComparisonMetric): ComparisonMetricSeries = when (metric) {
        ComparisonMetric.CASH_FLOW -> cashFlow
        ComparisonMetric.EXPENSES -> expenses
        ComparisonMetric.INCOME -> income
    }
}

data class TransferLink(
    val outId: Long,
    val outAccountId: Long,
    val inId: Long,
    val inAccountId: Long,
)

data class SplitTransferSpec(
    val partIndex: Int,
    val targetAccountId: Long,
    val signedPartCents: Long,
    val note: String = "",
)

data class SplitTransferLink(
    val splitUuid: String,
    val parentBookingId: Long,
    val parentAccountId: Long,
    val mirrorBookingId: Long,
    val targetAccountId: Long,
)

enum class BudgetPeriod(val label: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
    YEARLY("Yearly"),
}

data class WalletBudgetStatus(
    val id: String,
    val name: String,
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val amountCents: Long,
    val currency: String = "EUR",
    val categoryIds: Set<Long> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
    val tagIds: Set<Long> = emptySet(),
    val notifyTrendingOver: Boolean = false,
    val notifyOverBudget: Boolean = false,
    val spentCents: Long = 0L,
    val periodLabel: String = "",
) {
    val remainingCents: Long get() = amountCents - spentCents
    val percent: Double get() = if (amountCents > 0L) (spentCents.toDouble() / amountCents.toDouble()) * 100.0 else 0.0
}

data class FilterTemplate(
    val id: String,
    val name: String,
    val accountIds: Set<Long> = emptySet(),
    val includeCategoryIds: Set<Long> = emptySet(),
    val excludeCategoryIds: Set<Long> = emptySet(),
    val includeTagIds: Set<Long> = emptySet(),
    val excludeTagIds: Set<Long> = emptySet(),
    val direction: RecordFilterDirection = RecordFilterDirection.ALL,
    val checkedFilter: Boolean? = null,
)

data class WalletUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val snackbarMessage: String? = null,
    val vaultMode: WalletVaultManager.VaultMode = WalletVaultManager.VaultMode.PERSONAL,
    val privacyMode: Boolean = false,
    val screenshotProtection: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val onboardingDismissed: Boolean = true,

    val selectedTab: WalletTab = WalletTab.HOME,
    val selectedStatsTab: StatsTab = StatsTab.BALANCE,
    val selectedRange: TimeRange = TimeRange.THIS_MONTH,
    val periodOffset: Int = 0, // 0 = current period, -1 = previous, -2 = two ago...
    val customDateFrom: String? = null,
    val customDateTo: String? = null,
    val monthStartDay: Int = 25,
    val activePeriodLabel: String = "This Month",
    val selectedAccountIds: Set<Long> = emptySet(), // empty = All accounts
    val filterChecked: Boolean? = null, // null = All, true = Confirmed, false = Unconfirmed

    // Core data from girocrab-core
    val accounts: List<Account> = emptyList(),
    val archivedAccounts: List<Account> = emptyList(),
    val manualAccountIds: Set<Long> = emptySet(),
    val totalBalanceCents: Long = 0L,
    val primaryCurrency: String = "EUR",
    val bookings: List<Booking> = emptyList(),
    val splitsByBookingId: Map<Long, List<TransactionSplit>> = emptyMap(),
    val dayBalances: List<DailyBalance> = emptyList(),
    val periodIncomeCents: Long = 0L,
    val periodExpenseCents: Long = 0L, // positive magnitude
    val categories: List<Category> = emptyList(),
    val spendingByCategory: List<CategorySpending> = emptyList(),
    val spendingNature: SpendingNatureSummary = SpendingNatureSummary(),
    val periodComparison: PeriodComparisonData = PeriodComparisonData(),
    val budgets: List<CategoryBudgetStatus> = emptyList(),
    val walletBudgets: List<WalletBudgetStatus> = emptyList(),
    val cashflow: List<PeriodCashflow> = emptyList(),
    val plannedPayments: List<PlannedPayment> = emptyList(),
    val recurringSeries: List<RecurringSeries> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val archivedTags: List<Tag> = emptyList(),
    val bankConnections: List<BankConnection> = emptyList(),
    val possibleDuplicates: List<PossibleDuplicate> = emptyList(),
    val trackedPositions: List<TrackedPosition> = emptyList(),
    val portfolioTrades: List<PortfolioTrade> = emptyList(),
    val transferLinks: List<TransferLink> = emptyList(),
    val splitTransferLinks: List<SplitTransferLink> = emptyList(),
    val investmentCashByAccount: Map<Long, Long> = emptyMap(),
    val isRefreshingPrices: Boolean = false,

    // Interactive bank sync & PSD2 enrollment
    val bankSyncState: BankSyncState = BankSyncState.Idle,
    val psd2State: Psd2UiState = Psd2UiState(),
    val fintsBuiltinProductIdAvailable: Boolean = false,
    val hasOwnFintsProductId: Boolean = false,

    // Records & Statistics instant filters + saved templates
    val searchQuery: String = "",
    val recordDirection: RecordFilterDirection = RecordFilterDirection.ALL,
    val filterIncludeCategoryIds: Set<Long> = emptySet(),
    val filterExcludeCategoryIds: Set<Long> = emptySet(),
    val filterIncludeTagIds: Set<Long> = emptySet(),
    val filterExcludeTagIds: Set<Long> = emptySet(),
    val filterTemplates: List<FilterTemplate> = emptyList(),
    val activeFilterTemplateId: String? = null,
)
