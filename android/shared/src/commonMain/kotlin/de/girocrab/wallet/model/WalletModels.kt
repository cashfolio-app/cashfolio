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
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.sync.AutoBackupInfo
import de.girocrab.wallet.sync.AutoSyncStatus
import de.girocrab.wallet.sync.BankSyncState
import de.girocrab.wallet.sync.Psd2UiState
import kotlinx.datetime.Month

enum class WalletTab(private val en: String, private val de: String) {
    HOME("Home", "Start"),
    RECORDS("Records", "Buchungen"),
    PLANNING("Planning", "Planung"),
    STATS("Stats", "Statistik");

    val label: String get() = tr(en, de)
}

enum class StatsTab(private val en: String, private val de: String) {
    SPENDING("Spending", "Ausgaben"),
    IN_AND_OUT("In & out", "Ein & aus"),
    NET_WORTH("Net worth", "Vermögen");

    val label: String get() = tr(en, de)
}

enum class RecordType(private val en: String, private val de: String) {
    EXPENSE("Expense", "Ausgabe"),
    INCOME("Income", "Einnahme"),
    TRANSFER("Transfer", "Umbuchung");

    val label: String get() = tr(en, de)
}

enum class TimeRange(private val en: String, private val de: String) {
    // Up to today
    DAYS_7("Last 7 days", "Letzte 7 Tage"),
    DAYS_30("Last 30 days", "Letzte 30 Tage"),
    WEEKS_12("Last 12 weeks", "Letzte 12 Wochen"),
    MONTHS_6("Last 6 months", "Letzte 6 Monate"),
    YEAR_1("Last 12 months", "Letzte 12 Monate"),
    // Can be stepped back and forth
    TODAY("Day", "Tag"),
    THIS_WEEK("Week", "Woche"),
    THIS_MONTH("Month", "Monat"),
    THIS_YEAR("Year", "Jahr"),
    CUSTOM("Choose dates…", "Zeitraum wählen …");

    val label: String get() = tr(en, de)
}

enum class RecordFilterDirection(private val en: String, private val de: String) {
    ALL("All", "Alle"),
    EXPENSE("Expenses", "Ausgaben"),
    INCOME("Income", "Einnahmen");

    val label: String get() = tr(en, de)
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

enum class ComparisonMetric(private val en: String, private val de: String) {
    CASH_FLOW("Left over", "Übrig"),
    EXPENSES("Out", "Ausgaben"),
    INCOME("In", "Einnahmen");

    val label: String get() = tr(en, de)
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

enum class BudgetPeriod(private val en: String, private val de: String) {
    MONTHLY("Monthly", "Monatlich"),
    WEEKLY("Weekly", "Wöchentlich"),
    YEARLY("Yearly", "Jährlich");

    val label: String get() = tr(en, de)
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
    val trackStatus: BudgetTrackStatus = BudgetTrackStatus.ON_TRACK,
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

/** A filter in use, named for the user, and how the state looks without it. */
class ActiveFilter(val label: String, val remove: (WalletUiState) -> WalletUiState)

/** The filters in use. Type and status only apply to the records list. */
fun WalletUiState.activeFilters(forRecords: Boolean): List<ActiveFilter> {
    fun named(ids: Set<Long>, many: String, name: (Long) -> String?, without: WalletUiState.(Set<Long>) -> WalletUiState) =
        if (ids.size > 3) {
            listOf(ActiveFilter("${ids.size} $many") { it.without(ids) })
        } else {
            ids.map { id -> ActiveFilter(name(id) ?: tr("Deleted entry", "Gelöschter Eintrag")) { it.without(setOf(id)) } }
        }

    val category = { id: Long -> categories.firstOrNull { it.id == id }?.label }
    val tag = { id: Long -> (tags + archivedTags).firstOrNull { it.id == id }?.name }
    return buildList {
        addAll(
            named(selectedAccountIds, tr("accounts", "Konten"), { id -> (accounts + archivedAccounts).firstOrNull { it.id == id }?.name }) {
                copy(selectedAccountIds = selectedAccountIds - it)
            },
        )
        addAll(named(filterIncludeCategoryIds, tr("categories", "Kategorien"), category) { copy(filterIncludeCategoryIds = filterIncludeCategoryIds - it) })
        addAll(
            named(filterExcludeCategoryIds, tr("categories left out", "Kategorien ausgeschlossen"), { id -> category(id)?.let { tr("Not $it", "Ohne $it") } }) {
                copy(filterExcludeCategoryIds = filterExcludeCategoryIds - it)
            },
        )
        addAll(named(filterIncludeTagIds, tr("labels", "Labels"), tag) { copy(filterIncludeTagIds = filterIncludeTagIds - it) })
        addAll(
            named(filterExcludeTagIds, tr("labels left out", "Labels ausgeschlossen"), { id -> tag(id)?.let { tr("Not $it", "Ohne $it") } }) {
                copy(filterExcludeTagIds = filterExcludeTagIds - it)
            },
        )
        if (forRecords && recordDirection != RecordFilterDirection.ALL) {
            add(ActiveFilter(recordDirection.label) { it.copy(recordDirection = RecordFilterDirection.ALL) })
        }
        if (forRecords && filterChecked != null) {
            add(ActiveFilter(if (filterChecked) tr("Confirmed", "Geprüft") else tr("New", "Neu")) { it.copy(filterChecked = null) })
        }
    }
}

/** A screen with its filters, to return to after following a link inside the app. */
data class Place(
    val tab: WalletTab,
    val statsTab: StatsTab,
    val statsCategoryId: Long?,
    val range: TimeRange,
    val periodOffset: Int,
    val customDateFrom: String?,
    val customDateTo: String?,
    val accountIds: Set<Long>,
    val includeCategoryIds: Set<Long>,
    val excludeCategoryIds: Set<Long>,
    val includeTagIds: Set<Long>,
    val excludeTagIds: Set<Long>,
    val direction: RecordFilterDirection,
    val checked: Boolean?,
    val templateId: String?,
    val searchQuery: String,
    val linkedCategoryId: Long?, // The category the link filtered by
)

fun WalletUiState.place(linkedCategoryId: Long? = null) = Place(
    selectedTab, selectedStatsTab, statsCategoryId, selectedRange, periodOffset, customDateFrom, customDateTo,
    selectedAccountIds, filterIncludeCategoryIds, filterExcludeCategoryIds, filterIncludeTagIds, filterExcludeTagIds,
    recordDirection, filterChecked, activeFilterTemplateId, searchQuery, linkedCategoryId,
)

/** One step back inside the app, or null if back should leave it. */
fun WalletUiState.previous(): WalletUiState? {
    val place = returnPlaces.lastOrNull()
    return when {
        selectedTab == WalletTab.STATS && selectedStatsTab == StatsTab.SPENDING && statsCategoryId != null -> copy(statsCategoryId = null)
        selectedTab == WalletTab.RECORDS && searchQuery.isNotEmpty() -> copy(searchQuery = "")
        place != null -> copy(
            returnPlaces = returnPlaces.dropLast(1),
            selectedTab = place.tab,
            selectedStatsTab = place.statsTab,
            statsCategoryId = place.statsCategoryId,
            selectedRange = place.range,
            periodOffset = place.periodOffset,
            customDateFrom = place.customDateFrom,
            customDateTo = place.customDateTo,
            selectedAccountIds = place.accountIds,
            filterIncludeCategoryIds = place.includeCategoryIds,
            filterExcludeCategoryIds = place.excludeCategoryIds,
            filterIncludeTagIds = place.includeTagIds,
            filterExcludeTagIds = place.excludeTagIds,
            recordDirection = place.direction,
            filterChecked = place.checked,
            activeFilterTemplateId = place.templateId,
            searchQuery = place.searchQuery,
        )
        selectedTab != WalletTab.HOME -> toTab(WalletTab.HOME)
        selectedAccountIds.isNotEmpty() -> copy(selectedAccountIds = emptySet())
        else -> null
    }
}

/** Opens a tab from the tab bar. A category filter set by a link ends here, one the user chose stays. */
fun WalletUiState.toTab(tab: WalletTab): WalletUiState {
    val link = returnPlaces.firstOrNull { it.linkedCategoryId != null }
    val linked = returnPlaces.lastOrNull { it.linkedCategoryId != null }?.linkedCategoryId
    val next = copy(selectedTab = tab, returnPlaces = emptyList(), statsCategoryId = null)
    if (link == null || filterIncludeCategoryIds != setOf(linked)) return next
    return next.copy(
        filterIncludeCategoryIds = link.includeCategoryIds,
        filterExcludeCategoryIds = link.excludeCategoryIds,
        activeFilterTemplateId = link.templateId,
        recordDirection = link.direction,
        searchQuery = link.searchQuery,
    )
}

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
    val selectedStatsTab: StatsTab = StatsTab.SPENDING,
    val statsCategoryId: Long? = null, // Category opened inside Spending
    val returnPlaces: List<Place> = emptyList(), // Where links inside the app were followed from
    val selectedRange: TimeRange = TimeRange.THIS_MONTH,
    val periodOffset: Int = 0, // 0 = current period, -1 = previous, -2 = two ago...
    val customDateFrom: String? = null,
    val customDateTo: String? = null,
    val monthStartDay: Int = 25,
    val activePeriodLabel: String = tr("Month", "Monat"),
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
    /** Null while it is off. */
    val autoBackup: AutoBackupInfo? = null,
    val canBackUpAutomatically: Boolean = false,
    val autoSyncStatus: Map<Long, AutoSyncStatus> = emptyMap(),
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
