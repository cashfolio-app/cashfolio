package de.girocrab.wallet.model

import de.girocrab.wallet.platform.AppForeground
import kotlinx.coroutines.flow.getAndUpdate
import de.girocrab.wallet.platform.AppPlatform
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.BookingDirection
import de.girocrab.wallet.core.BookingFilter
import de.girocrab.wallet.core.BookingScope
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.ChallengeKind
import de.girocrab.wallet.core.ConnectorKind
import de.girocrab.wallet.core.CoreFilterTemplate
import de.girocrab.wallet.core.CorePortfolioPosition
import de.girocrab.wallet.core.CorePortfolioTrade
import de.girocrab.wallet.core.CoreSplitTransferLink
import de.girocrab.wallet.core.CoreTransferPair
import de.girocrab.wallet.core.CoreWalletBudget
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.core.EnableBankingEnrollment
import de.girocrab.wallet.core.ManualBookingSetup
import de.girocrab.wallet.core.PeriodGranularity
import de.girocrab.wallet.core.PossibleDuplicate
import de.girocrab.wallet.core.RecurrenceInterval
import de.girocrab.wallet.core.SyncSession
import de.girocrab.wallet.core.SyncStep
import de.girocrab.wallet.core.SyncSummary
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.core.TransactionSplitInput
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.investments.PortfolioTracker
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.investments.SecuritySearchHit
import de.girocrab.wallet.investments.TrackedPosition
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.DebugLog
import de.girocrab.wallet.platform.daysBetween
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.formatDecimal
import de.girocrab.wallet.platform.formatShares
import de.girocrab.wallet.platform.isGerman
import de.girocrab.wallet.platform.isAfter
import de.girocrab.wallet.platform.isBefore
import de.girocrab.wallet.platform.minusDays
import de.girocrab.wallet.platform.minusMonths
import de.girocrab.wallet.platform.minusWeeks
import de.girocrab.wallet.platform.minusYears
import de.girocrab.wallet.platform.monday
import de.girocrab.wallet.platform.newId
import de.girocrab.wallet.platform.nowMillis
import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.platform.plusMonths
import de.girocrab.wallet.platform.plusWeeks
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.platform.withDayOfMonth
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.sync.AutoBackup
import de.girocrab.wallet.sync.AutoSync
import de.girocrab.wallet.sync.BankSyncState
import de.girocrab.wallet.sync.Psd2UiState
import de.girocrab.wallet.sync.formatCoreError
import de.girocrab.wallet.sync.isPinRequiredError
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

class WalletViewModel(private val platform: AppPlatform) : ViewModel() {

    private val vaultManager = WalletVaultManager(platform)
    private val vaultMutex = Mutex()
    private var vault: Vault? = null

    private var activeSyncSession: SyncSession? = null
    private var activeSyncConnectionId: Long? = null
    private var activeSyncBankName: String = ""
    private var syncPollJob: Job? = null
    private var syncQueue: MutableList<Long> = mutableListOf()
    private var aggregateSummary: SyncSummary? = null
    private var aggregateSyncedCount: Int = 0

    private var activePsd2Enrollment: EnableBankingEnrollment? = null

    private val _uiState = MutableStateFlow(
        WalletUiState(
            vaultMode = vaultManager.activeMode,
            privacyMode = vaultManager.privacyMode,
            screenshotProtection = vaultManager.screenshotProtection,
            biometricLockEnabled = vaultManager.biometricLockEnabled,
            isLocked = vaultManager.biometricLockEnabled,
            monthStartDay = vaultManager.monthStartDay,
        ),
    )
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        openAndLoad(vaultManager.activeMode)
    }

    fun openAndLoad(mode: WalletVaultManager.VaultMode) {
        viewModelScope.launch(Dispatchers.IO) {
            val switching = _uiState.value.vaultMode != mode
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    vaultMode = mode,
                    selectedAccountIds = if (switching) emptySet() else it.selectedAccountIds,
                    filterIncludeCategoryIds = if (switching) emptySet() else it.filterIncludeCategoryIds,
                    filterExcludeCategoryIds = if (switching) emptySet() else it.filterExcludeCategoryIds,
                    activeFilterTemplateId = if (switching) null else it.activeFilterTemplateId,
                    searchQuery = if (switching) "" else it.searchQuery,
                )
            }
            try {
                tellCoreTheLanguage()
                vaultMutex.withLock {
                    val opened = vaultManager.openVault(mode)
                    vault = opened
                    vaultManager.activeMode = mode
                    runCatching { CsvImport.reconcileImportedCategories(opened) }
                    runCatching { reconcileTransferPairs(opened, force = false) }
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = tr("Could not open encrypted vault: ${e.message ?: e::class.simpleName}", "Die verschlüsselten Daten konnten nicht geöffnet werden: ${e.message ?: e::class.simpleName}"),
                    )
                }
            }
        }
    }

    fun retryOpen() {
        openAndLoad(_uiState.value.vaultMode)
    }

    private var shownInGerman = isGerman

    /** Messages of the Rust core, such as errors of a bank, come in the same language as the app. */
    private fun tellCoreTheLanguage() {
        runCatching { platform.core.setLanguage(if (isGerman) "de" else "en") }
    }

    /** Rebuilds the loaded texts if the phone's language was changed while the app was open. */
    fun useCurrentLanguage() {
        if (shownInGerman == isGerman) return
        shownInGerman = isGerman
        tellCoreTheLanguage()
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun resetDemoVault() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                vaultMutex.withLock {
                    vault = vaultManager.resetDemoVault()
                    vaultManager.activeMode = WalletVaultManager.VaultMode.DEMO
                }
                _uiState.update {
                    it.copy(
                        vaultMode = WalletVaultManager.VaultMode.DEMO,
                        selectedAccountIds = emptySet(),
                        snackbarMessage = tr("Demo vault reset", "Beispieldaten zurückgesetzt"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun selectTab(tab: WalletTab) = moveTo { it.toTab(tab) }

    /** One step back inside the app, see [previous]. */
    fun goBack() {
        if (_uiState.value.selectedTab == WalletTab.HOME) accountMultiSelectMode = false
        moveTo { it.previous() ?: it }
    }

    private fun moveTo(next: (WalletUiState) -> WalletUiState) {
        _uiState.update(next)
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun setMonthStartDay(day: Int) {
        val clamped = day.coerceIn(1, 28)
        vaultManager.monthStartDay = clamped
        _uiState.update { it.copy(monthStartDay = clamped) }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    /** From home, so statistics show the same days as the card that was tapped. */
    fun openStatsTab(statsTab: StatsTab) = moveTo {
        it.copy(
            returnPlaces = it.returnPlaces + it.place(),
            selectedRange = HOME_RANGE,
            periodOffset = 0,
            selectedTab = WalletTab.STATS,
            selectedStatsTab = statsTab,
            statsCategoryId = null,
        )
    }

    fun openStatsCategory(categoryId: Long?) {
        _uiState.update { it.copy(statsCategoryId = categoryId) }
    }

    fun openCategoryRecords(categoryId: Long?) = moveTo {
        it.copy(
            returnPlaces = it.returnPlaces + it.place(linkedCategoryId = categoryId),
            selectedTab = WalletTab.RECORDS,
            filterIncludeCategoryIds = setOfNotNull(categoryId),
            filterExcludeCategoryIds = emptySet(),
            activeFilterTemplateId = null,
            recordDirection = RecordFilterDirection.ALL,
            searchQuery = "",
        )
    }

    fun selectStatsTab(statsTab: StatsTab) {
        _uiState.update { it.copy(selectedStatsTab = statsTab) }
    }

    fun selectRange(range: TimeRange) {
        _uiState.update { it.copy(selectedRange = range, periodOffset = 0) }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun setCustomDateRange(fromIso: String, toIso: String) {
        val orderedFrom = minOf(fromIso, toIso)
        val orderedTo = maxOf(fromIso, toIso)
        _uiState.update {
            it.copy(
                selectedRange = TimeRange.CUSTOM,
                periodOffset = 0,
                customDateFrom = orderedFrom,
                customDateTo = orderedTo,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    private var accountMultiSelectMode = false

    fun selectSingleAccount(accountId: Long) {
        _uiState.update { state ->
            val next = if (accountMultiSelectMode || state.selectedAccountIds.size >= 2) {
                if (accountId in state.selectedAccountIds) {
                    state.selectedAccountIds - accountId
                } else {
                    state.selectedAccountIds + accountId
                }
            } else if (state.selectedAccountIds == setOf(accountId)) {
                emptySet()
            } else {
                setOf(accountId)
            }
            if (next.isEmpty()) accountMultiSelectMode = false
            state.copy(selectedAccountIds = next)
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun toggleAccountSelection(accountId: Long) {
        _uiState.update { state ->
            accountMultiSelectMode = true
            val next = if (accountId in state.selectedAccountIds) {
                state.selectedAccountIds - accountId
            } else {
                state.selectedAccountIds + accountId
            }
            if (next.isEmpty()) accountMultiSelectMode = false
            state.copy(selectedAccountIds = next)
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun clearAccountSelection() {
        accountMultiSelectMode = false
        _uiState.update { it.copy(selectedAccountIds = emptySet()) }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun stepPeriod(delta: Int) {
        _uiState.update { state ->
            val nextOffset = (state.periodOffset + delta).coerceAtMost(0)
            state.copy(periodOffset = nextOffset)
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun applyFilters(
        range: TimeRange,
        accountIds: Set<Long>,
        direction: RecordFilterDirection,
        includeCategoryIds: Set<Long>,
        excludeCategoryIds: Set<Long>,
        checkedFilter: Boolean?,
        includeTagIds: Set<Long> = emptySet(),
        excludeTagIds: Set<Long> = emptySet(),
    ) {
        _uiState.update {
            it.copy(
                selectedRange = range,
                periodOffset = if (range != it.selectedRange) 0 else it.periodOffset,
                selectedAccountIds = accountIds,
                recordDirection = direction,
                filterIncludeCategoryIds = includeCategoryIds,
                filterExcludeCategoryIds = excludeCategoryIds,
                filterChecked = checkedFilter,
                filterIncludeTagIds = includeTagIds,
                filterExcludeTagIds = excludeTagIds,
                activeFilterTemplateId = null,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun removeFilter(filter: ActiveFilter) = moveTo { filter.remove(it).copy(activeFilterTemplateId = null) }

    fun clearAllInstantFilters() {
        _uiState.update {
            it.copy(
                selectedAccountIds = emptySet(),
                recordDirection = RecordFilterDirection.ALL,
                filterIncludeCategoryIds = emptySet(),
                filterExcludeCategoryIds = emptySet(),
                filterChecked = null,
                filterIncludeTagIds = emptySet(),
                filterExcludeTagIds = emptySet(),
                activeFilterTemplateId = null,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun applyFilterTemplate(template: FilterTemplate?) {
        if (template == null) {
            clearAllInstantFilters()
            return
        }
        _uiState.update {
            it.copy(
                selectedAccountIds = template.accountIds,
                recordDirection = template.direction,
                filterIncludeCategoryIds = template.includeCategoryIds,
                filterExcludeCategoryIds = template.excludeCategoryIds,
                filterChecked = template.checkedFilter,
                filterIncludeTagIds = template.includeTagIds,
                filterExcludeTagIds = template.excludeTagIds,
                activeFilterTemplateId = template.id,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { refreshLocked() }
    }

    fun saveFilterTemplate(
        name: String,
        accountIds: Set<Long>,
        direction: RecordFilterDirection,
        includeCategoryIds: Set<Long>,
        excludeCategoryIds: Set<Long>,
        checkedFilter: Boolean?,
        includeTagIds: Set<Long>,
        excludeTagIds: Set<Long>,
        existingTemplateId: String? = null,
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val targetId = existingTemplateId?.takeIf { it.isNotBlank() } ?: newId()
        val isUpdate = existingTemplateId != null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    v.saveFilterTemplate(
                        CoreFilterTemplate(
                            id = targetId,
                            name = cleanName,
                            accountIds = accountIds.toList(),
                            includeCategoryIds = includeCategoryIds.toList(),
                            excludeCategoryIds = excludeCategoryIds.toList(),
                            includeTagIds = includeTagIds.toList(),
                            excludeTagIds = excludeTagIds.toList(),
                            direction = direction.name,
                            checkedFilter = checkedFilter,
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedAccountIds = accountIds,
                        recordDirection = direction,
                        filterIncludeCategoryIds = includeCategoryIds,
                        filterExcludeCategoryIds = excludeCategoryIds,
                        filterChecked = checkedFilter,
                        filterIncludeTagIds = includeTagIds,
                        filterExcludeTagIds = excludeTagIds,
                        activeFilterTemplateId = targetId,
                        snackbarMessage = if (isUpdate) tr("Updated filter template \"$cleanName\"", "Filter „$cleanName“ geändert") else tr("Saved filter template \"$cleanName\"", "Filter „$cleanName“ gespeichert"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not save template: ${e.message}", "Filter konnte nicht gespeichert werden: ${e.message}")) }
            }
        }
    }

    fun saveWalletBudget(
        existingId: String?,
        name: String,
        period: BudgetPeriod,
        amountCents: Long,
        currency: String,
        categoryIds: Set<Long>,
        accountIds: Set<Long>,
        tagIds: Set<Long>,
        notifyTrendingOver: Boolean,
        notifyOverBudget: Boolean,
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || amountCents <= 0L) return
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.saveWalletBudget(
                        CoreWalletBudget(
                            id = id,
                            name = cleanName,
                            period = period.name,
                            amountCents = amountCents,
                            currency = currency,
                            categoryIds = categoryIds.toList(),
                            accountIds = accountIds.toList(),
                            tagIds = tagIds.toList(),
                            notifyTrendingOver = notifyTrendingOver,
                            notifyOverBudget = notifyOverBudget,
                        ),
                    )
                }
                _uiState.update { it.copy(snackbarMessage = tr("Budget \"$cleanName\" saved", "Budget „$cleanName“ gespeichert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not save budget: ${e.message}", "Budget konnte nicht gespeichert werden: ${e.message}")) }
            }
        }
    }

    fun deleteWalletBudget(budgetId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.deleteWalletBudget(budgetId)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Budget deleted", "Budget gelöscht")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not delete budget: ${e.message}", "Budget konnte nicht gelöscht werden: ${e.message}")) }
            }
        }
    }

    suspend fun loadBudgetAnalysis(
        budget: WalletBudgetStatus,
        periodOffset: Int = 0,
    ): BudgetAnalysisSnapshot = withContext(Dispatchers.IO) {
        vaultMutex.withLock {
            val v = vault ?: return@withLock BudgetAnalytics.emptySnapshot(
                budget = budget,
                monthStartDay = _uiState.value.monthStartDay,
                periodOffset = periodOffset,
            )
            val today = today()
            val startDay = _uiState.value.monthStartDay
            val (earliestStart, _) = BudgetAnalytics.periodBounds(budget.period, today, startDay, periodOffset - 4)
            val (_, selEnd) = BudgetAnalytics.periodBounds(budget.period, today, startDay, periodOffset)
            val queryEnd = minOf(selEnd, today)
            val allAccounts = runCatching { v.listAccounts() }.getOrDefault(emptyList())
            val queryAccountIds = if (budget.accountIds.isNotEmpty()) {
                budget.accountIds.toList()
            } else {
                allAccounts.filter { it.includeInTotal }.map { it.id }.ifEmpty { listOf(-1L) }
            }
            val tx = v.listTransactions(
                BookingFilter(
                    accountIds = queryAccountIds,
                    categoryId = null,
                    includeSubcategories = true,
                    uncategorizedOnly = false,
                    search = null,
                    dateFrom = earliestStart.toString(),
                    dateTo = queryEnd.toString(),
                    limit = 0u,
                    offset = 0u,
                    scope = BookingScope.ALL,
                    merchantKey = null,
                    direction = BookingDirection.EXPENSE,
                    checked = null,
                    wholeDays = false,
                    withBalances = false,
                    respectInTotal = false,
                    excludeArchivedAccounts = false,
                ),
            ).transactions
            val splitsByBookingId = buildMap<Long, List<TransactionSplit>> {
                for (b in tx) {
                    if (b.splitCount > 0u) {
                        val s = runCatching { v.listTransactionSplits(b.id) }.getOrDefault(emptyList())
                        if (s.isNotEmpty()) put(b.id, s)
                    }
                }
            }
            val categories = runCatching {
                v.listCategories(earliestStart.toString(), queryEnd.toString())
            }.getOrDefault(_uiState.value.categories)
            val splitTransferUuids = _uiState.value.splitTransferLinks.map { it.splitUuid }.toSet()
            val planned = if (periodOffset == 0 && today.isBefore(selEnd)) {
                runCatching {
                    v.listPlannedPayments(today.plusDays(1).toString(), selEnd.toString(), queryAccountIds)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            BudgetAnalytics.computeBudgetAnalysis(
                budget = budget,
                bookings = tx,
                splitsByBookingId = splitsByBookingId,
                categories = categories,
                plannedPayments = planned,
                splitTransferUuids = splitTransferUuids,
                today = today,
                monthStartDay = startDay,
                periodOffset = periodOffset,
            )
        }
    }

    fun deleteFilterTemplate(templateId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.deleteFilterTemplate(templateId)
                }
                _uiState.update { state ->
                    state.copy(
                        activeFilterTemplateId = if (state.activeFilterTemplateId == templateId) null else state.activeFilterTemplateId,
                        snackbarMessage = tr("Filter template deleted", "Filter gelöscht"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not delete template: ${e.message}", "Filter konnte nicht gelöscht werden: ${e.message}")) }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        viewModelScope.launch(Dispatchers.IO) { refreshBookingsOnly() }
    }

    fun setRecordDirection(direction: RecordFilterDirection) {
        _uiState.update { it.copy(recordDirection = direction) }
        viewModelScope.launch(Dispatchers.IO) { refreshBookingsOnly() }
    }

    fun setFilterCategory(categoryId: Long?) {
        _uiState.update {
            it.copy(
                filterIncludeCategoryIds = if (categoryId != null) setOf(categoryId) else emptySet(),
                filterExcludeCategoryIds = emptySet(),
                activeFilterTemplateId = null,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { refreshBookingsOnly() }
    }

    fun togglePrivacyMode() {
        val next = !_uiState.value.privacyMode
        vaultManager.privacyMode = next
        _uiState.update { it.copy(privacyMode = next) }
    }

    fun setScreenshotProtection(enabled: Boolean) {
        vaultManager.screenshotProtection = enabled
        _uiState.update { it.copy(screenshotProtection = enabled) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        vaultManager.biometricLockEnabled = enabled
        _uiState.update { it.copy(biometricLockEnabled = enabled) }
    }

    fun lockApp() {
        if (_uiState.value.biometricLockEnabled) {
            _uiState.update { it.copy(isLocked = true) }
        }
    }

    fun unlockApp() {
        _uiState.update { it.copy(isLocked = false) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun addRecord(
        type: RecordType,
        accountId: Long,
        toAccountId: Long?,
        amountCents: Long,
        categoryId: Long?,
        counterparty: String,
        purpose: String,
        note: String,
        date: String,
        tagIds: List<Long>,
        checked: Boolean,
    ) {
        if (amountCents <= 0L) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    when (type) {
                        RecordType.EXPENSE -> {
                            val id = v.saveManualBooking(
                                accountId = accountId,
                                bookingId = null,
                                setup = ManualBookingSetup(
                                    bookingDate = date,
                                    amountCents = -amountCents,
                                    counterparty = counterparty.ifBlank { "Expense" },
                                    purpose = purpose.ifBlank { note },
                                    categoryId = categoryId,
                                    note = note,
                                ),
                            )
                            if (tagIds.isNotEmpty()) runCatching { v.setBookingTags(id, tagIds) }
                            if (checked) runCatching { v.setTransactionChecked(id, true) }
                            adjustInvestCashIfApplicable(v, accountId, -amountCents)
                        }
                        RecordType.INCOME -> {
                            val id = v.saveManualBooking(
                                accountId = accountId,
                                bookingId = null,
                                setup = ManualBookingSetup(
                                    bookingDate = date,
                                    amountCents = amountCents,
                                    counterparty = counterparty.ifBlank { "Income" },
                                    purpose = purpose.ifBlank { note },
                                    categoryId = categoryId,
                                    note = note,
                                ),
                            )
                            if (tagIds.isNotEmpty()) runCatching { v.setBookingTags(id, tagIds) }
                            if (checked) runCatching { v.setTransactionChecked(id, true) }
                            adjustInvestCashIfApplicable(v, accountId, amountCents)
                        }
                        RecordType.TRANSFER -> {
                            val targetId = toAccountId ?: return@withLock
                            val accounts = v.listAccounts()
                            val manualIds = v.listOfflineAccountIds().toSet()
                            val fromIsManual = accountId in manualIds
                            val toIsManual = targetId in manualIds
                            if (!fromIsManual && !toIsManual) {
                                _uiState.update {
                                    it.copy(snackbarMessage = tr("Both accounts are bank-synced; open a bank record to mirror it as a transfer", "Beide Konten sind mit der Bank verbunden. Öffne die Buchung und markiere sie als Umbuchung."))
                                }
                                return@withLock
                            }
                            val fromName = accounts.firstOrNull { it.id == accountId }?.name ?: "Account"
                            val toName = accounts.firstOrNull { it.id == targetId }?.name ?: "Account"
                            val transferCatId = findOrCreateTransferCategoryId(v)
                            val labelSuffix = counterparty.trim().takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

                            var outId: Long? = null
                            var inId: Long? = null

                            if (fromIsManual) {
                                outId = v.saveManualBooking(
                                    accountId = accountId,
                                    bookingId = null,
                                    setup = ManualBookingSetup(
                                        bookingDate = date,
                                        amountCents = -amountCents,
                                        counterparty = "Transfer → $toName$labelSuffix",
                                        purpose = purpose.ifBlank { note.ifBlank { "Internal transfer" } },
                                        categoryId = transferCatId,
                                        note = note,
                                    ),
                                )
                                if (tagIds.isNotEmpty()) runCatching { v.setBookingTags(outId, tagIds) }
                                if (checked) runCatching { v.setTransactionChecked(outId, true) }
                            }
                            if (toIsManual) {
                                inId = v.saveManualBooking(
                                    accountId = targetId,
                                    bookingId = null,
                                    setup = ManualBookingSetup(
                                        bookingDate = date,
                                        amountCents = amountCents,
                                        counterparty = "Transfer ← $fromName$labelSuffix",
                                        purpose = purpose.ifBlank { note.ifBlank { "Internal transfer" } },
                                        categoryId = transferCatId,
                                        note = note,
                                    ),
                                )
                                if (tagIds.isNotEmpty()) runCatching { v.setBookingTags(inId, tagIds) }
                                if (checked) runCatching { v.setTransactionChecked(inId, true) }
                            }
                            if (outId != null && inId != null) {
                                val pairs = loadTransferPairs(v).toMutableList()
                                pairs.add(TransferPair(outId, accountId, inId, targetId))
                                saveTransferPairs(v, pairs)
                            }
                        }
                    }
                }
                _uiState.update { it.copy(snackbarMessage = tr("${type.label} saved", "${type.label} gespeichert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Failed to save: ${e.message}", "Speichern fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    suspend fun searchSecurities(query: String): Result<List<SecuritySearchHit>> =
        PortfolioTracker.searchSecurities(query)

    fun setInvestmentCash(accountId: Long, newCashCents: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val acc = v.listAccounts().firstOrNull { it.id == accountId } ?: return@withLock
                    val delta = newCashCents - acc.balanceCents
                    if (delta != 0L) {
                        val newOpening = (acc.openingBalanceCents ?: 0L) + delta
                        v.setAccountOpeningBalance(accountId, newOpening, acc.openingBalanceDate)
                    }
                }
                _uiState.update { it.copy(snackbarMessage = tr("Available cash updated", "Guthaben geändert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun addTrackedPosition(
        accountId: Long,
        symbol: String,
        name: String,
        isin: String,
        shares: Double,
        avgBuyPriceCents: Long,
        exactTotalCents: Long? = null,
        purchaseDate: String,
        deductFromCash: Boolean = true,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isRefreshingPrices = true) }
            val quote = PortfolioTracker.fetchQuote(symbol).getOrNull()
            val priceCents = quote?.priceCents ?: avgBuyPriceCents
            val fxToEur = quote?.fxRateToEur ?: 1.0
            val buyPriceEur = when {
                avgBuyPriceCents > 0L -> avgBuyPriceCents
                exactTotalCents != null && exactTotalCents > 0L && shares > 0.0 ->
                    kotlin.math.round(exactTotalCents / shares).toLong()
                else -> quote?.priceEurCents ?: priceCents
            }
            val pos = TrackedPosition(
                id = newId(),
                accountId = accountId,
                symbol = symbol.trim().uppercase(),
                isin = isin,
                name = name.trim(),
                shares = shares,
                avgBuyPriceCents = buyPriceEur,
                lastPriceCents = priceCents,
                previousCloseCents = quote?.previousCloseCents ?: priceCents,
                currency = quote?.currency ?: "EUR",
                fxRateToEur = fxToEur,
                purchaseDate = purchaseDate,
                updatedUnix = quote?.updatedUnix ?: (nowMillis() / 1000L),
            )
            val bookingTotalCents = exactTotalCents?.takeIf { it > 0L } ?: pos.costBasisCents
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val existing = loadPositions(v).toMutableList()
                    val trades = loadTrades(v).toMutableList()
                    var linkedBookingId: Long? = null
                    if (deductFromCash && bookingTotalCents > 0L) {
                        linkedBookingId = recordInvestmentTradeBooking(
                            v = v,
                            accountId = accountId,
                            isBuy = true,
                            symbol = pos.symbol,
                            name = pos.name,
                            shares = pos.shares,
                            totalCents = bookingTotalCents,
                            dateIso = purchaseDate,
                        )
                    }
                    // Seed live quote metadata into existing list before recomputing from trades
                    val existingIdx = existing.indexOfFirst {
                        it.accountId == accountId && it.symbol.equals(pos.symbol, ignoreCase = true)
                    }
                    if (existingIdx < 0) {
                        existing.add(pos)
                    } else if (quote != null) {
                        existing[existingIdx] = existing[existingIdx].copy(
                            lastPriceCents = quote.priceCents,
                            previousCloseCents = quote.previousCloseCents,
                            currency = quote.currency,
                            fxRateToEur = quote.fxRateToEur,
                            updatedUnix = quote.updatedUnix,
                        )
                    }
                    trades.add(
                        PortfolioTrade(
                            id = newId(),
                            accountId = accountId,
                            symbol = pos.symbol,
                            isin = pos.isin,
                            name = pos.name,
                            isBuy = true,
                            shares = pos.shares,
                            totalCents = bookingTotalCents,
                            dateIso = purchaseDate.ifBlank { today().toString() },
                            bookingId = linkedBookingId,
                        ),
                    )
                    val recomputed = PortfolioTracker.recomputePositionsFromTrades(
                        trades = trades,
                        existingPositions = existing,
                        affectedKeys = setOf(accountId to pos.symbol.uppercase()),
                    )
                    saveTrades(v, trades)
                    savePositions(v, recomputed)
                }
                _uiState.update {
                    it.copy(
                        isRefreshingPrices = false,
                        snackbarMessage = if (quote != null) tr("Bought ${pos.symbol} with live price", "${pos.symbol} hinzugefügt, mit aktuellem Kurs") else tr("Added ${pos.symbol} (quote unavailable)", "${pos.symbol} hinzugefügt (kein Kurs verfügbar)"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(isRefreshingPrices = false, snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun updatePortfolioTrade(
        tradeId: String,
        isBuy: Boolean,
        shares: Double,
        totalCents: Long,
        dateIso: String,
    ) {
        if (shares <= 0.0 || totalCents < 0L) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val trades = loadTrades(v).toMutableList()
                    val idx = trades.indexOfFirst { it.id == tradeId }
                    if (idx < 0) return@withLock
                    val old = trades[idx]
                    val safeDate = dateIso.ifBlank { old.dateIso }
                    val safeTotal = totalCents.coerceAtLeast(0L)
                    val updated = old.copy(
                        isBuy = isBuy,
                        shares = shares,
                        totalCents = safeTotal,
                        dateIso = safeDate,
                    )
                    trades[idx] = updated

                    old.bookingId?.let { bId ->
                        val existingBooking = runCatching {
                            v.listTransactions(
                                BookingFilter(
                                    accountIds = listOf(old.accountId),
                                    categoryId = null,
                                    includeSubcategories = true,
                                    uncategorizedOnly = false,
                                    search = null,
                                    dateFrom = null,
                                    dateTo = null,
                                    limit = 0u,
                                    offset = 0u,
                                    scope = BookingScope.ALL,
                                    merchantKey = null,
                                    direction = BookingDirection.ALL,
                                    checked = null,
                                    wholeDays = false,
                                    withBalances = false,
                                    respectInTotal = false,
                                    excludeArchivedAccounts = false,
                                ),
                            ).transactions.firstOrNull { it.id == bId }
                        }.getOrNull()
                        val sharesStr = formatDecimal(shares, 4).trimEnd('0').trimEnd('.')
                        val priceEur = if (shares > 0.0) (safeTotal / 100.0) / shares else 0.0
                        val signedCents = if (isBuy) -safeTotal else safeTotal
                        runCatching {
                            v.saveManualBooking(
                                accountId = old.accountId,
                                bookingId = bId,
                                setup = ManualBookingSetup(
                                    bookingDate = safeDate,
                                    amountCents = signedCents,
                                    counterparty = "${if (isBuy) "Buy" else "Sell"} ${updated.symbol}",
                                    purpose = "${if (isBuy) "Bought" else "Sold"} $sharesStr × ${updated.name} @ ${formatDecimal(priceEur, 2)} EUR",
                                    categoryId = existingBooking?.categoryId,
                                    note = existingBooking?.note ?: "",
                                ),
                            )
                        }
                    }

                    val existingPositions = loadPositions(v)
                    val recomputed = PortfolioTracker.recomputePositionsFromTrades(
                        trades = trades,
                        existingPositions = existingPositions,
                        affectedKeys = setOf(old.accountId to old.symbol.uppercase()),
                    )
                    saveTrades(v, trades)
                    savePositions(v, recomputed)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Trade & linked transaction updated", "Order und Buchung geändert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun deletePortfolioTrade(tradeId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val trades = loadTrades(v).toMutableList()
                    val removed = trades.firstOrNull { it.id == tradeId } ?: return@withLock
                    trades.removeAll { it.id == tradeId }
                    removed.bookingId?.let { bId ->
                        runCatching { v.deleteBookings(listOf(bId)) }
                    }
                    val existing = loadPositions(v)
                    val recomputed = PortfolioTracker.recomputePositionsFromTrades(
                        trades = trades,
                        existingPositions = existing,
                        affectedKeys = setOf(removed.accountId to removed.symbol.uppercase()),
                    )
                    saveTrades(v, trades)
                    savePositions(v, recomputed)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Trade & linked transaction deleted", "Order und Buchung gelöscht")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun deleteTrackedPosition(accountId: Long, positionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val updated = loadPositions(v)
                        .filterNot { it.id == positionId }
                    savePositions(v, updated)
                    syncInvestmentAccountBalance(v, accountId, updated)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Position removed", "Anlage entfernt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun tradeTrackedPosition(
        accountId: Long,
        positionId: String,
        isBuy: Boolean,
        sharesDelta: Double,
        pricePerShareCents: Long,
        exactTotalCents: Long? = null,
        dateIso: String,
    ) {
        if (sharesDelta <= 0.0) return
        val resolvedPriceCents = when {
            pricePerShareCents > 0L -> pricePerShareCents
            exactTotalCents != null && exactTotalCents > 0L -> kotlin.math.round(exactTotalCents / sharesDelta).toLong()
            else -> return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var summaryMsg = ""
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val list = loadPositions(v).toMutableList()
                    val trades = loadTrades(v).toMutableList()
                    val idx = list.indexOfFirst { it.id == positionId }
                    if (idx < 0) return@withLock
                    val old = list[idx]

                    val effectiveShares = if (isBuy) sharesDelta else sharesDelta.coerceAtMost(old.shares)
                    val tradeTotalCents = exactTotalCents?.takeIf { it > 0L }
                        ?: kotlin.math.round(effectiveShares * resolvedPriceCents).toLong()

                    val linkedBookingId = recordInvestmentTradeBooking(
                        v = v,
                        accountId = accountId,
                        isBuy = isBuy,
                        symbol = old.symbol,
                        name = old.name,
                        shares = effectiveShares,
                        totalCents = tradeTotalCents,
                        dateIso = dateIso,
                    )

                    // If this was a legacy position with no prior trade entries, seed its opening lot first
                    val hasExistingTrades = trades.any {
                        it.accountId == accountId && it.symbol.equals(old.symbol, ignoreCase = true)
                    }
                    if (!hasExistingTrades && old.shares > 0.0) {
                        trades.add(
                            PortfolioTrade(
                                id = newId(),
                                accountId = accountId,
                                symbol = old.symbol,
                                isin = old.isin,
                                name = old.name,
                                isBuy = true,
                                shares = old.shares,
                                totalCents = old.costBasisCents,
                                dateIso = old.purchaseDate.ifBlank { "1970-01-01" },
                                bookingId = null,
                            ),
                        )
                    }

                    trades.add(
                        PortfolioTrade(
                            id = newId(),
                            accountId = accountId,
                            symbol = old.symbol,
                            isin = old.isin,
                            name = old.name,
                            isBuy = isBuy,
                            shares = effectiveShares,
                            totalCents = tradeTotalCents,
                            dateIso = dateIso.ifBlank { today().toString() },
                            bookingId = linkedBookingId,
                        ),
                    )
                    summaryMsg = if (isBuy) {
                        tr("Bought ${formatDecimal(effectiveShares, 4).trimEnd('0').trimEnd('.')} ${old.symbol}", "${formatShares(effectiveShares)} × ${old.symbol} gekauft")
                    } else {
                        tr("Sold ${formatDecimal(effectiveShares, 4).trimEnd('0').trimEnd('.')} ${old.symbol}", "${formatShares(effectiveShares)} × ${old.symbol} verkauft")
                    }

                    val recomputed = PortfolioTracker.recomputePositionsFromTrades(
                        trades = trades,
                        existingPositions = list,
                        affectedKeys = setOf(accountId to old.symbol.uppercase()),
                    )
                    saveTrades(v, trades)
                    savePositions(v, recomputed)
                }
                _uiState.update { it.copy(snackbarMessage = summaryMsg) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Trade failed: ${e.message}", "Order fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun importPortfolioTradesCsv(
        accountId: Long,
        csvText: String,
        adjustCash: Boolean,
        onDone: (String) -> Unit,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isRefreshingPrices = true) }
            try {
                val trades = PortfolioTracker.parsePortfolioTradesCsv(csvText)
                if (trades.isEmpty()) {
                    _uiState.update { it.copy(isRefreshingPrices = false) }
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        onDone(tr("No valid trades found in CSV. Expected columns: date, type, isin/symbol, shares, price_eur", "Keine gültigen Orders in der Datei. Nötige Spalten: date, type, isin/symbol, shares, price_eur"))
                    }
                    return@launch
                }

                // Resolve missing symbols from ISIN via OpenFIGI/Yahoo
                val isinToHit = mutableMapOf<String, de.girocrab.wallet.investments.SecuritySearchHit>()
                for (t in trades) {
                    if (t.symbol.isBlank() && t.isin.isNotBlank() && !isinToHit.containsKey(t.isin)) {
                        val hits = PortfolioTracker.searchSecurities(t.isin).getOrDefault(emptyList())
                        hits.firstOrNull()?.let { isinToHit[t.isin] = it }
                    }
                }

                // Resolve symbols & fetch live quotes once per unique ticker
                val resolvedSymbols = trades.map { t ->
                    t.symbol.ifBlank { isinToHit[t.isin]?.symbol ?: t.isin }
                }
                val quotes = mutableMapOf<String, de.girocrab.wallet.investments.LiveQuote>()
                for (sym in resolvedSymbols.distinct()) {
                    if (sym.isNotBlank()) {
                        PortfolioTracker.fetchQuote(sym).onSuccess { quotes[sym] = it }
                    }
                }

                var buyCount = 0
                var sellCount = 0
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val list = loadPositions(v).toMutableList()
                    val savedTrades = loadTrades(v).toMutableList()
                    val affectedKeys = mutableSetOf<Pair<Long, String>>()

                    for (idxTrade in trades.indices) {
                        val t = trades[idxTrade]
                        val sym = resolvedSymbols[idxTrade].trim().uppercase()
                        if (sym.isBlank()) continue
                        affectedKeys.add(accountId to sym)
                        val quote = quotes[sym]
                        val fallbackName = isinToHit[t.isin]?.name ?: sym
                        val displayName = t.name.ifBlank { fallbackName }
                        val unitBuyCents = if (t.priceEurCents > 0L) {
                            t.priceEurCents + kotlin.math.round(t.feesEurCents / t.shares).toLong()
                        } else {
                            quote?.priceEurCents ?: 0L
                        }
                        val grossTradeCents = t.totalEurCents
                            ?: kotlin.math.round(t.shares * t.priceEurCents).toLong()
                        val effectiveTotalCents = if (t.isBuy) {
                            (grossTradeCents + t.feesEurCents).takeIf { it > 0L }
                                ?: kotlin.math.round(t.shares * unitBuyCents).toLong()
                        } else {
                            (grossTradeCents - t.feesEurCents).coerceAtLeast(0L)
                        }

                        // Seed live quote metadata into `list` so recomputePositionsFromTrades preserves it
                        val existingIdx = list.indexOfFirst { p ->
                            p.accountId == accountId && p.symbol.equals(sym, ignoreCase = true)
                        }
                        if (existingIdx < 0 && quote != null) {
                            list.add(
                                TrackedPosition(
                                    id = newId(),
                                    accountId = accountId,
                                    symbol = sym,
                                    isin = t.isin,
                                    name = displayName,
                                    shares = t.shares,
                                    avgBuyPriceCents = unitBuyCents,
                                    lastPriceCents = quote.priceCents,
                                    previousCloseCents = quote.previousCloseCents,
                                    currency = quote.currency,
                                    fxRateToEur = quote.fxRateToEur,
                                    purchaseDate = t.dateIso,
                                    updatedUnix = quote.updatedUnix,
                                ),
                            )
                        } else if (existingIdx >= 0 && quote != null) {
                            list[existingIdx] = list[existingIdx].copy(
                                lastPriceCents = quote.priceCents,
                                previousCloseCents = quote.previousCloseCents,
                                currency = quote.currency,
                                fxRateToEur = quote.fxRateToEur,
                                updatedUnix = quote.updatedUnix,
                            )
                        }

                        if (t.isBuy) buyCount++ else sellCount++

                        val linkedBookingId = if (adjustCash && effectiveTotalCents > 0L) {
                            recordInvestmentTradeBooking(
                                v = v,
                                accountId = accountId,
                                isBuy = t.isBuy,
                                symbol = sym,
                                name = displayName,
                                shares = t.shares,
                                totalCents = effectiveTotalCents,
                                dateIso = t.dateIso,
                            )
                        } else {
                            null
                        }

                        savedTrades.add(
                            PortfolioTrade(
                                id = newId(),
                                accountId = accountId,
                                symbol = sym,
                                isin = t.isin,
                                name = displayName,
                                isBuy = t.isBuy,
                                shares = t.shares,
                                totalCents = effectiveTotalCents,
                                dateIso = t.dateIso,
                                bookingId = linkedBookingId,
                            ),
                        )
                    }

                    val recomputed = PortfolioTracker.recomputePositionsFromTrades(
                        trades = savedTrades,
                        existingPositions = list,
                        affectedKeys = affectedKeys,
                    )
                    saveTrades(v, savedTrades)
                    savePositions(v, recomputed)
                }

                val summary = tr("Imported $buyCount buy${if (buyCount == 1) "" else "s"}", "$buyCount ${if (buyCount == 1) "Kauf" else "Käufe"}") +
                    (if (sellCount > 0) tr(" & $sellCount sell${if (sellCount == 1) "" else "s"}", " und $sellCount ${if (sellCount == 1) "Verkauf" else "Verkäufe"}") else "") +
                    tr("", " importiert")
                _uiState.update { it.copy(isRefreshingPrices = false, snackbarMessage = summary) }
                refreshLocked()
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(summary) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRefreshingPrices = false, snackbarMessage = tr("CSV import failed: ${e.message}", "CSV-Import fehlgeschlagen: ${e.message}")) }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(tr("CSV import failed: ${e.message}", "CSV-Import fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    private val etfHistFetchedSymbols = MutableStateFlow(emptySet<String>())

    /** True the first time a symbol is added. */
    private fun markHistoryFetched(symbol: String): Boolean = symbol !in etfHistFetchedSymbols.getAndUpdate { it + symbol }

    /** [quiet] says nothing: the user did not ask for it. */
    fun refreshPortfolioPrices(accountId: Long? = null, quiet: Boolean = false) {
        val all = _uiState.value.trackedPositions
        val targets = if (accountId != null) all.filter { it.accountId == accountId } else all
        val tradeSymbols = _uiState.value.portfolioTrades
            .filter { accountId == null || it.accountId == accountId }
            .map { it.symbol.uppercase() }
        val allSymbols = (targets.map { it.symbol.uppercase() } + tradeSymbols).distinct()
        if (allSymbols.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isRefreshingPrices = true) }
            val quotes = mutableMapOf<String, de.girocrab.wallet.investments.LiveQuote>()
            val histBySym = mutableMapOf<String, Map<String, Long>>()
            for (sym in allSymbols) {
                PortfolioTracker.fetchQuote(sym).onSuccess { quotes[sym] = it }
                PortfolioTracker.fetchHistoricalDailyPricesEur(sym).onSuccess { hist ->
                    if (hist.isNotEmpty()) {
                        histBySym[sym] = hist
                        markHistoryFetched(sym)
                    }
                }
            }
            if (quotes.isEmpty() && histBySym.isEmpty()) {
                _uiState.update { it.copy(isRefreshingPrices = false, snackbarMessage = if (quiet) it.snackbarMessage else tr("Could not fetch live prices", "Aktuelle Kurse konnten nicht geladen werden")) }
                return@launch
            }
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    for ((sym, hist) in histBySym) {
                        v.setSetting("$KEY_ETF_HIST_PREFIX$sym", PortfolioTracker.encodeDailyPrices(hist))
                    }
                    if (quotes.isNotEmpty()) {
                        val current = loadPositions(v)
                        val updated = current.map { p ->
                            val q = quotes[p.symbol.uppercase()]
                            if (q != null) {
                                p.copy(
                                    lastPriceCents = q.priceCents,
                                    previousCloseCents = q.previousCloseCents,
                                    currency = q.currency,
                                    fxRateToEur = q.fxRateToEur,
                                    updatedUnix = q.updatedUnix,
                                )
                            } else {
                                p
                            }
                        }
                        savePositions(v, updated)
                        updated.map { it.accountId }.distinct().forEach { accId ->
                            syncInvestmentAccountBalance(v, accId, updated)
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        isRefreshingPrices = false,
                        snackbarMessage = if (quiet) it.snackbarMessage else tr("Updated ${quotes.size} live quote${if (quotes.size == 1) "" else "s"} & history", "${quotes.size} ${if (quotes.size == 1) "Kurs" else "Kurse"} aktualisiert"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(isRefreshingPrices = false, snackbarMessage = if (quiet) it.snackbarMessage else tr("Refresh error: ${e.message}", "Aktualisieren fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    private fun readInvestCash(v: Vault, accountId: Long): Long {
        return v.listAccounts().firstOrNull { it.id == accountId }?.balanceCents ?: 0L
    }

    @Suppress("UNUSED_PARAMETER")
    private fun saveInvestCash(v: Vault, accountId: Long, cashCents: Long) {
        // Available cash is derived directly from the account's real ledger (transfers + buys + sells).
    }

    @Suppress("UNUSED_PARAMETER")
    private fun adjustInvestCashIfApplicable(v: Vault, accountId: Long, deltaCents: Long) {
        // No-op: girocrab-core updates the account's cash ledger automatically for every booking.
    }

    private fun findOrCreateEtfTradesCategoryId(v: Vault): Long? {
        val cats = v.listCategories(null, null)
        val investParent = cats.firstOrNull {
            it.parentId == null && (it.role == CategoryRole.INVESTMENT || it.editName.equals("Investments", ignoreCase = true))
        }
        val parentId = investParent?.id ?: runCatching {
            v.createCategory(
                name = "Savings & investing",
                parentId = null,
                colorHex = "#E91E63",
                sfSymbol = "chart.line.uptrend.xyaxis",
            )
        }.getOrNull() ?: return null
        val existingSub = cats.firstOrNull {
            it.parentId == parentId &&
                (it.editName.equals("ETF & Stock Trades", ignoreCase = true) || it.name.equals("ETF & Stock Trades", ignoreCase = true))
        }
        return existingSub?.id ?: runCatching {
            v.createCategory(
                name = "ETF & Stock Trades",
                parentId = parentId,
                colorHex = "#26A69A",
                sfSymbol = "chart.line.uptrend.xyaxis",
            )
        }.getOrNull() ?: parentId
    }

    private fun recordInvestmentTradeBooking(
        v: Vault,
        accountId: Long,
        isBuy: Boolean,
        symbol: String,
        name: String,
        shares: Double,
        totalCents: Long,
        dateIso: String,
    ): Long? {
        if (totalCents <= 0L) return null
        val investCatId = findOrCreateEtfTradesCategoryId(v)
        val sharesStr = formatDecimal(shares, 4).trimEnd('0').trimEnd('.')
        val action = if (isBuy) "Buy" else "Sell"
        return runCatching {
            v.saveManualBooking(
                accountId = accountId,
                bookingId = null,
                setup = ManualBookingSetup(
                    bookingDate = dateIso.ifBlank { today().toString() },
                    amountCents = if (isBuy) -totalCents else totalCents,
                    counterparty = "$action $symbol",
                    purpose = "$sharesStr × $name",
                    categoryId = investCatId,
                    note = "",
                ),
            )
        }.getOrNull()
    }

    /**
     * Intentionally does NOT call `correctOfflineBalance` (which would insert synthetic
     * "Saldokorrektur" records). Investment account display balances are computed as
     * `availableCash + liveHoldingsMarketValue` in `refreshLocked()`, keeping the account's
     * Records strictly to real transfers and Buy/Sell trades.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun syncInvestmentAccountBalance(v: Vault, accountId: Long, allPositions: List<TrackedPosition>) {
        // No-op by design: never write synthetic Saldokorrektur bookings for market price updates.
    }

    fun createAccount(name: String, kind: AccountKind, currency: String, openingCents: Long) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.createOfflineAccount(name.trim(), kind, currency.uppercase(), openingCents)
                }
                dismissOnboarding()
                _uiState.update { it.copy(snackbarMessage = tr("Account \"$name\" created", "Konto „$name“ angelegt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun updateAccount(
        accountId: Long,
        name: String,
        kind: AccountKind,
        colorHex: String?,
        includeInTotal: Boolean,
        note: String,
        openingBalanceCents: Long?,
        targetBalanceCents: Long?,
    ) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val existingAcc = v.listAccounts().firstOrNull { it.id == accountId }
                    v.renameAccount(accountId, name.trim())
                    v.setAccountKind(accountId, kind)
                    v.setAccountColor(accountId, colorHex)
                    v.setAccountIncludeInTotal(accountId, includeInTotal)
                    v.setAccountNote(accountId, note)
                    if (openingBalanceCents != null) {
                        val date = existingAcc?.openingBalanceDate.orEmpty()
                        v.setAccountOpeningBalance(accountId, openingBalanceCents, date)
                        // Clear any manual investment-cash override so the new opening balance takes effect
                        if (kind == AccountKind.TIME_DEPOSIT || kind == AccountKind.BROKERAGE) {
                            v.setSetting("$KEY_INVEST_CASH_PREFIX$accountId", "")
                        }
                    } else if (targetBalanceCents == null && existingAcc != null && accountId in v.listOfflineAccountIds()) {
                        runCatching {
                            v.setAccountOpeningBalance(
                                accountId = accountId,
                                cents = existingAcc.openingBalanceCents,
                                date = existingAcc.openingBalanceDate,
                            )
                        }
                    }
                    if (targetBalanceCents != null) {
                        runCatching { v.correctOfflineBalance(accountId, targetBalanceCents) }
                    }
                }
                _uiState.update { it.copy(snackbarMessage = tr("Account updated", "Konto geändert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not update account: ${e.message}", "Konto konnte nicht geändert werden: ${e.message}")) }
            }
        }
    }

    fun archiveAccount(accountId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.setAccountArchived(accountId, true)
                }
                _uiState.update {
                    it.copy(
                        selectedAccountIds = it.selectedAccountIds - accountId,
                        snackbarMessage = tr("Account closed & archived", "Konto geschlossen"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not archive account: ${e.message}", "Konto konnte nicht geschlossen werden: ${e.message}")) }
            }
        }
    }

    fun reopenAccount(accountId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.setAccountArchived(accountId, false)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Account reopened", "Konto wieder geöffnet")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not reopen account: ${e.message}", "Konto konnte nicht wieder geöffnet werden: ${e.message}")) }
            }
        }
    }

    fun moveAccountOrder(accountId: Long, moveUp: Boolean) {
        val current = _uiState.value.accounts
        val idx = current.indexOfFirst { it.id == accountId }
        if (idx < 0) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in current.indices) return

        val reordered = current.toMutableList().apply {
            val item = removeAt(idx)
            add(targetIdx, item)
        }
        // Optimistic UI update so tapping feels instantaneous
        _uiState.update { it.copy(accounts = reordered) }

        val orderedIds = reordered.map { it.id }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    v.setSetting(KEY_ACCOUNT_ORDER, orderedIds.joinToString(","))
                    runCatching { v.reorderAccountsInGroup(null, orderedIds) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not reorder: ${e.message}", "Reihenfolge konnte nicht geändert werden: ${e.message}")) }
                refreshLocked()
            }
        }
    }

    fun deleteAccount(accountId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.deleteAccount(accountId)
                }
                _uiState.update {
                    it.copy(
                        selectedAccountIds = it.selectedAccountIds - accountId,
                        snackbarMessage = tr("Account deleted", "Konto gelöscht"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not delete account: ${e.message}", "Konto konnte nicht gelöscht werden: ${e.message}")) }
            }
        }
    }

    suspend fun earliestBookingDateForAccount(accountId: Long): String? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            vaultMutex.withLock {
                val v = vault ?: return@withLock null
                val page = v.listTransactions(
                    BookingFilter(
                        accountIds = listOf(accountId),
                        categoryId = null,
                        includeSubcategories = true,
                        uncategorizedOnly = false,
                        search = null,
                        dateFrom = null,
                        dateTo = null,
                        limit = 2000u,
                        offset = 0u,
                        scope = BookingScope.ALL,
                        merchantKey = null,
                        direction = BookingDirection.ALL,
                        checked = null,
                        wholeDays = false,
                        withBalances = false,
                        respectInTotal = false,
                        excludeArchivedAccounts = false,
                    ),
                )
                page.transactions.minOfOrNull { it.bookingDate.take(10) }
            }
        }.getOrNull()
    }

    fun mergeDuplicate(dup: PossibleDuplicate, keepBank: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.mergePossibleDuplicate(dup.bank.bookingId, dup.imported.bookingId, keepBank)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Duplicate merged", "Duplikat zusammengeführt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Merge failed: ${e.message}", "Zusammenführen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun dismissDuplicate(dup: PossibleDuplicate) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.dismissPossibleDuplicate(dup.bank.bookingId, dup.imported.bookingId)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Kept both records", "Beide Buchungen behalten")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Dismiss failed: ${e.message}", "Das hat nicht geklappt: ${e.message}")) }
            }
        }
    }

    fun mergeAllDuplicates() {
        val list = _uiState.value.possibleDuplicates
        if (list.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var merged = 0
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    for (dup in list) {
                        runCatching {
                            v.mergePossibleDuplicate(dup.bank.bookingId, dup.imported.bookingId, true)
                            merged++
                        }
                    }
                }
                _uiState.update { it.copy(snackbarMessage = tr("Merged $merged duplicate${if (merged == 1) "" else "s"}", "$merged ${if (merged == 1) "Duplikat" else "Duplikate"} zusammengeführt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Merge all failed: ${e.message}", "Zusammenführen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    suspend fun previewFileImport(
        bytes: ByteArray,
        fileName: String,
        targetAccountId: Long?,
    ): Result<de.girocrab.wallet.core.MoneyMoneyImportPreview> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            vaultMutex.withLock {
                val v = vault ?: error("Vault not open")
                val processed = CsvImport.preprocessWalletCsvIfApplicable(bytes, fileName)
                v.previewMoneymoneyImport(processed, fileName, targetAccountId)
            }
        }
    }

    fun importFileIntoAccount(
        bytes: ByteArray,
        fileName: String,
        targetAccountId: Long?,
        customAccountName: String? = null,
        onComplete: (String) -> Unit,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val summary = vaultMutex.withLock {
                    val v = vault ?: error("Vault not open")
                    val multiByAccount = CsvImport.splitWalletCsvByAccount(bytes, fileName)
                    if (multiByAccount != null && targetAccountId == null) {
                        var totalImported = 0
                        var totalDupes = 0
                        var accountsCreated = 0
                        for ((accName, accBytes) in multiByAccount) {
                            val existingId = v.listAccounts()
                                .firstOrNull { it.name.equals(accName, ignoreCase = true) }
                                ?.id
                            val processedBytes = CsvImport.preprocessWalletCsvIfApplicable(accBytes, "$accName.csv")
                            val imported = v.importMoneymoneyData(
                                data = processedBytes,
                                fileName = "$accName.csv",
                                targetAccountId = existingId,
                                preserveCategories = true,
                                preserveNotes = true,
                            )
                            totalImported += imported.imported.toInt()
                            totalDupes += imported.duplicates.toInt()
                            if (imported.accountCreated) accountsCreated++
                        }
                        runCatching { CsvImport.reconcileImportedCategories(v) }
                        runCatching { reconcileTransferPairs(v, force = true) }
                        runCatching { AutoCategorizer.categorizeNew(v) }
                        runCatching { v.setSetting(KEY_ONBOARDING_DISMISSED, "1") }
                        tr("Imported $totalImported records across ${multiByAccount.size} accounts", "$totalImported Buchungen in ${multiByAccount.size} Konten importiert") +
                            if (totalDupes > 0) tr(" ($totalDupes duplicates skipped)", " ($totalDupes waren schon vorhanden)") else ""
                    } else {
                        val effectiveBytes = if (multiByAccount != null && targetAccountId != null) {
                            val targetName = v.listAccounts().firstOrNull { it.id == targetAccountId }?.name
                            multiByAccount.entries.firstOrNull {
                                targetName != null && it.key.equals(targetName, ignoreCase = true)
                            }?.value ?: bytes
                        } else {
                            bytes
                        }
                        val processedBytes = CsvImport.preprocessWalletCsvIfApplicable(effectiveBytes, fileName)
                        val imported = v.importMoneymoneyData(
                            data = processedBytes,
                            fileName = fileName,
                            targetAccountId = targetAccountId,
                            preserveCategories = true,
                            preserveNotes = true,
                        )
                        runCatching { CsvImport.reconcileImportedCategories(v) }
                        runCatching { reconcileTransferPairs(v, force = true) }
                        runCatching { AutoCategorizer.categorizeNew(v) }
                        if (targetAccountId == null && !customAccountName.isNullOrBlank()) {
                            runCatching { v.renameAccount(imported.accountId, customAccountName.trim()) }
                        }
                        if (imported.accountCreated) {
                            tr("Created account & imported ${imported.imported} records", "Konto angelegt und ${imported.imported} Buchungen importiert")
                        } else {
                            tr("Imported ${imported.imported} new (${imported.duplicates} duplicates skipped)", "${imported.imported} neue Buchungen importiert (${imported.duplicates} waren schon vorhanden)")
                        }
                    }
                }
                _uiState.update { it.copy(snackbarMessage = summary) }
                refreshLocked()
                kotlinx.coroutines.withContext(Dispatchers.Main) { onComplete(summary) }
            } catch (e: Exception) {
                val err = tr("Import failed: ${e.message ?: e::class.simpleName}", "Import fehlgeschlagen: ${e.message ?: e::class.simpleName}")
                _uiState.update { it.copy(snackbarMessage = err) }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onComplete(err) }
            }
        }
    }

    fun dismissOnboarding() {
        _uiState.update { it.copy(onboardingDismissed = true) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                vaultMutex.withLock {
                    vault?.setSetting(KEY_ONBOARDING_DISMISSED, "1")
                }
            }
        }
    }

    fun importFromBudgetBakersApi(
        token: String,
        onProgress: (String) -> Unit,
        onDone: (Result<String>) -> Unit,
    ) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            onDone(Result.failure(IllegalArgumentException(tr("Please paste your Wallet API token.", "Füge zuerst deinen API-Token aus Wallet ein."))))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            suspend fun report(msg: String) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onProgress(msg) }
            }
            try {
                report(tr("Fetching accounts from BudgetBakers…", "Konten werden von BudgetBakers geladen …"))
                val bbAccounts = BudgetBakersApiImporter.fetchAccounts(cleanToken)
                if (bbAccounts.isEmpty()) {
                    throw IllegalStateException(tr("No accounts returned by BudgetBakers API.", "BudgetBakers hat keine Konten geliefert."))
                }
                report(tr("Found ${bbAccounts.size} accounts — fetching records…", "${bbAccounts.size} Konten gefunden, Buchungen werden geladen …"))
                val allRecords = BudgetBakersApiImporter.fetchAllRecords(cleanToken) { fetched ->
                    viewModelScope.launch(Dispatchers.Main) {
                        onProgress(tr("Fetched $fetched records…", "$fetched Buchungen geladen …"))
                    }
                }
                report(tr("Fetching labels, categories & budgets…", "Labels, Kategorien und Budgets werden geladen …"))
                val bbLabels = runCatching { BudgetBakersApiImporter.fetchLabels(cleanToken) }.getOrDefault(emptyList())
                val bbCategories = runCatching { BudgetBakersApiImporter.fetchCategories(cleanToken) }.getOrDefault(emptyList())
                val bbBudgets = runCatching { BudgetBakersApiImporter.fetchBudgets(cleanToken) }.getOrDefault(emptyList())

                val recordsByAccount = allRecords.groupBy { it.accountId }

                var createdAccounts = 0
                var matchedAccounts = 0
                var importedRecords = 0
                var duplicateRecords = 0
                var importedLabels = 0
                var importedBudgets = 0

                vaultMutex.withLock {
                    val v = vault ?: error("Vault not open")
                    val existingAccounts = v.listAccounts()
                    val offlineIds = v.listOfflineAccountIds().toSet()

                    // 1. Ensure custom categories from BudgetBakers exist under their matched parent
                    if (bbCategories.isNotEmpty()) {
                        val bbCatById = bbCategories.associateBy { it.id }
                        val localCats = v.listCategories(null, null).toMutableList()
                        val localByName = localCats.associateBy { it.editName.ifBlank { it.name }.lowercase() }.toMutableMap()
                        // Parents first, then children
                        val orderedBbCats = bbCategories.sortedBy { if (it.parentId == null) 0 else 1 }
                        for (cat in orderedBbCats) {
                            // A category of ours covers it; the import creates it if the user removed it
                            if (!cat.isCustom && CategoryCatalog.forImportedName(cat.name, false) != null) continue
                            if (localByName.containsKey(cat.name.lowercase())) continue
                            val parentLocalId = cat.parentId?.let { pid ->
                                bbCatById[pid]?.let { CategoryCatalog.findLocal(localCats, it.name, false)?.id }
                            }
                            val color = cat.colorHex ?: parentLocalId?.let { pid ->
                                localCats.firstOrNull { it.id == pid }?.colorHex
                            } ?: "#00B87C"
                            val createdId = runCatching {
                                v.createCategory(cat.name.trim(), parentLocalId, "category", color)
                            }.getOrNull()
                            if (createdId != null) {
                                val refreshed = v.listCategories(null, null)
                                refreshed.firstOrNull { it.id == createdId }?.let { created ->
                                    localCats.add(created)
                                    localByName[created.editName.ifBlank { created.name }.lowercase()] = created
                                }
                            }
                        }
                    }

                    // 2. Create/reuse labels (tags) and build bbLabelId -> localTagId map
                    val bbLabelIdToLocalId = mutableMapOf<String, Long>()
                    if (bbLabels.isNotEmpty()) {
                        val existingTagsByName = v.listTags()
                            .associateBy { it.name.lowercase() }
                            .toMutableMap()
                        for (lbl in bbLabels) {
                            val key = lbl.name.trim().lowercase()
                            if (key.isEmpty()) continue
                            val tag = existingTagsByName[key] ?: runCatching {
                                v.createTag(lbl.name.trim(), lbl.colorHex ?: "#00B87C")
                            }.getOrNull()?.also { created ->
                                existingTagsByName[key] = created
                                importedLabels++
                            }
                            if (tag != null) {
                                bbLabelIdToLocalId[lbl.id] = tag.id
                                if (lbl.archived && !tag.archived) {
                                    runCatching { v.setTagArchived(tag.id, true) }
                                }
                            }
                        }
                    }

                    // 3. Create/match accounts & import records
                    val bbAccountIdToLocalId = mutableMapOf<String, Long>()
                    bbAccounts.forEachIndexed { idx, acc ->
                        report(tr("Importing ${acc.name} (${idx + 1}/${bbAccounts.size})…", "${acc.name} wird importiert (${idx + 1}/${bbAccounts.size}) …"))
                        val kind = if (acc.isInvestmentAccount) {
                            AccountKind.TIME_DEPOSIT
                        } else {
                            BudgetBakersApiImporter.mapAccountKind(acc.accountType)
                        }
                        val existing = existingAccounts.firstOrNull {
                            it.id in offlineIds &&
                                it.name.equals(acc.name, ignoreCase = true) &&
                                it.currency.equals(acc.currency, ignoreCase = true)
                        }
                        val accountId = if (existing != null) {
                            matchedAccounts++
                            existing.id
                        } else {
                            createdAccounts++
                            v.createOfflineAccount(
                                name = acc.name,
                                kind = kind,
                                currency = acc.currency.uppercase(),
                                openingCents = acc.initialBalanceCents,
                            )
                        }
                        bbAccountIdToLocalId[acc.id] = accountId
                        runCatching { v.setAccountKind(accountId, kind) }
                        if (!acc.colorHex.isNullOrBlank()) {
                            runCatching { v.setAccountColor(accountId, acc.colorHex) }
                        }
                        runCatching { v.setAccountIncludeInTotal(accountId, !acc.excludeFromStats) }

                        val accRecords = recordsByAccount[acc.id].orEmpty()
                        if (accRecords.isNotEmpty()) {
                            val csvBytes = BudgetBakersApiImporter.recordsToWalletCsv(acc.name, accRecords)
                            val safeName = "${acc.name.replace(Regex("[^A-Za-z0-9._-]+"), "_")}.csv"
                            val processed = CsvImport.preprocessWalletCsvIfApplicable(csvBytes, safeName)
                            val res = v.importMoneymoneyData(
                                data = processed,
                                fileName = safeName,
                                targetAccountId = accountId,
                                preserveCategories = true,
                                preserveNotes = true,
                            )
                            importedRecords += res.imported.toInt()
                            duplicateRecords += res.duplicates.toInt()
                        }
                        // Compute exact initial/opening balance:
                        // BudgetBakers /v1/api/accounts returns `balance` (current balance) rather than
                        // `initialBalance`, so opening = targetBalance - sum(importedBookings).
                        val targetBalanceCents = acc.currentBalanceCents
                        val computedOpeningCents = if (targetBalanceCents != null) {
                            // Reset opening to 0 first to read exact sum of bookings in girocrab-core
                            runCatching { v.setAccountOpeningBalance(accountId, 0L, "") }
                            val bookingsSumCents = v.listAccounts().firstOrNull { it.id == accountId }?.balanceCents ?: 0L
                            targetBalanceCents - bookingsSumCents
                        } else {
                            acc.initialBalanceCents
                        }
                        runCatching {
                            v.setAccountOpeningBalance(accountId, computedOpeningCents, "")
                        }
                        if (acc.archived) {
                            runCatching { v.setAccountArchived(accountId, true) }
                        }
                    }

                    report(tr("Reconciling categories & transfers…", "Kategorien und Umbuchungen werden zugeordnet …"))
                    runCatching { CsvImport.reconcileImportedCategories(v) }
                    runCatching { reconcileTransferPairs(v, force = true) }
                    runCatching { AutoCategorizer.categorizeNew(v) }

                    // 4. Map bbCategoryId -> localCategoryId and upsert budgets
                    if (bbBudgets.isNotEmpty()) {
                        val localCats = v.listCategories(null, null)
                        val bbNames = bbCategories.associate { it.id to it.name }
                        val bbCatIdToLocalId = mutableMapOf<String, Long>()
                        for (cat in bbCategories) {
                            val isIncome = bbNames[cat.parentId].equals("Income", ignoreCase = true)
                            CategoryCatalog.findLocal(localCats, cat.name, isIncome)?.let { local ->
                                bbCatIdToLocalId[cat.id] = local.id
                            }
                        }
                        for (budget in bbBudgets) {
                            if (budget.amountCents <= 0L) continue
                            val mappedCatIds = budget.categoryIds.mapNotNull { bbCatIdToLocalId[it] }.distinct()
                            val mappedAccIds = budget.accountIds.mapNotNull { bbAccountIdToLocalId[it] }.distinct()
                            val mappedTagIds = budget.labelIds.mapNotNull { bbLabelIdToLocalId[it] }.distinct()
                            val budgetId = if (budget.id.isNotBlank()) "bb-${budget.id}" else newId()
                            val saved = runCatching {
                                v.saveWalletBudget(
                                    CoreWalletBudget(
                                        id = budgetId,
                                        name = budget.name,
                                        period = budget.period,
                                        amountCents = budget.amountCents,
                                        currency = budget.currency.ifBlank { "EUR" },
                                        categoryIds = mappedCatIds,
                                        accountIds = mappedAccIds,
                                        tagIds = mappedTagIds,
                                        notifyTrendingOver = false,
                                        notifyOverBudget = false,
                                    ),
                                )
                            }.isSuccess
                            if (saved) importedBudgets++
                        }
                    }

                    v.setSetting(KEY_ONBOARDING_DISMISSED, "1")
                }

                val dateSpan = allRecords.mapNotNull { it.recordDateIso.take(10).takeIf { d -> d.length == 10 } }
                    .let { ds -> if (ds.isNotEmpty()) " (${ds.min()} → ${ds.max()})" else "" }
                val parts = mutableListOf(
                    tr("${bbAccounts.size} account${if (bbAccounts.size == 1) "" else "s"}", "${bbAccounts.size} ${if (bbAccounts.size == 1) "Konto" else "Konten"}"),
                    tr("$importedRecords record${if (importedRecords == 1) "" else "s"}$dateSpan", "$importedRecords ${if (importedRecords == 1) "Buchung" else "Buchungen"}$dateSpan"),
                )
                if (importedLabels > 0) parts.add(tr("$importedLabels label${if (importedLabels == 1) "" else "s"}", "$importedLabels ${if (importedLabels == 1) "Label" else "Labels"}"))
                if (importedBudgets > 0) parts.add(tr("$importedBudgets budget${if (importedBudgets == 1) "" else "s"}", "$importedBudgets ${if (importedBudgets == 1) "Budget" else "Budgets"}"))
                val joined = if (parts.size <= 2) {
                    parts.joinToString(", ")
                } else {
                    parts.dropLast(1).joinToString(", ") + " & " + parts.last()
                }
                val summary = buildString {
                    append(tr("Imported $joined", "Importiert: $joined"))
                    if (duplicateRecords > 0) append(tr(" ($duplicateRecords duplicates skipped)", " ($duplicateRecords waren schon vorhanden)"))
                }
                _uiState.update { it.copy(onboardingDismissed = true, snackbarMessage = summary) }
                refreshLocked()
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(Result.success(summary)) }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(Result.failure(e)) }
            }
        }
    }

    fun updateBookingCategory(bookingId: Long, categoryId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    v.setTransactionCategory(bookingId, categoryId)
                    if (categoryId != null) {
                        runCatching { v.setTransactionChecked(bookingId, true) }
                    }
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun updateBookingNote(bookingId: Long, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.updateTransactionNote(bookingId, note)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Note updated", "Notiz geändert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun createTag(name: String, colorHex: String = "#00B87C", onCreated: ((Long) -> Unit)? = null) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val created = vaultMutex.withLock {
                    vault?.createTag(clean, colorHex)
                }
                if (created != null) {
                    refreshLocked()
                    onCreated?.let { cb ->
                        kotlinx.coroutines.withContext(Dispatchers.Main) { cb(created.id) }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not create label: ${e.message}", "Label konnte nicht angelegt werden: ${e.message}")) }
            }
        }
    }

    suspend fun loadBookingSplits(bookingId: Long): List<TransactionSplit> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                vaultMutex.withLock {
                    vault?.listTransactionSplits(bookingId).orEmpty()
                }
            }.getOrDefault(emptyList())
        }

    fun saveRecordFull(
        booking: Booking,
        newSignedAmountCents: Long,
        newDate: String,
        newCategoryId: Long?,
        newCounterparty: String,
        newPurpose: String,
        newNote: String,
        newTagIds: List<Long>,
        newChecked: Boolean,
        splits: List<TransactionSplitInput>?,
        splitTransfers: List<SplitTransferSpec> = emptyList(),
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val isManual = booking.accountId in _uiState.value.manualAccountIds
                    if (isManual) {
                        v.saveManualBooking(
                            accountId = booking.accountId,
                            bookingId = booking.id,
                            setup = ManualBookingSetup(
                                bookingDate = newDate,
                                amountCents = newSignedAmountCents,
                                counterparty = newCounterparty.ifBlank { booking.counterparty },
                                purpose = newPurpose,
                                categoryId = if (splits.isNullOrEmpty()) newCategoryId else null,
                                note = newNote,
                            ),
                        )
                        // If this is a pure (non-split) booking linked to a paired manual transfer leg, keep date/amount/note in sync
                        if (splits == null && booking.splitCount == 0u) {
                            val pairs = loadTransferPairs(v)
                            val peerPair = pairs.firstOrNull { it.aId == booking.id || it.bId == booking.id }
                            if (peerPair != null) {
                                val (peerId, peerAccountId) = if (peerPair.aId == booking.id) {
                                    peerPair.bId to peerPair.bAccountId
                                } else {
                                    peerPair.aId to peerPair.aAccountId
                                }
                                val manualIds = v.listOfflineAccountIds().toSet()
                                if (peerAccountId in manualIds) {
                                    val peerBooking = runCatching {
                                        v.listTransactions(
                                            BookingFilter(
                                                accountIds = listOf(peerAccountId),
                                                categoryId = null,
                                                includeSubcategories = true,
                                                uncategorizedOnly = false,
                                                search = null,
                                                dateFrom = null,
                                                dateTo = null,
                                                limit = 500u,
                                                offset = 0u,
                                                scope = BookingScope.ALL,
                                                merchantKey = null,
                                                direction = BookingDirection.ALL,
                                                checked = null,
                                                wholeDays = false,
                                                withBalances = false,
                                                respectInTotal = false,
                                                excludeArchivedAccounts = false,
                                            ),
                                        ).transactions.firstOrNull { it.id == peerId }
                                    }.getOrNull()
                                    if (peerBooking != null) {
                                        runCatching {
                                            v.saveManualBooking(
                                                accountId = peerAccountId,
                                                bookingId = peerId,
                                                setup = ManualBookingSetup(
                                                    bookingDate = newDate,
                                                    amountCents = -newSignedAmountCents,
                                                    counterparty = peerBooking.counterparty,
                                                    purpose = newPurpose.ifBlank { peerBooking.purpose },
                                                    categoryId = peerBooking.categoryId,
                                                    note = newNote,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        v.updateTransactionText(booking.id, newCounterparty.ifBlank { booking.counterparty }, newPurpose)
                        v.updateTransactionNote(booking.id, newNote)
                        if (splits.isNullOrEmpty()) {
                            v.setTransactionCategory(booking.id, newCategoryId)
                            unlinkSyncedTransfer(v, booking.id, newCategoryId)
                        }
                    }
                    val effectiveChecked = if (!booking.checked && !newChecked) true else newChecked
                    v.setTransactionChecked(booking.id, effectiveChecked)
                    if (splits != null) {
                        val transferCatId = if (splitTransfers.isNotEmpty()) findOrCreateTransferCategoryId(v) else null
                        val transferIndices = splitTransfers.map { it.partIndex }.toSet()
                        val resolvedSplits = if (transferCatId != null) {
                            splits.mapIndexed { idx, sp ->
                                if (idx in transferIndices) sp.copy(categoryId = transferCatId) else sp
                            }
                        } else {
                            splits
                        }
                        v.setTransactionSplits(booking.id, resolvedSplits)
                        val savedSplits = v.listTransactionSplits(booking.id)

                        // Reconcile native split_transfer_links 1:1 by authoritative SQLite split.uuid:
                        // update existing mirrors, create new ones, and delete removed ones.
                        val accounts = v.listAccounts()
                        val fromName = accounts.firstOrNull { it.id == booking.accountId }?.name ?: booking.accountName
                        val existingLinks = v.listSplitTransferLinks().filter { it.parentBookingId == booking.id }
                        val existingByUuid = existingLinks.associateBy { it.splitUuid }
                        val newLinks = mutableListOf<CoreSplitTransferLink>()
                        val retainedMirrorIds = mutableSetOf<Long>()

                        if (splitTransfers.isNotEmpty() && transferCatId != null) {
                            for (spec in splitTransfers) {
                                if (spec.signedPartCents == 0L || spec.targetAccountId == booking.accountId) continue
                                val splitUuid = savedSplits.getOrNull(spec.partIndex)?.uuid?.takeIf { it.isNotBlank() } ?: continue
                                val mirroredAmount = -spec.signedPartCents
                                val arrow = if (mirroredAmount >= 0L) "←" else "→"
                                val existing = existingByUuid[splitUuid]
                                val mirrorId = if (existing != null && existing.targetAccountId == spec.targetAccountId) {
                                    retainedMirrorIds.add(existing.mirrorBookingId)
                                    runCatching {
                                        v.saveManualBooking(
                                            accountId = spec.targetAccountId,
                                            bookingId = existing.mirrorBookingId,
                                            setup = ManualBookingSetup(
                                                bookingDate = newDate.ifBlank { booking.bookingDate.take(10) },
                                                amountCents = mirroredAmount,
                                                counterparty = "Transfer $arrow $fromName",
                                                purpose = spec.note.ifBlank { "Split transfer from $fromName" },
                                                categoryId = transferCatId,
                                                note = newNote,
                                            ),
                                        )
                                    }
                                    existing.mirrorBookingId
                                } else {
                                    val createdId = v.saveManualBooking(
                                        accountId = spec.targetAccountId,
                                        bookingId = null,
                                        setup = ManualBookingSetup(
                                            bookingDate = newDate.ifBlank { booking.bookingDate.take(10) },
                                            amountCents = mirroredAmount,
                                            counterparty = "Transfer $arrow $fromName",
                                            purpose = spec.note.ifBlank { "Split transfer from $fromName" },
                                            categoryId = transferCatId,
                                            note = newNote,
                                        ),
                                    )
                                    runCatching { v.setTransactionChecked(createdId, true) }
                                    createdId
                                }
                                newLinks.add(
                                    CoreSplitTransferLink(
                                        splitUuid = splitUuid,
                                        parentBookingId = booking.id,
                                        parentAccountId = booking.accountId,
                                        mirrorBookingId = mirrorId,
                                        targetAccountId = spec.targetAccountId,
                                    ),
                                )
                            }
                        }

                        // Delete any orphaned mirror legs whose split transfer part was removed or retargeted
                        val orphanMirrorIds = existingLinks
                            .map { it.mirrorBookingId }
                            .filterNot { it in retainedMirrorIds }
                        if (orphanMirrorIds.isNotEmpty()) {
                            runCatching { v.deleteBookings(orphanMirrorIds) }
                        }
                        v.replaceSplitTransferLinksForParent(booking.id, newLinks)
                    }
                    val hasSplitsNow = !splits.isNullOrEmpty() || (splits == null && booking.splitCount > 0u)
                    if (!hasSplitsNow && newTagIds.toSet() != booking.tags.map { it.id }.toSet()) {
                        v.setBookingTags(booking.id, newTagIds)
                    }
                }
                _uiState.update { it.copy(snackbarMessage = tr("Record updated", "Buchung geändert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not update: ${e.message}", "Ändern fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun markBookingRecurring(bookingId: Long, interval: RecurrenceInterval) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.markBookingRecurring(bookingId, interval, emptyList())
                }
                _uiState.update { it.copy(snackbarMessage = tr("Marked as recurring (${interval.name.lowercase()})", "Als wiederkehrend markiert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not mark recurring: ${e.message}", "Das hat nicht geklappt: ${e.message}")) }
            }
        }
    }

    fun duplicateBooking(booking: Booking) {
        if (booking.accountId !in _uiState.value.manualAccountIds) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val id = v.saveManualBooking(
                        accountId = booking.accountId,
                        bookingId = null,
                        setup = ManualBookingSetup(
                            bookingDate = today().toString(),
                            amountCents = booking.amountCents,
                            counterparty = booking.counterparty,
                            purpose = booking.purpose,
                            categoryId = booking.categoryId,
                            note = booking.note,
                        ),
                    )
                    val tagIds = booking.tags.map { it.id }
                    if (tagIds.isNotEmpty()) runCatching { v.setBookingTags(id, tagIds) }
                    adjustInvestCashIfApplicable(v, booking.accountId, booking.amountCents)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Record duplicated for today", "Buchung mit heutigem Datum dupliziert")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Duplicate failed: ${e.message}", "Duplizieren fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun toggleBookingChecked(bookingId: Long, checked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.setTransactionChecked(bookingId, checked)
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun updateTransfer(
        booking: Booking,
        newFromAccountId: Long,
        newToAccountId: Long,
        absAmountCents: Long,
        newDate: String,
        newLabel: String,
        newPurpose: String,
        newNote: String,
        newTagIds: List<Long>,
        newChecked: Boolean,
    ) {
        if (absAmountCents <= 0L || newFromAccountId == newToAccountId) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var message = tr("Transfer updated", "Umbuchung geändert")
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val accounts = v.listAccounts()
                    val manualIds = v.listOfflineAccountIds().toSet()
                    val fromIsManual = newFromAccountId in manualIds
                    val toIsManual = newToAccountId in manualIds
                    if (booking.accountId !in manualIds) {
                        // The bank decides on which side a synced record is
                        val ownSide = if (booking.amountCents < 0L) newFromAccountId else newToAccountId
                        require(ownSide == booking.accountId) { "The account of a bank record can't be changed" }
                    }

                    val fromName = accounts.firstOrNull { it.id == newFromAccountId }?.name ?: "Account"
                    val toName = accounts.firstOrNull { it.id == newToAccountId }?.name ?: "Account"
                    val transferCatId = findOrCreateTransferCategoryId(v)
                    val cleanLabel = newLabel.trim()
                        .removePrefix("Transfer → ")
                        .removePrefix("Transfer ← ")
                        .let { s ->
                            val dotIdx = s.indexOf(" · ")
                            if (dotIdx >= 0) s.substring(dotIdx + 3).trim() else ""
                        }
                    val labelSuffix = if (cleanLabel.isNotBlank()) " · $cleanLabel" else ""

                    val pairs = loadTransferPairs(v).toMutableList()
                    val existingPair = pairs.firstOrNull { it.aId == booking.id || it.bId == booking.id }
                    if (existingPair != null) {
                        pairs.remove(existingPair)
                    }

                    // Determine old manual leg IDs to update or replace
                    val oldIdsByAcc = mutableMapOf<Long, Long>()
                    if (existingPair != null) {
                        oldIdsByAcc[existingPair.aAccountId] = existingPair.aId
                        oldIdsByAcc[existingPair.bAccountId] = existingPair.bId
                    } else {
                        oldIdsByAcc[booking.accountId] = booking.id
                    }

                    // Delete any old manual legs whose account is no longer part of this transfer
                    val obsoleteManualIds = oldIdsByAcc
                        .filter { (accId, _) -> accId in manualIds && accId != newFromAccountId && accId != newToAccountId }
                        .values
                        .toList()
                    if (obsoleteManualIds.isNotEmpty()) {
                        runCatching { v.deleteBookings(obsoleteManualIds) }
                    }

                    // A bank leg is never created, only linked: the record comes from the bank sync
                    fun linkBankLeg(accountId: Long, signedCents: Long): Long? {
                        val known = oldIdsByAcc[accountId]
                        val id = known ?: run {
                            if (accountId == 0L) return null
                            val taken = pairs.flatMap { listOf(it.aId, it.bId) }.toSet() + booking.id
                            findTransferCounterpart(bookingsOf(v, accountId), signedCents, booking.currency, newDate, taken)?.id
                        } ?: return null
                        v.setTransactionCategory(id, transferCatId)
                        // The other bank record keeps its own note, unless a manual leg mirrors it
                        if (id == booking.id || (known != null && (fromIsManual || toIsManual))) {
                            runCatching { v.updateTransactionNote(id, newNote) }
                        }
                        if (id == booking.id) {
                            v.updateTransactionText(id, newLabel.ifBlank { booking.counterparty }, newPurpose)
                            runCatching { v.setBookingTags(id, newTagIds) }
                        }
                        runCatching { v.setTransactionChecked(id, if (!booking.checked && !newChecked) true else newChecked) }
                        return id
                    }

                    val effectiveChecked = if (!booking.checked && !newChecked) true else newChecked
                    val outId: Long? = if (fromIsManual) {
                        val reuseId = oldIdsByAcc[newFromAccountId]
                        val id = v.saveManualBooking(
                            accountId = newFromAccountId,
                            bookingId = reuseId,
                            setup = ManualBookingSetup(
                                bookingDate = newDate,
                                amountCents = -absAmountCents,
                                counterparty = "Transfer → $toName$labelSuffix",
                                purpose = newNote.ifBlank { "Internal transfer" },
                                categoryId = transferCatId,
                                note = newNote,
                            ),
                        )
                        runCatching { v.setBookingTags(id, newTagIds) }
                        runCatching { v.setTransactionChecked(id, effectiveChecked) }
                        id
                    } else {
                        linkBankLeg(newFromAccountId, -absAmountCents)
                    }

                    val inId: Long? = if (toIsManual) {
                        val reuseId = oldIdsByAcc[newToAccountId]
                        val id = v.saveManualBooking(
                            accountId = newToAccountId,
                            bookingId = reuseId,
                            setup = ManualBookingSetup(
                                bookingDate = newDate,
                                amountCents = absAmountCents,
                                counterparty = "Transfer ← $fromName$labelSuffix",
                                purpose = newNote.ifBlank { "Internal transfer" },
                                categoryId = transferCatId,
                                note = newNote,
                            ),
                        )
                        runCatching { v.setBookingTags(id, newTagIds) }
                        runCatching { v.setTransactionChecked(id, effectiveChecked) }
                        id
                    } else {
                        linkBankLeg(newToAccountId, absAmountCents)
                    }

                    if (outId != null && inId != null) {
                        pairs.add(TransferPair(outId, newFromAccountId, inId, newToAccountId))
                    } else if (newFromAccountId != 0L && newToAccountId != 0L) {
                        val missing = if (outId == null) fromName else toName
                        message = tr("Marked as transfer. No clear match found in $missing", "Als Umbuchung markiert. Keine eindeutige Gegenbuchung in $missing gefunden")
                    } else {
                        message = tr("Marked as transfer", "Als Umbuchung markiert")
                    }
                    saveTransferPairs(v, pairs)
                }
                _uiState.update { it.copy(snackbarMessage = message) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not update transfer: ${e.message}", "Umbuchung konnte nicht geändert werden: ${e.message}")) }
            }
        }
    }

    fun deleteBooking(bookingId: Long) {
        deleteBookings(listOf(bookingId))
    }

    fun deleteBookings(bookingIds: List<Long>) {
        if (bookingIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var skippedTrades = 0
                var deletedCount = 0
                var deletedPairedTransfers = 0
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val trades = loadTrades(v)
                    val tradeBookingIds = trades.mapNotNull { it.bookingId }.toSet()
                    val deletableInput = bookingIds.filterNot { it in tradeBookingIds }
                    skippedTrades = bookingIds.size - deletableInput.size
                    if (deletableInput.isEmpty()) {
                        return@withLock
                    }
                    deletedCount = deletableInput.size

                    val manualIds = v.listOfflineAccountIds().toSet()
                    val pairs = loadTransferPairs(v)
                    val idsToDelete = deletableInput.toMutableSet()

                    // If deleting one leg of a linked transfer, also delete its paired manual leg
                    for (p in pairs) {
                        val aHit = p.aId in idsToDelete
                        val bHit = p.bId in idsToDelete
                        if (aHit && !bHit && p.bAccountId in manualIds && p.bId !in tradeBookingIds) {
                            idsToDelete.add(p.bId)
                            deletedPairedTransfers++
                        } else if (bHit && !aHit && p.aAccountId in manualIds && p.aId !in tradeBookingIds) {
                            idsToDelete.add(p.aId)
                            deletedPairedTransfers++
                        }
                    }

                    // If deleting a parent split booking, also delete its mirrored split-transfer legs;
                    // if deleting a mirror leg, only unlink it (never delete the parent split booking).
                    val orphanSplitMirrors = v.deleteSplitTransferLinksForBookings(idsToDelete.toList())
                    for (mId in orphanSplitMirrors) {
                        if (mId !in tradeBookingIds) idsToDelete.add(mId)
                    }

                    v.deleteBookings(idsToDelete.toList())
                    v.deleteTransferPairsForBookings(idsToDelete.toList())
                }
                if (deletedCount == 0 && skippedTrades > 0) {
                    _uiState.update {
                        it.copy(snackbarMessage = tr("Linked ETF trades must be deleted in Investments & ETFs", "Diese Buchung gehört zu einer Order. Lösch sie bei deinen Anlagen."))
                    }
                    return@launch
                }
                val baseMsg = when {
                    deletedPairedTransfers > 0 -> tr("Transfer deleted (both sides)", "Umbuchung auf beiden Konten gelöscht")
                    deletedCount == 1 -> tr("Record deleted", "Buchung gelöscht")
                    else -> tr("$deletedCount records deleted", "$deletedCount Buchungen gelöscht")
                }
                val suffix = if (skippedTrades > 0) {
                    tr(" (skipped $skippedTrades linked ETF trade${if (skippedTrades == 1) "" else "s"} — delete in Investments & ETFs)", ". $skippedTrades ${if (skippedTrades == 1) "gehört" else "gehören"} zu Orders und ${if (skippedTrades == 1) "bleibt" else "bleiben"} erhalten")
                } else {
                    ""
                }
                _uiState.update { it.copy(snackbarMessage = "$baseMsg$suffix") }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not delete: ${e.message}", "Löschen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    private fun reconcileTransferPairs(v: Vault, force: Boolean) {
        if (!force && v.getSetting(KEY_TRANSFERS_MIGRATED) == "1") return
        val transferCatId = findOrCreateTransferCategoryId(v)
        val allCats = v.listCategories(null, null)
        val neutralCatIds = allCats
            .filter {
                it.role == CategoryRole.NEUTRAL ||
                    it.editName.equals("Transfer", ignoreCase = true) ||
                    it.editName.equals("Transfer, withdraw", ignoreCase = true)
            }
            .map { it.id }
            .toSet()

        val allBookings = v.listTransactions(
            BookingFilter(
                accountIds = emptyList(),
                categoryId = null,
                includeSubcategories = true,
                uncategorizedOnly = false,
                search = null,
                dateFrom = null,
                dateTo = null,
                limit = 0u,
                offset = 0u,
                scope = BookingScope.ALL,
                merchantKey = null,
                direction = BookingDirection.ALL,
                checked = null,
                wholeDays = false,
                withBalances = false,
                respectInTotal = false,
                excludeArchivedAccounts = false,
            ),
        ).transactions

        val allTransferBookings = allBookings.filter { b ->
            (b.categoryId != null && b.categoryId in neutralCatIds) ||
                b.counterparty.startsWith("Transfer → ") ||
                b.counterparty.startsWith("Transfer ← ") ||
                b.purpose.equals("Internal transfer", ignoreCase = true)
        }

        // 1. Ensure all transfer bookings have a NEUTRAL category so they never inflate Income/Expenses
        for (b in allTransferBookings) {
            if (b.categoryId == null || b.categoryId !in neutralCatIds) {
                runCatching { v.setTransactionCategory(b.id, transferCatId) }
            }
        }

        // 2. Pair outgoing (amount < 0) ↔ incoming (amount > 0) deterministically:
        //    Pass 1: exact account-name match ("Transfer → <To>" ↔ "Transfer ← <From>")
        //    Pass 2: same purpose + same counterparty/IBAN (transfer pair in a Wallet CSV)
        //    Pass 3: same purpose OR same counterparty/IBAN (when unique)
        //    Pass 4: one-sided account-name match
        //    Pass 5: unique unambiguous date + opposite-amount match (never guess if ambiguous!)
        val accountsById = v.listAccounts().associateBy { it.id }
        val newPairs = mutableListOf<TransferPair>()
        val pairedIds = mutableSetOf<Long>()
        val outgoing = allTransferBookings.filter { it.amountCents < 0L }
        val incoming = allTransferBookings.filter { it.amountCents > 0L }.toMutableList()

        fun targetHint(cp: String): String =
            cp.removePrefix("Transfer → ").substringBefore(" · ").trim()

        fun sourceHint(cp: String): String =
            cp.removePrefix("Transfer ← ").substringBefore(" · ").trim()

        fun sameDateAndOpposite(outB: Booking, inB: Booking): Boolean =
            inB.id !in pairedIds &&
                inB.accountId != outB.accountId &&
                inB.bookingDate.take(10) == outB.bookingDate.take(10) &&
                inB.amountCents == -outB.amountCents

        fun pairMatch(outB: Booking, idxInIncoming: Int) {
            val inB = incoming.removeAt(idxInIncoming)
            newPairs.add(TransferPair(outB.id, outB.accountId, inB.id, inB.accountId))
            pairedIds.add(outB.id)
            pairedIds.add(inB.id)
        }

        // Pass 1: both sides explicitly name each other's account
        for (outB in outgoing) {
            if (outB.id in pairedIds) continue
            val outAccName = accountsById[outB.accountId]?.name.orEmpty()
            val toHint = targetHint(outB.counterparty)
            val idx = incoming.indexOfFirst { inB ->
                if (!sameDateAndOpposite(outB, inB)) return@indexOfFirst false
                val inAccName = accountsById[inB.accountId]?.name.orEmpty()
                val fromHint = sourceHint(inB.counterparty)
                toHint.equals(inAccName, ignoreCase = true) && fromHint.equals(outAccName, ignoreCase = true)
            }
            if (idx >= 0) pairMatch(outB, idx)
        }

        // Pass 2: same non-empty purpose AND same counterparty/IBAN (Wallet CSV transfer legs!)
        for (outB in outgoing) {
            if (outB.id in pairedIds) continue
            val candidates = incoming.withIndex().filter { (_, inB) ->
                if (!sameDateAndOpposite(outB, inB)) return@filter false
                val samePurpose = outB.purpose.isNotBlank() && outB.purpose.equals(inB.purpose, ignoreCase = true)
                val sameCp = outB.counterparty.isNotBlank() && outB.counterparty.equals(inB.counterparty, ignoreCase = true)
                samePurpose && sameCp
            }
            if (candidates.size == 1) pairMatch(outB, candidates[0].index)
        }

        // Pass 3: same non-empty purpose OR same non-empty counterparty (when unique)
        for (outB in outgoing) {
            if (outB.id in pairedIds) continue
            val candidates = incoming.withIndex().filter { (_, inB) ->
                if (!sameDateAndOpposite(outB, inB)) return@filter false
                val samePurpose = outB.purpose.isNotBlank() && outB.purpose.equals(inB.purpose, ignoreCase = true)
                val sameCp = outB.counterparty.isNotBlank() && outB.counterparty.equals(inB.counterparty, ignoreCase = true)
                samePurpose || sameCp
            }
            if (candidates.size == 1) pairMatch(outB, candidates[0].index)
        }

        // Pass 4: one-sided account-name match
        for (outB in outgoing) {
            if (outB.id in pairedIds) continue
            val outAccName = accountsById[outB.accountId]?.name.orEmpty()
            val toHint = targetHint(outB.counterparty)
            val idx = incoming.indexOfFirst { inB ->
                if (!sameDateAndOpposite(outB, inB)) return@indexOfFirst false
                val inAccName = accountsById[inB.accountId]?.name.orEmpty()
                val fromHint = sourceHint(inB.counterparty)
                (toHint.isNotBlank() && toHint.equals(inAccName, ignoreCase = true)) ||
                    (fromHint.isNotBlank() && fromHint.equals(outAccName, ignoreCase = true))
            }
            if (idx >= 0) pairMatch(outB, idx)
        }

        // Pass 5: only pair remaining transfers if there is a SINGLE unambiguous counterpart
        for (outB in outgoing) {
            if (outB.id in pairedIds) continue
            val candidates = incoming.withIndex().filter { (_, inB) -> sameDateAndOpposite(outB, inB) }
            if (candidates.size == 1) pairMatch(outB, candidates[0].index)
        }

        saveTransferPairs(v, newPairs)
        v.setSetting(KEY_TRANSFERS_MIGRATED, "1")
    }

    /** A synced record that is no longer a transfer: unlinks it and frees the synced record on the other side. */
    private fun unlinkSyncedTransfer(v: Vault, bookingId: Long, newCategoryId: Long?) {
        val neutralIds = v.listCategories(null, null).filter { it.role == CategoryRole.NEUTRAL }.map { it.id }.toSet()
        if (newCategoryId in neutralIds) return
        val pairs = loadTransferPairs(v)
        val pair = pairs.firstOrNull { it.aId == bookingId || it.bId == bookingId } ?: return
        val (otherId, otherAccountId) = if (pair.aId == bookingId) pair.bId to pair.bAccountId else pair.aId to pair.aAccountId
        if (otherAccountId in v.listOfflineAccountIds()) return
        v.setTransactionCategory(otherId, null)
        saveTransferPairs(v, pairs - pair)
    }

    private fun bookingsOf(v: Vault, accountId: Long): List<Booking> = v.listTransactions(
        BookingFilter(
            accountIds = listOf(accountId), categoryId = null, includeSubcategories = true, uncategorizedOnly = false,
            search = null, dateFrom = null, dateTo = null, limit = 0u, offset = 0u, scope = BookingScope.ALL,
            merchantKey = null, direction = BookingDirection.ALL, checked = null, wholeDays = false,
        ),
    ).transactions

    private fun findOrCreateTransferCategoryId(v: Vault): Long {
        val cats = v.listCategories(null, null)
        cats.firstOrNull { it.role == CategoryRole.NEUTRAL }?.let { return it.id }
        val byName = cats.firstOrNull {
            it.editName.equals("Transfer", ignoreCase = true) ||
                it.editName.equals("Umbuchungen", ignoreCase = true)
        }
        if (byName != null) {
            runCatching { v.setCategoryRole(byName.id, CategoryRole.NEUTRAL) }
            return byName.id
        }
        val newId = v.createCategory("Transfer", null, "arrow.left.arrow.right", "#1E88E5")
        runCatching { v.setCategoryRole(newId, CategoryRole.NEUTRAL) }
        return newId
    }

    private data class TransferPair(
        val aId: Long,
        val aAccountId: Long,
        val bId: Long,
        val bAccountId: Long,
    )

    private fun loadTransferPairs(v: Vault): List<TransferPair> =
        v.listTransferPairs().map { TransferPair(it.aBookingId, it.aAccountId, it.bBookingId, it.bAccountId) }

    private fun saveTransferPairs(v: Vault, pairs: List<TransferPair>) {
        v.replaceAllTransferPairs(pairs.map { CoreTransferPair(it.aId, it.aAccountId, it.bId, it.bAccountId) })
    }

    private fun loadSplitTransferLinks(v: Vault): List<SplitTransferLink> =
        v.listSplitTransferLinks().map {
            SplitTransferLink(
                splitUuid = it.splitUuid,
                parentBookingId = it.parentBookingId,
                parentAccountId = it.parentAccountId,
                mirrorBookingId = it.mirrorBookingId,
                targetAccountId = it.targetAccountId,
            )
        }

    private fun loadPositions(v: Vault): List<TrackedPosition> =
        v.listPortfolioPositions().map {
            TrackedPosition(
                id = it.id,
                accountId = it.accountId,
                symbol = it.symbol,
                isin = it.isin,
                name = it.name,
                shares = it.shares,
                avgBuyPriceCents = it.avgBuyPriceCents,
                lastPriceCents = it.lastPriceCents,
                currency = it.currency,
                purchaseDate = it.purchaseDate,
                updatedUnix = it.lastUpdatedUnix,
            )
        }

    private fun savePositions(v: Vault, positions: List<TrackedPosition>) {
        v.replacePortfolioPositions(
            positions.map {
                CorePortfolioPosition(
                    id = it.id,
                    accountId = it.accountId,
                    symbol = it.symbol,
                    isin = it.isin,
                    name = it.name,
                    shares = it.shares,
                    avgBuyPriceCents = it.avgBuyPriceCents,
                    lastPriceCents = it.lastPriceCents,
                    currency = it.currency,
                    purchaseDate = it.purchaseDate,
                    lastUpdatedUnix = it.updatedUnix,
                )
            },
        )
    }

    private fun loadTrades(v: Vault): List<PortfolioTrade> =
        v.listPortfolioTrades().map {
            PortfolioTrade(
                id = it.id,
                accountId = it.accountId,
                symbol = it.symbol,
                isin = it.isin,
                name = it.name,
                isBuy = it.isBuy,
                shares = it.shares,
                totalCents = it.totalCents,
                dateIso = it.dateIso,
                bookingId = it.bookingId,
            )
        }

    private fun saveTrades(v: Vault, trades: List<PortfolioTrade>) {
        v.replacePortfolioTrades(
            trades.map {
                CorePortfolioTrade(
                    id = it.id,
                    accountId = it.accountId,
                    symbol = it.symbol,
                    isin = it.isin,
                    name = it.name,
                    isBuy = it.isBuy,
                    shares = it.shares,
                    totalCents = it.totalCents,
                    dateIso = it.dateIso,
                    bookingId = it.bookingId,
                )
            },
        )
    }

    fun reconcileCategoriesNow() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val moved = vaultMutex.withLock {
                    val v = vault ?: return@withLock 0
                    CsvImport.reconcileImportedCategories(v)
                }
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (moved > 0) tr("Auto-fixed $moved imported record${if (moved == 1) "" else "s"}", "$moved importierte ${if (moved == 1) "Buchung" else "Buchungen"} zugeordnet") else tr("All imported categories are already clean", "Alle importierten Kategorien sind schon aufgeräumt"),
                    )
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Auto-fix failed: ${e.message}", "Aufräumen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun mergeCategoryInto(sourceId: Long, targetId: Long) {
        if (sourceId == targetId) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var movedCount = 0
                var targetName = ""
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val allCats = v.listCategories(null, null)
                    val target = allCats.firstOrNull { it.id == targetId } ?: return@withLock
                    targetName = target.editName.ifBlank { target.name }

                    // Move all bookings from sourceId (and any subcategories of sourceId) into targetId
                    val page = v.listTransactions(
                        BookingFilter(
                            accountIds = emptyList(),
                            categoryId = sourceId,
                            includeSubcategories = true,
                            uncategorizedOnly = false,
                            search = null,
                            dateFrom = null,
                            dateTo = null,
                            limit = 0u,
                            offset = 0u,
                            scope = BookingScope.ALL,
                            merchantKey = null,
                            direction = BookingDirection.ALL,
                            checked = null,
                            wholeDays = false,
                            withBalances = false,
                            respectInTotal = false,
                            excludeArchivedAccounts = false,
                        ),
                    )
                    var failed = 0
                    for (b in page.transactions) {
                        val ok = runCatching {
                            v.setTransactionCategory(b.id, targetId)
                            movedCount++
                        }.isSuccess
                        if (!ok) failed++
                    }
                    if (failed == 0) {
                        runCatching { v.deleteCategory(sourceId) }
                    }
                }
                _uiState.update {
                    it.copy(snackbarMessage = tr("Merged into $targetName ($movedCount record${if (movedCount == 1) "" else "s"} moved)", "Mit ${categoryLabel(targetName)} zusammengeführt ($movedCount ${if (movedCount == 1) "Buchung" else "Buchungen"} verschoben)"))
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Merge failed: ${e.message}", "Zusammenführen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun moveCategoryUnder(categoryId: Long, newParentId: Long?) {
        if (categoryId == newParentId) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val allCats = v.listCategories(null, null)
                    val cat = allCats.firstOrNull { it.id == categoryId } ?: return@withLock
                    val parentColor = newParentId?.let { pid -> allCats.firstOrNull { it.id == pid }?.colorHex }
                    v.updateCategory(
                        cat.id,
                        cat.editName.ifBlank { cat.name },
                        newParentId,
                        cat.sfSymbol,
                        parentColor?.ifBlank { cat.colorHex } ?: cat.colorHex,
                    )
                }
                _uiState.update { it.copy(snackbarMessage = tr("Category moved", "Kategorie verschoben")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Move failed: ${e.message}", "Verschieben fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun renameCategory(categoryId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    val cat = v.listCategories(null, null).firstOrNull { it.id == categoryId } ?: return@withLock
                    v.updateCategory(cat.id, trimmed, cat.parentId, cat.sfSymbol, cat.colorHex)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Category renamed to $trimmed", "Kategorie in „$trimmed“ umbenannt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Rename failed: ${e.message}", "Umbenennen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun deleteCategorySafe(categoryId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.deleteCategory(categoryId)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Category deleted", "Kategorie gelöscht")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Delete failed: ${e.message}", "Löschen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun setTagArchived(tagId: Long, archived: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.setTagArchived(tagId, archived)
                }
                _uiState.update {
                    it.copy(snackbarMessage = if (archived) tr("Label archived", "Label archiviert") else tr("Label restored", "Label wiederhergestellt"))
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Tag update failed: ${e.message}", "Label konnte nicht geändert werden: ${e.message}")) }
            }
        }
    }

    fun renameTag(tagId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.renameTag(tagId, trimmed)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Label renamed", "Label umbenannt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Rename failed: ${e.message}", "Umbenennen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.deleteTag(tagId)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Label deleted", "Label gelöscht")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Delete failed: ${e.message}", "Löschen fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    fun setCategoryBudget(categoryId: Long, budgetCents: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.setCategoryBudget(categoryId, budgetCents)
                }
                _uiState.update {
                    it.copy(snackbarMessage = if (budgetCents != null) tr("Budget updated", "Budget geändert") else tr("Budget removed", "Budget entfernt"))
                }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun createCategory(name: String, symbol: String, colorHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.createCategory(name.trim(), null, symbol, colorHex)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Category \"$name\" added", "Kategorie „$name“ angelegt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${e.message}", "Fehler: ${e.message}")) }
            }
        }
    }

    fun addBankConnection(connector: ConnectorKind, displayName: String, loginName: String) {
        if (displayName.isBlank() || loginName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    vault?.addBankConnection(connector, displayName.trim(), loginName.trim())
                }
                _uiState.update { it.copy(snackbarMessage = tr("Bank connection \"$displayName\" added", "Bankverbindung „$displayName“ hinzugefügt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Error: ${formatCoreError(e)}", "Fehler: ${formatCoreError(e)}")) }
            }
        }
    }

    fun saveFintsProductId(productId: String) {
        val clean = productId.trim()
        if (clean.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = tr("Enter a valid FinTS Product Registration ID", "Gib eine gültige FinTS-Produkt-ID ein")) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: error("Vault is not open")
                    v.setSetting(KEY_FINTS_PRODUCT_ID, clean)
                    v.setFintsProductIdMode("own")
                }
                _uiState.update {
                    it.copy(
                        hasOwnFintsProductId = true,
                        snackbarMessage = tr("FinTS Product ID saved to vault", "FinTS-Produkt-ID gespeichert"),
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not save FinTS Product ID: ${formatCoreError(e)}", "FinTS-Produkt-ID konnte nicht gespeichert werden: ${formatCoreError(e)}")) }
            }
        }
    }

    fun addFinTsConnection(
        displayName: String,
        bankCode: String,
        fintsUrl: String,
        loginName: String,
        pin: String?,
    ) {
        val cleanName = displayName.trim()
        val cleanBlz = bankCode.trim().filter { it.isDigit() }
        val cleanUrl = fintsUrl.trim()
        val cleanLogin = loginName.trim()
        if (cleanName.isBlank() || cleanLogin.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val added = vaultMutex.withLock {
                    val v = vault ?: return@withLock null
                    val connId = when {
                        cleanUrl.isNotBlank() && cleanBlz.length == 8 -> v.addFintsConnection(
                            blz = cleanBlz,
                            url = cleanUrl,
                            displayName = cleanName,
                            loginName = cleanLogin,
                            tanMedium = "",
                        )
                        cleanBlz.isNotBlank() -> v.addBankConnectionWithBankCode(
                            connector = ConnectorKind.FIN_TS_GENERIC,
                            bankCode = cleanBlz,
                            displayName = cleanName,
                            loginName = cleanLogin,
                        )
                        else -> v.addBankConnection(
                            connector = ConnectorKind.FIN_TS_GENERIC,
                            displayName = cleanName,
                            loginName = cleanLogin,
                        )
                    }
                    if (!pin.isNullOrBlank()) {
                        v.setConnectionPin(connId, pin.trim())
                    }
                    connId
                }
                _uiState.update { it.copy(snackbarMessage = tr("FinTS bank \"$cleanName\" added", "„$cleanName“ hinzugefügt")) }
                refreshLocked()
                // The first sync needs the user, all others run by themselves
                if (added != null) startSync(added)
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not add FinTS bank: ${formatCoreError(e)}", "Bank konnte nicht hinzugefügt werden: ${formatCoreError(e)}")) }
            }
        }
    }

    fun deleteBankConnection(connectionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (activeSyncConnectionId == connectionId) {
                    closeActiveSyncSession()
                    _uiState.update { it.copy(bankSyncState = BankSyncState.Idle) }
                }
                vaultMutex.withLock {
                    vault?.deleteBankConnection(connectionId)
                }
                _uiState.update { it.copy(snackbarMessage = tr("Bank connection removed", "Bankverbindung entfernt")) }
                refreshLocked()
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Could not delete connection: ${formatCoreError(e)}", "Bankverbindung konnte nicht entfernt werden: ${formatCoreError(e)}")) }
            }
        }
    }

    // --- Automatic sync --------------------------------------------------------------------------

    private var seenAutoSyncs = AutoSync.finishedSyncs

    /** Fetches what is due. Called again and again while the app is on screen. */
    suspend fun autoSync() = withContext(Dispatchers.IO) {
        val v = vaultMutex.withLock { vault } ?: return@withContext
        try {
            val pricesFrom = _uiState.value.trackedPositions.maxOfOrNull { it.updatedUnix }
            if (pricesFrom != null && pricesFrom < AutoSync.lastTime(nowMillis() / 1000L) && !_uiState.value.isRefreshingPrices) {
                refreshPortfolioPrices(quiet = true)
            }
            AutoSync.run(v, demo = _uiState.value.vaultMode == WalletVaultManager.VaultMode.DEMO)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugLog.sink?.invoke("AutoSync", e.message ?: "failed")
        }
        // Also true after a sync in the background while the app was not on screen
        if (seenAutoSyncs != AutoSync.finishedSyncs) {
            seenAutoSyncs = AutoSync.finishedSyncs
            vaultMutex.withLock { vault?.let { runCatching { AutoCategorizer.categorizeNew(it) } } }
        }
        AutoBackup.run(v, platform)
        refreshLocked()
    }

    // --- Interactive Bank Sync (FinTS & PSD2) ----------------------------------------------------

    fun startSync(connectionId: Long, pin: String? = null, savePin: Boolean = false) {
        syncQueue.clear()
        aggregateSummary = null
        aggregateSyncedCount = 0
        launchSingleConnectionSync(connectionId, pin, savePin)
    }

    fun startSyncAll() {
        val connections = _uiState.value.bankConnections.filter { !it.allAccountsArchived }
        val hasTrackedEtfs = _uiState.value.trackedPositions.isNotEmpty()
        if (hasTrackedEtfs) {
            refreshPortfolioPrices(accountId = null)
        }
        if (connections.isEmpty()) {
            if (!hasTrackedEtfs) {
                _uiState.update { it.copy(snackbarMessage = tr("No active bank connections or ETFs to sync", "Du hast noch keine Bank und keine ETFs, die abgerufen werden können")) }
            }
            return
        }
        syncQueue = connections.drop(1).map { it.id }.toMutableList()
        aggregateSummary = null
        aggregateSyncedCount = 0
        launchSingleConnectionSync(connections.first().id, pin = null, savePin = false)
    }

    private fun launchSingleConnectionSync(connectionId: Long, pin: String?, savePin: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            closeActiveSyncSession()
            AutoSync.userIsSyncing = true
            val conn = _uiState.value.bankConnections.firstOrNull { it.id == connectionId }
            val bankName = conn?.displayName ?: "Bank"
            val isDemo = _uiState.value.vaultMode == WalletVaultManager.VaultMode.DEMO

            _uiState.update {
                it.copy(
                    bankSyncState = BankSyncState.Running(
                        connectionId = connectionId,
                        bankName = bankName,
                        statusMessage = tr("Connecting to $bankName…", "Verbindung zu $bankName …"),
                    ),
                )
            }

            try {
                AutoSync.awaitIdle()
                // Cancelled while it waited
                if (_uiState.value.bankSyncState is BankSyncState.Idle) return@launch
                val session = vaultMutex.withLock {
                    val v = vault ?: throw IllegalStateException(tr("Vault is not open", "Deine Daten sind noch gesperrt"))
                    if (savePin && !pin.isNullOrBlank()) {
                        v.setConnectionPin(connectionId, pin.trim())
                        AutoSync.pinSaved(v, connectionId)
                    }
                    v.beginSync(connectionId, pin?.trim() ?: "", isDemo)
                }
                activeSyncSession = session
                activeSyncConnectionId = connectionId
                activeSyncBankName = session.bankName().ifBlank { bankName }

                val step = session.start()
                handleSyncStep(connectionId, activeSyncBankName, session, step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                closeActiveSyncSession()
                if (pin.isNullOrEmpty() && isPinRequiredError(e)) {
                    _uiState.update {
                        it.copy(
                            bankSyncState = BankSyncState.PinRequired(
                                connectionId = connectionId,
                                bankName = bankName,
                                promptMessage = tr("Enter your online banking PIN for $bankName", "Gib die PIN für dein Online-Banking bei $bankName ein"),
                            ),
                        )
                    }
                } else {
                    syncQueue.clear()
                    _uiState.update {
                        it.copy(
                            bankSyncState = BankSyncState.Failed(
                                connectionId = connectionId,
                                bankName = bankName,
                                errorMessage = formatCoreError(e),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun submitTan(code: String) {
        val trimmed = code.trim()
        if (trimmed.isBlank()) return
        val session = activeSyncSession ?: return
        val connectionId = activeSyncConnectionId ?: return
        val bankName = activeSyncBankName

        syncPollJob?.cancel()
        syncPollJob = null

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    bankSyncState = BankSyncState.Running(
                        connectionId = connectionId,
                        bankName = bankName,
                        statusMessage = tr("Verifying authorization…", "Freigabe wird geprüft …"),
                    ),
                )
            }
            try {
                val step = session.submitCode(trimmed)
                handleSyncStep(connectionId, bankName, session, step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                closeActiveSyncSession()
                syncQueue.clear()
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.Failed(
                            connectionId = connectionId,
                            bankName = bankName,
                            errorMessage = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun confirmDecoupled() {
        val session = activeSyncSession ?: return
        val connectionId = activeSyncConnectionId ?: return
        val bankName = activeSyncBankName

        syncPollJob?.cancel()
        syncPollJob = null

        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value.bankSyncState
            if (current is BankSyncState.ChallengeRequired) {
                _uiState.update {
                    it.copy(
                        bankSyncState = current.copy(
                            isPolling = true,
                            statusMessage = tr("Checking approval with bank…", "Freigabe wird bei der Bank geprüft …"),
                        ),
                    )
                }
            }
            try {
                val step = session.poll()
                handleSyncStep(connectionId, bankName, session, step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                closeActiveSyncSession()
                syncQueue.clear()
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.Failed(
                            connectionId = connectionId,
                            bankName = bankName,
                            errorMessage = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun skipChallenge() {
        val session = activeSyncSession ?: return
        val connectionId = activeSyncConnectionId ?: return
        val bankName = activeSyncBankName
        if (!session.isFetching()) return

        syncPollJob?.cancel()
        syncPollJob = null

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    bankSyncState = BankSyncState.Running(
                        connectionId = connectionId,
                        bankName = bankName,
                        statusMessage = tr("Skipping step and finishing sync…", "Schritt wird übersprungen, Abruf wird beendet …"),
                    ),
                )
            }
            try {
                val step = session.skip()
                handleSyncStep(connectionId, bankName, session, step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                closeActiveSyncSession()
                syncQueue.clear()
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.Failed(
                            connectionId = connectionId,
                            bankName = bankName,
                            errorMessage = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun cancelSync() {
        syncQueue.clear()
        syncPollJob?.cancel()
        syncPollJob = null
        val session = activeSyncSession
        activeSyncSession = null
        activeSyncConnectionId = null
        AutoSync.userIsSyncing = false
        _uiState.update { it.copy(bankSyncState = BankSyncState.Idle) }
        if (session != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { session.cancel() }
                runCatching { session.close() }
            }
        }
    }

    fun dismissSyncResult() {
        if (_uiState.value.bankSyncState is BankSyncState.Completed ||
            _uiState.value.bankSyncState is BankSyncState.Failed ||
            _uiState.value.bankSyncState is BankSyncState.PinRequired
        ) {
            _uiState.update { it.copy(bankSyncState = BankSyncState.Idle) }
        }
    }

    private suspend fun handleSyncStep(
        connectionId: Long,
        bankName: String,
        session: SyncSession,
        step: SyncStep,
    ) {
        when (step) {
            is SyncStep.NeedsChallenge -> {
                val challenge = step.challenge
                val fetching = runCatching { session.isFetching() }.getOrDefault(false)
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.ChallengeRequired(
                            connectionId = connectionId,
                            bankName = bankName,
                            challenge = challenge,
                            isFetching = fetching,
                            isPolling = false,
                        ),
                    )
                }
                if (challenge.kind == ChallengeKind.DECOUPLED_PUSH || challenge.kind == ChallengeKind.PROGRESS) {
                    scheduleDecoupledPoll(connectionId, bankName, session, challenge.pollIntervalSeconds)
                }
            }
            is SyncStep.StillWaiting -> {
                val challenge = step.challenge
                val fetching = runCatching { session.isFetching() }.getOrDefault(false)
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.ChallengeRequired(
                            connectionId = connectionId,
                            bankName = bankName,
                            challenge = challenge,
                            isFetching = fetching,
                            isPolling = false,
                            statusMessage = tr("Waiting for approval in your banking app…", "Warte auf die Freigabe in deiner Banking-App …"),
                        ),
                    )
                }
                if (challenge.kind == ChallengeKind.DECOUPLED_PUSH || challenge.kind == ChallengeKind.PROGRESS) {
                    scheduleDecoupledPoll(connectionId, bankName, session, challenge.pollIntervalSeconds)
                }
            }
            is SyncStep.Finished -> {
                closeActiveSyncSession()
                val merged = mergeSyncSummary(aggregateSummary, step.summary)
                aggregateSummary = merged
                aggregateSyncedCount += 1
                vaultMutex.withLock {
                    vault?.let { v ->
                        runCatching { AutoSync.resume(v, connectionId) }
                        runCatching { AutoCategorizer.categorizeNew(v) }
                    }
                }
                refreshLocked()

                if (syncQueue.isNotEmpty()) {
                    val nextId = syncQueue.removeAt(0)
                    launchSingleConnectionSync(nextId, pin = null, savePin = false)
                } else {
                    val finalSummary = aggregateSummary ?: step.summary
                    val totalCount = aggregateSyncedCount.coerceAtLeast(1)
                    aggregateSummary = null
                    aggregateSyncedCount = 0
                    _uiState.update {
                        it.copy(
                            bankSyncState = BankSyncState.Completed(
                                connectionId = connectionId,
                                bankName = if (totalCount > 1) tr("$totalCount banks", "$totalCount Banken") else bankName,
                                summary = finalSummary,
                                syncedConnections = totalCount,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun scheduleDecoupledPoll(
        connectionId: Long,
        bankName: String,
        session: SyncSession,
        intervalSeconds: UInt,
    ) {
        syncPollJob?.cancel()
        val delayMs = intervalSeconds.toLong().coerceIn(2L, 15L) * 1000L
        syncPollJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            AppForeground.await()
            if (!isActive || activeSyncSession !== session) return@launch
            try {
                val step = session.poll()
                handleSyncStep(connectionId, bankName, session, step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                closeActiveSyncSession()
                syncQueue.clear()
                _uiState.update {
                    it.copy(
                        bankSyncState = BankSyncState.Failed(
                            connectionId = connectionId,
                            bankName = bankName,
                            errorMessage = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    private fun closeActiveSyncSession() {
        syncPollJob?.cancel()
        syncPollJob = null
        val s = activeSyncSession
        activeSyncSession = null
        activeSyncConnectionId = null
        AutoSync.userIsSyncing = false
        if (s != null) {
            runCatching { s.close() }
        }
    }

    private fun mergeSyncSummary(a: SyncSummary?, b: SyncSummary): SyncSummary {
        if (a == null) return b
        return SyncSummary(
            accountsUpdated = a.accountsUpdated + b.accountsUpdated,
            transactionsImported = a.transactionsImported + b.transactionsImported,
            transactionsCategorized = a.transactionsCategorized + b.transactionsCategorized,
            transactionsSkippedArchived = a.transactionsSkippedArchived + b.transactionsSkippedArchived,
            newAccounts = a.newAccounts + b.newAccounts,
            revokedAccounts = a.revokedAccounts + b.revokedAccounts,
            postboxDocuments = when {
                a.postboxDocuments == null && b.postboxDocuments == null -> null
                else -> (a.postboxDocuments ?: 0u) + (b.postboxDocuments ?: 0u)
            },
            warnings = a.warnings + b.warnings,
            hints = (a.hints + b.hints).distinct(),
            documentsImported = a.documentsImported + b.documentsImported,
            securityTransactions = a.securityTransactions + b.securityTransactions,
            holdings = a.holdings + b.holdings,
            historyIncomplete = a.historyIncomplete || b.historyIncomplete,
            historyRemaining = a.historyRemaining + b.historyRemaining,
            historyTotal = a.historyTotal + b.historyTotal,
            documentsOff = a.documentsOff && b.documentsOff,
            approvalSkipped = a.approvalSkipped || b.approvalSkipped,
        )
    }

    // --- PSD2 / Enable Banking -------------------------------------------------------------------

    fun saveEnableBankingCredentials(appId: String, privateKeyPem: String, redirectUrl: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                vaultMutex.withLock {
                    val v = vault ?: return@withLock
                    if (appId.isNotBlank()) {
                        v.setSetting(KEY_ENABLE_BANKING_APP_ID, appId.trim())
                    }
                    if (privateKeyPem.isNotBlank()) {
                        v.setSetting(KEY_ENABLE_BANKING_PRIVATE_KEY, privateKeyPem.trim())
                    }
                    if (redirectUrl.isNotBlank()) {
                        v.setSetting(KEY_ENABLE_BANKING_REDIRECT_URL, redirectUrl.trim())
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            savedAppId = appId.trim().ifBlank { state.psd2State.savedAppId },
                            hasPrivateKey = state.psd2State.hasPrivateKey || privateKeyPem.isNotBlank(),
                            error = null,
                        ),
                        snackbarMessage = tr("Enable Banking credentials saved in vault", "Zugangsdaten für Enable Banking gespeichert"),
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(error = formatCoreError(e)),
                    )
                }
            }
        }
    }

    fun listPsd2Banks(country: String) {
        val code = country.trim().uppercase().ifBlank { "DE" }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { state ->
                state.copy(
                    psd2State = state.psd2State.copy(
                        country = code,
                        isLoadingBanks = true,
                        error = null,
                    ),
                )
            }
            try {
                val v = vaultMutex.withLock { vault } ?: throw IllegalStateException(tr("Vault is not open", "Deine Daten sind noch gesperrt"))
                val banks = v.listEnableBankingAspsps(code)
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            country = code,
                            isLoadingBanks = false,
                            banks = banks,
                            error = if (banks.isEmpty()) tr("No PSD2 banks returned for $code", "Keine PSD2-Banken für $code gefunden") else null,
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            country = code,
                            isLoadingBanks = false,
                            error = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun startPsd2Enrollment(
        aspsp: String,
        country: String,
        displayName: String,
        applicationId: String?,
        privateKeyPem: String?,
    ) {
        val cleanAspsp = aspsp.trim()
        val cleanCountry = country.trim().uppercase().ifBlank { "DE" }
        val cleanName = displayName.trim().ifBlank { cleanAspsp }
        if (cleanAspsp.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            closeActivePsd2Enrollment()
            _uiState.update { state ->
                state.copy(
                    psd2State = state.psd2State.copy(
                        isEnrolling = true,
                        error = null,
                        enrollmentBankName = cleanName,
                        enrollmentAuthUrl = null,
                        enrollmentRedirectUrl = null,
                    ),
                )
            }
            try {
                val v = vaultMutex.withLock { vault } ?: throw IllegalStateException(tr("Vault is not open", "Deine Daten sind noch gesperrt"))
                val inlineAppId = applicationId?.trim()?.takeIf { it.isNotBlank() }
                val inlinePem = privateKeyPem?.trim()?.takeIf { it.isNotBlank() }
                // girocrab-core requires either BOTH inline credentials or (null, null) to use vault-saved credentials.
                val useInline = inlineAppId != null && inlinePem != null
                val enrollment = v.beginEnableBankingEnrollment(
                    aspsp = cleanAspsp,
                    country = cleanCountry,
                    displayName = cleanName,
                    label = cleanName,
                    applicationId = if (useInline) inlineAppId else null,
                    privateKeyPem = if (useInline) inlinePem else null,
                    historyRange = null,
                )
                activePsd2Enrollment = enrollment
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            isEnrolling = false,
                            enrollmentBankName = cleanName,
                            enrollmentAuthUrl = enrollment.authorizationUrl(),
                            enrollmentRedirectUrl = enrollment.redirectUrl(),
                            error = null,
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            isEnrolling = false,
                            enrollmentBankName = null,
                            enrollmentAuthUrl = null,
                            enrollmentRedirectUrl = null,
                            error = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun handleOAuthCallback(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        if (activePsd2Enrollment != null) {
            completePsd2Enrollment(clean)
        } else if (activeSyncSession != null) {
            submitTan(clean)
        }
    }

    fun completePsd2Enrollment(callbackUrl: String) {
        val enrollment = activePsd2Enrollment ?: return
        val trimmed = callbackUrl.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { state ->
                state.copy(psd2State = state.psd2State.copy(isEnrolling = true, error = null))
            }
            try {
                val connectionId = enrollment.finish(trimmed)
                val bankName = _uiState.value.psd2State.enrollmentBankName ?: tr("PSD2 Bank", "PSD2-Bank")
                closeActivePsd2Enrollment()
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            isEnrolling = false,
                            enrollmentBankName = null,
                            enrollmentAuthUrl = null,
                            enrollmentRedirectUrl = null,
                            error = null,
                        ),
                        snackbarMessage = tr("Connected \"$bankName\" via PSD2", "„$bankName“ über PSD2 verbunden"),
                    )
                }
                refreshLocked()
                startSync(connectionId)
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        psd2State = state.psd2State.copy(
                            isEnrolling = false,
                            error = formatCoreError(e),
                        ),
                    )
                }
            }
        }
    }

    fun cancelPsd2Enrollment() {
        val enrollment = activePsd2Enrollment
        activePsd2Enrollment = null
        _uiState.update { state ->
            state.copy(
                psd2State = state.psd2State.copy(
                    isEnrolling = false,
                    enrollmentBankName = null,
                    enrollmentAuthUrl = null,
                    enrollmentRedirectUrl = null,
                ),
            )
        }
        if (enrollment != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { enrollment.cancel() }
                runCatching { enrollment.close() }
            }
        }
    }

    private fun closeActivePsd2Enrollment() {
        val e = activePsd2Enrollment
        activePsd2Enrollment = null
        if (e != null) {
            runCatching { e.close() }
        }
    }

    fun exportEncryptedBackup(password: String, onBytesReady: ((ByteArray) -> Unit)? = null) {
        if (password.length < 8) {
            _uiState.update { it.copy(snackbarMessage = tr("Password must be at least 8 characters", "Das Passwort braucht mindestens 8 Zeichen")) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val files = platform.files
                val temp = files.tempPath("cashfolio-backup-${nowMillis()}.sqlite")
                try {
                    vaultMutex.withLock {
                        val v = vault ?: error("Vault not open")
                        v.writeBackup(temp, password)
                    }
                    if (onBytesReady != null) {
                        val bytes = files.readAt(temp)
                        withContext(Dispatchers.Main) { onBytesReady(bytes) }
                    } else {
                        val name = "cashfolio-backup-${today()}.sqlite"
                        files.saveBackup(name, temp)
                        _uiState.update { it.copy(snackbarMessage = tr("Encrypted backup saved to $name", "Verschlüsseltes Backup gespeichert: $name")) }
                    }
                } finally {
                    runCatching { files.deleteAt(temp) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = tr("Backup failed: ${e.message}", "Backup fehlgeschlagen: ${e.message}")) }
            }
        }
    }

    /** Turns the daily backup on, but only if the first one works. [onDone] gets the error or null. */
    fun startAutoBackup(folder: String, password: String, onDone: (String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val error = try {
                val v = vaultMutex.withLock { vault } ?: error("Vault not open")
                AutoBackup.start(v, platform, folder, password)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: e::class.simpleName.orEmpty()
            }
            refreshLocked()
            withContext(Dispatchers.Main) { onDone(error) }
        }
    }

    fun stopAutoBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            vaultMutex.withLock { vault }?.let { AutoBackup.stop(it, platform) }
            refreshLocked()
        }
    }

    fun restoreEncryptedBackup(bytes: ByteArray, password: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val files = platform.files
                val temp = files.tempPath("restore-${nowMillis()}.sqlite")
                try {
                    files.writeAt(temp, bytes)
                    vaultMutex.withLock {
                        val v = vault ?: error("Vault not open")
                        v.restoreBackup(temp, password)
                        runCatching { CategoryCatalog.prepare(v) }
                    }
                    Unit
                } finally {
                    runCatching { files.deleteAt(temp) }
                }
            }
            if (res.isSuccess) {
                _uiState.update { it.copy(selectedAccountIds = emptySet(), snackbarMessage = tr("Vault backup restored", "Backup wiederhergestellt")) }
                refreshLocked()
            } else {
                _uiState.update { it.copy(snackbarMessage = tr("Restore failed: ${res.exceptionOrNull()?.message}", "Wiederherstellen fehlgeschlagen: ${res.exceptionOrNull()?.message}")) }
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(res) }
        }
    }

    private suspend fun refreshLocked() {
        val state = _uiState.value
        val today = today()
        val startDay = state.monthStartDay.coerceIn(1, 28)
        val (baseCycleStart, baseCycleEnd) = billingMonthBounds(today, startDay)
        val effectiveRange = if (state.selectedTab == WalletTab.HOME) HOME_RANGE else state.selectedRange
        val offset = if (state.selectedTab == WalletTab.HOME) 0 else state.periodOffset
        val shortFmt = DatePattern("d MMM")
        val shortYearFmt = DatePattern("d MMM yyyy")
        val monthFmt = DatePattern("MMMM")
        val monthYearFmt = DatePattern("MMMM yyyy")
        fun fmtDate(d: LocalDate): String = d.format(if (d.year != today.year) shortYearFmt else shortFmt)
        fun fmtSpan(start: LocalDate, end: LocalDate): String = when {
            start.year != end.year -> "${start.format(shortYearFmt)} – ${end.format(shortYearFmt)}"
            start.year != today.year -> "${start.format(shortFmt)} – ${end.format(shortYearFmt)}"
            else -> "${start.format(shortFmt)} – ${end.format(shortFmt)}"
        }
        val (cycleStart, cycleEnd) = if (offset == 0) {
            baseCycleStart to baseCycleEnd
        } else {
            val s = baseCycleStart.plusMonths(offset.toLong())
            s to s.plusMonths(1).minusDays(1)
        }
        val (fromDate, toDate, periodLabel) = when (effectiveRange) {
            TimeRange.DAYS_7 -> {
                val start = today.minusDays(6)
                Triple(start.toString(), today.toString(), tr("Last 7D", "Letzte 7 Tage"))
            }
            TimeRange.DAYS_30 -> {
                val start = today.minusDays(29)
                Triple(start.toString(), today.toString(), tr("Last 30D", "Letzte 30 Tage"))
            }
            TimeRange.WEEKS_12 -> {
                val start = today.minusWeeks(12)
                Triple(start.toString(), today.toString(), tr("Last 12W", "Letzte 12 Wochen"))
            }
            TimeRange.MONTHS_6 -> {
                val start = today.minusMonths(6)
                Triple(start.toString(), today.toString(), tr("Last 6M", "Letzte 6 Monate"))
            }
            TimeRange.YEAR_1 -> {
                val start = today.minusYears(1)
                Triple(start.toString(), today.toString(), tr("Last 1Y", "Letzte 12 Monate"))
            }
            TimeRange.TODAY -> {
                val day = today.plusDays(offset.toLong())
                val lbl = when (offset) {
                    0 -> tr("Today", "Heute")
                    -1 -> tr("Yesterday", "Gestern")
                    else -> fmtDate(day)
                }
                Triple(day.toString(), day.toString(), lbl)
            }
            TimeRange.THIS_WEEK -> {
                val monday = today.monday().plusWeeks(offset.toLong())
                val sunday = monday.plusDays(6)
                val lbl = if (offset == 0) tr("This Week", "Diese Woche") else fmtSpan(monday, sunday)
                Triple(monday.toString(), minOf(sunday, today).toString(), lbl)
            }
            TimeRange.THIS_MONTH -> {
                val lbl = if (startDay == 1) {
                    cycleStart.format(if (cycleStart.year != today.year) monthYearFmt else monthFmt)
                } else {
                    fmtSpan(cycleStart, cycleEnd)
                }
                Triple(
                    cycleStart.toString(),
                    minOf(cycleEnd, today).toString(),
                    lbl,
                )
            }
            TimeRange.THIS_YEAR -> {
                val yr = today.year + offset
                val start = LocalDate(yr, 1, 1)
                val end = LocalDate(yr, 12, 31)
                Triple(start.toString(), minOf(end, today).toString(), "$yr")
            }
            TimeRange.CUSTOM -> {
                val f = state.customDateFrom ?: cycleStart.toString()
                val t = state.customDateTo ?: today.toString()
                val fDate = runCatching { LocalDate.parse(f) }.getOrNull()
                val tDate = runCatching { LocalDate.parse(t) }.getOrNull()
                val lbl = if (fDate != null && tDate != null) fmtSpan(fDate, tDate) else "$f – $t"
                Triple(f, t, lbl)
            }
        }
        val accountIds = state.selectedAccountIds.toList()

        try {
            vaultMutex.withLock {
                val v = vault ?: return@withLock
                if (v.getSetting(KEY_OFFLINE_BALANCES_SYNCED_V1) != "1") {
                    val offlineIds = v.listOfflineAccountIds().toSet()
                    v.listAccounts()
                        .filter { it.id in offlineIds && it.archivedUnix == null }
                        .forEach { acc ->
                            runCatching {
                                v.setAccountOpeningBalance(
                                    accountId = acc.id,
                                    cents = acc.openingBalanceCents,
                                    date = acc.openingBalanceDate,
                                )
                            }
                        }
                    v.setSetting(KEY_OFFLINE_BALANCES_SYNCED_V1, "1")
                }
                if (v.getSetting(KEY_ETF_TRADES_SUBCAT_V1) != "1") {
                    val tradeBookingIds = loadTrades(v).mapNotNull { it.bookingId }.distinct()
                    if (tradeBookingIds.isNotEmpty()) {
                        val subCatId = findOrCreateEtfTradesCategoryId(v)
                        if (subCatId != null) {
                            tradeBookingIds.forEach { bid ->
                                runCatching { v.setTransactionCategory(bid, subCatId) }
                            }
                        }
                    }
                    v.setSetting(KEY_ETF_TRADES_SUBCAT_V1, "1")
                }
                val allAccounts = v.listAccounts()
                val savedOrder = v.getSetting(KEY_ACCOUNT_ORDER)
                    ?.split(',')
                    ?.mapNotNull { it.trim().toLongOrNull() }
                    ?.withIndex()
                    ?.associate { it.value to it.index }
                    .orEmpty()
                val rawAccounts = allAccounts
                    .filter { it.archivedUnix == null }
                    .sortedWith(compareBy<de.girocrab.wallet.core.Account> { savedOrder[it.id] ?: Int.MAX_VALUE }.thenBy { it.sortOrder }.thenBy { it.id })
                val trackedPositions = loadPositions(v)
                val portfolioTrades = loadTrades(v)
                val transferLinks = loadTransferPairs(v).map {
                    TransferLink(it.aId, it.aAccountId, it.bId, it.bAccountId)
                }
                val splitTransferLinks = loadSplitTransferLinks(v)
                val splitTransferLinksByUuid = splitTransferLinks.associateBy { it.splitUuid }
                val investCashMap = rawAccounts
                    .filter { it.kind == AccountKind.TIME_DEPOSIT || it.kind == AccountKind.BROKERAGE }
                    .associate { acc -> acc.id to acc.balanceCents }
                val accounts = rawAccounts.map { acc ->
                    if (acc.kind == AccountKind.TIME_DEPOSIT || acc.kind == AccountKind.BROKERAGE) {
                        val cash = investCashMap[acc.id] ?: acc.balanceCents
                        val holdings = trackedPositions.filter { it.accountId == acc.id }.sumOf { it.marketValueCents }
                        acc.copy(balanceCents = cash + holdings)
                    } else {
                        acc
                    }
                }
                val archivedAccounts = allAccounts.filter { it.archivedUnix != null }
                val allDisplayAccounts = accounts + archivedAccounts
                val manualAccountIds = v.listOfflineAccountIds().toSet()
                val effectiveAccountIds = resolveStatsAccountIds(state.selectedAccountIds, allDisplayAccounts)
                val queryAccountIds = if (effectiveAccountIds.isEmpty()) listOf(-1L) else effectiveAccountIds
                val totalBalance = if (state.selectedAccountIds.isNotEmpty()) {
                    allDisplayAccounts.filter { it.id in state.selectedAccountIds }.sumOf { it.balanceCents }
                } else {
                    allDisplayAccounts.filter { it.includeInTotal }.sumOf { it.balanceCents }
                }

                val pageFilter =
                    BookingFilter(
                        accountIds = queryAccountIds,
                        categoryId = null,
                        includeSubcategories = true,
                        uncategorizedOnly = false,
                        search = state.searchQuery.takeIf { it.isNotBlank() },
                        dateFrom = fromDate,
                        dateTo = toDate,
                        limit = 0u,
                        offset = 0u,
                        scope = BookingScope.ALL,
                        merchantKey = null,
                        direction = when (state.recordDirection) {
                            RecordFilterDirection.ALL -> BookingDirection.ALL
                            RecordFilterDirection.EXPENSE -> BookingDirection.EXPENSE
                            RecordFilterDirection.INCOME -> BookingDirection.INCOME
                        },
                        checked = if (state.selectedTab == WalletTab.RECORDS) state.filterChecked else null,
                        wholeDays = true,
                        withBalances = true,
                        respectInTotal = false,
                        excludeArchivedAccounts = false,
                    )
                val categories = v.listCategories(fromDate, toDate)
                val page = v.listTransactions(pageFilter).let { found ->
                    // The core only knows the saved English names of the default categories
                    val hits = categoriesShownAs(state.searchQuery, categories)
                    if (hits.isEmpty()) return@let found
                    val foundIds = found.transactions.mapTo(mutableSetOf()) { it.id }
                    found.copy(
                        transactions = v.listTransactions(pageFilter.copy(search = null)).transactions
                            .filter { it.id in foundIds || it.categoryId in hits },
                    )
                }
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

                val filterTemplates = v.listFilterTemplates().map { tpl ->
                    FilterTemplate(
                        id = tpl.id,
                        name = tpl.name,
                        accountIds = tpl.accountIds.toSet(),
                        includeCategoryIds = tpl.includeCategoryIds.toSet(),
                        excludeCategoryIds = tpl.excludeCategoryIds.toSet(),
                        includeTagIds = tpl.includeTagIds.toSet(),
                        excludeTagIds = tpl.excludeTagIds.toSet(),
                        direction = runCatching { RecordFilterDirection.valueOf(tpl.direction) }.getOrDefault(RecordFilterDirection.ALL),
                        checkedFilter = tpl.checkedFilter,
                    )
                }

                fun matchesTagFilters(b: Booking): Boolean {
                    val inc = state.filterIncludeTagIds
                    val exc = state.filterExcludeTagIds
                    if (inc.isNotEmpty() && b.tags.none { it.id in inc }) return false
                    if (exc.isNotEmpty() && b.tags.any { it.id in exc }) return false
                    return true
                }
                val tagFiltered = if (state.filterIncludeTagIds.isNotEmpty() || state.filterExcludeTagIds.isNotEmpty()) {
                    page.transactions.filter(::matchesTagFilters)
                } else {
                    page.transactions
                }

                fun loadSplits(bookings: List<Booking>) = buildMap<Long, List<TransactionSplit>> {
                    for (b in bookings) {
                        if (b.splitCount > 0u) {
                            val s = runCatching { v.listTransactionSplits(b.id) }.getOrDefault(emptyList())
                            if (s.isNotEmpty()) put(b.id, s)
                        }
                    }
                }
                val splitsByBookingId = loadSplits(tagFiltered)

                val hasCategoryFilters = state.filterIncludeCategoryIds.isNotEmpty() || state.filterExcludeCategoryIds.isNotEmpty()
                val filteredBookings = if (hasCategoryFilters) {
                    tagFiltered.filter { b ->
                        val parts = splitsByBookingId[b.id]
                        if (!parts.isNullOrEmpty()) {
                            parts.any { sp ->
                                sp.uuid !in splitTransferLinksByUuid &&
                                    !sp.note.startsWith("⇄") &&
                                    matchesCategoryFilters(sp.categoryId, state.filterIncludeCategoryIds, state.filterExcludeCategoryIds, catById)
                            }
                        } else {
                            matchesCategoryFilters(b.categoryId, state.filterIncludeCategoryIds, state.filterExcludeCategoryIds, catById)
                        }
                    }
                } else {
                    tagFiltered
                }

                // Walk arbitrary-depth category hierarchy (2, 3+ levels) up to root parent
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

                // Expand split bookings into synthetic per-part bookings (excluding transfer split parts
                // and respecting include/exclude category filters) so every chart adds up 1:1.
                fun withoutTransfers(bookings: List<Booking>, splits: Map<Long, List<TransactionSplit>>) = buildList<Booking> {
                    for (b in bookings) {
                        if (isNeutralTransfer(b)) continue
                        val parts = splits[b.id]
                        if (!parts.isNullOrEmpty()) {
                            for (sp in parts) {
                                if (sp.uuid in splitTransferLinksByUuid || sp.note.startsWith("⇄")) continue
                                if (sp.categoryId != null && sp.categoryId in neutralCatIds) continue
                                if (hasCategoryFilters && !matchesCategoryFilters(sp.categoryId, state.filterIncludeCategoryIds, state.filterExcludeCategoryIds, catById)) continue
                                val spCat = sp.categoryId?.let { catById[it] }
                                add(
                                    b.copy(
                                        amountCents = sp.amountCents,
                                        categoryId = sp.categoryId,
                                        categoryName = spCat?.editName?.ifBlank { spCat.name } ?: "",
                                        categoryColorHex = spCat?.colorHex ?: "",
                                        categorySymbol = spCat?.sfSymbol ?: "",
                                    ),
                                )
                            }
                        } else if (!hasCategoryFilters || matchesCategoryFilters(b.categoryId, state.filterIncludeCategoryIds, state.filterExcludeCategoryIds, catById)) {
                            add(b)
                        }
                    }
                }
                val effectiveNonTransferCurrent = withoutTransfers(filteredBookings, splitsByBookingId)

                // Roll spending up to top-level parent categories (split-aware, 3+ levels, excluding transfers)
                val spendingMap = mutableMapOf<Long?, MutableList<Booking>>()
                effectiveNonTransferCurrent
                    .filter { it.amountCents < 0L }
                    .forEach { b ->
                        val topCatId = rootCategoryId(b.categoryId)
                        spendingMap.getOrPut(topCatId) { mutableListOf() }.add(b)
                    }
                val totalOut = spendingMap.values.flatten().sumOf { abs(it.amountCents) }.coerceAtLeast(1L)
                val spending = spendingMap.entries.map { (topCatId, list) ->
                    val topCat = topCatId?.let { catById[it] }
                    val first = list.first()
                    val sum = list.sumOf { abs(it.amountCents) }
                    CategorySpending(
                        categoryId = topCatId,
                        name = topCat?.label
                            ?: categoryLabel(first.categoryName).ifBlank { tr("Uncategorized", "Ohne Kategorie") },
                        colorHex = topCat?.colorHex?.ifBlank { first.categoryColorHex }
                            ?: first.categoryColorHex.ifBlank { "#78909C" },
                        symbol = topCat?.sfSymbol?.ifBlank { first.categorySymbol } ?: first.categorySymbol,
                        amountCents = sum,
                        share = sum.toFloat() / totalOut.toFloat(),
                    )
                }.sortedByDescending { it.amountCents }

                // Nature of Spending (Needs / Wants / Savings — split-aware, excluding neutral transfers)
                val nonTransferCurrent = effectiveNonTransferCurrent
                val spendingNature = computeSpendingNature(nonTransferCurrent, categories)

                // Period-to-Period Comparison (current period vs previous equal-length period)
                val periodDays = when (effectiveRange) {
                    TimeRange.DAYS_7 -> 7L
                    TimeRange.DAYS_30 -> 30L
                    TimeRange.WEEKS_12 -> 84L
                    TimeRange.MONTHS_6 -> 180L
                    TimeRange.YEAR_1 -> 365L
                    TimeRange.TODAY -> 1L
                    TimeRange.THIS_WEEK -> 7L
                    TimeRange.THIS_MONTH -> daysBetween(cycleStart, cycleEnd).coerceAtLeast(1L) + 1L
                    TimeRange.THIS_YEAR -> 365L
                    TimeRange.CUSTOM -> {
                        val f = runCatching { LocalDate.parse(fromDate) }.getOrDefault(cycleStart)
                        val t = runCatching { LocalDate.parse(toDate) }.getOrDefault(today)
                        daysBetween(f, t).coerceAtLeast(1L) + 1L
                    }
                }
                val curStart = fromDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: today.minusDays(periodDays)
                val curEnd = runCatching { LocalDate.parse(toDate) }.getOrDefault(today)
                val prevEnd = curStart.minusDays(1)
                val prevStart = prevEnd.minusDays(periodDays - 1)
                val prevPage = v.listTransactions(
                    BookingFilter(
                        accountIds = queryAccountIds,
                        categoryId = null,
                        includeSubcategories = true,
                        uncategorizedOnly = false,
                        search = null,
                        dateFrom = prevStart.toString(),
                        dateTo = prevEnd.toString(),
                        limit = 0u,
                        offset = 0u,
                        scope = BookingScope.ALL,
                        merchantKey = null,
                        direction = BookingDirection.ALL,
                        checked = null,
                        wholeDays = false,
                        withBalances = false,
                        respectInTotal = false,
                        excludeArchivedAccounts = false,
                    ),
                )
                val lastYearStart = curStart.minusYears(1)
                val lastYearEnd = curEnd.minusYears(1)
                val lastYearPage = v.listTransactions(
                    BookingFilter(
                        accountIds = queryAccountIds,
                        categoryId = null,
                        includeSubcategories = true,
                        uncategorizedOnly = false,
                        search = null,
                        dateFrom = lastYearStart.toString(),
                        dateTo = lastYearEnd.toString(),
                        limit = 0u,
                        offset = 0u,
                        scope = BookingScope.ALL,
                        merchantKey = null,
                        direction = BookingDirection.ALL,
                        checked = null,
                        wholeDays = false,
                        withBalances = false,
                        respectInTotal = false,
                        excludeArchivedAccounts = false,
                    ),
                )
                val periodComparison = computePeriodComparison(
                    currentBookings = nonTransferCurrent,
                    previousBookings = prevPage.transactions.filter(::matchesTagFilters).let { withoutTransfers(it, loadSplits(it)) },
                    lastYearBookings = lastYearPage.transactions.filter(::matchesTagFilters).let { withoutTransfers(it, loadSplits(it)) },
                    curStart = curStart,
                    prevStart = prevStart,
                    lastYearStart = lastYearStart,
                    days = periodDays.toInt().coerceIn(2, 366),
                )

                val budgets = v.listCategoryBudgetProgress(today.year, today.month.number.toUInt())
                val rawWalletBudgets = v.listWalletBudgets()
                val walletBudgets = if (rawWalletBudgets.isEmpty()) {
                    emptyList()
                } else {
                    val periodTxCache = mutableMapOf<Pair<String, String>, List<Booking>>()
                    fun loadPeriodBookings(startIso: String, endIso: String): List<Booking> =
                        periodTxCache.getOrPut(startIso to endIso) {
                            v.listTransactions(
                                BookingFilter(
                                    accountIds = allDisplayAccounts.filter { it.includeInTotal }.map { it.id }.ifEmpty { listOf(-1L) },
                                    categoryId = null,
                                    includeSubcategories = true,
                                    uncategorizedOnly = false,
                                    search = null,
                                    dateFrom = startIso,
                                    dateTo = endIso,
                                    limit = 0u,
                                    offset = 0u,
                                    scope = BookingScope.ALL,
                                    merchantKey = null,
                                    direction = BookingDirection.EXPENSE,
                                    checked = null,
                                    wholeDays = false,
                                    withBalances = false,
                                    respectInTotal = false,
                                    excludeArchivedAccounts = false,
                                ),
                            ).transactions
                        }
                    rawWalletBudgets.map { b ->
                        val bPeriod = runCatching { BudgetPeriod.valueOf(b.period) }.getOrDefault(BudgetPeriod.MONTHLY)
                        val (bStart, bEnd, bLabel) = when (bPeriod) {
                            BudgetPeriod.MONTHLY -> {
                                val (ms, me) = billingMonthBounds(today, startDay)
                                Triple(ms.toString(), minOf(me, today).toString(), fmtSpan(ms, me))
                            }
                            BudgetPeriod.WEEKLY -> {
                                val mon = today.monday()
                                val sun = mon.plusDays(6)
                                Triple(mon.toString(), minOf(sun, today).toString(), fmtSpan(mon, sun))
                            }
                            BudgetPeriod.YEARLY -> {
                                val ys = LocalDate(today.year, 1, 1)
                                Triple(ys.toString(), today.toString(), "${today.year}")
                            }
                        }
                        val accSet = b.accountIds.toSet()
                        val catSet = b.categoryIds.toSet()
                        val tagSet = b.tagIds.toSet()
                        val txList = loadPeriodBookings(bStart, bEnd)
                        var spent = 0L
                        for (tx in txList) {
                            if (tx.amountCents >= 0L || isNeutralTransfer(tx)) continue
                            if (accSet.isNotEmpty() && tx.accountId !in accSet) continue
                            if (tagSet.isNotEmpty() && tx.tags.none { it.id in tagSet }) continue
                            val parts = if (tx.splitCount > 0u) {
                                splitsByBookingId[tx.id] ?: runCatching { v.listTransactionSplits(tx.id) }.getOrDefault(emptyList())
                            } else {
                                emptyList()
                            }
                            if (parts.isNotEmpty()) {
                                for (sp in parts) {
                                    if (sp.amountCents >= 0L || sp.uuid in splitTransferLinksByUuid || sp.note.startsWith("⇄")) continue
                                    if (sp.categoryId != null && sp.categoryId in neutralCatIds) continue
                                    if (catSet.isEmpty() || (sp.categoryId != null && sp.categoryId in catSet)) {
                                        spent += abs(sp.amountCents)
                                    }
                                }
                            } else if (catSet.isEmpty() || (tx.categoryId != null && tx.categoryId in catSet)) {
                                spent += abs(tx.amountCents)
                            }
                        }
                        val (first, last) = BudgetAnalytics.periodBounds(bPeriod, today, startDay, 0)
                        val expected = BudgetAnalytics.forecastCents(
                            spentCents = spent,
                            daysElapsed = daysBetween(first, today).toInt() + 1,
                            remainingDays = daysBetween(today, last).toInt(),
                            plannedCents = 0L,
                        )
                        WalletBudgetStatus(
                            id = b.id,
                            name = b.name,
                            period = bPeriod,
                            amountCents = b.amountCents,
                            currency = b.currency,
                            categoryIds = catSet,
                            accountIds = accSet,
                            tagIds = tagSet,
                            notifyTrendingOver = b.notifyTrendingOver,
                            notifyOverBudget = b.notifyOverBudget,
                            spentCents = spent,
                            periodLabel = bLabel,
                            trackStatus = BudgetAnalytics.classifyTrackStatus(spent, expected, b.amountCents),
                        )
                    }
                }
                val cashflowMonths = when {
                    periodDays > 200L -> 12u
                    periodDays > 100L -> 6u
                    else -> 6u
                }
                val cashflow = v.cashflowByPeriod(
                    PeriodGranularity.MONTH,
                    cashflowMonths,
                    queryAccountIds,
                    false,
                )
                val planned = v.listPlannedPayments(toDate, today.plusMonths(2).toString(), accountIds)
                val recurring = v.listRecurring(accountIds)
                val allTags = v.listTags()
                val tags = allTags.filter { !it.archived }
                val archivedTags = allTags.filter { it.archived }
                val connections = v.listBankConnections()
                val autoSyncStatus = connections.associate { it.id to AutoSync.status(v, it) }
                val possibleDuplicates = runCatching { v.possibleDuplicates() }.getOrDefault(emptyList())
                val ebAppId = v.getSetting(KEY_ENABLE_BANKING_APP_ID).orEmpty()
                val ebHasKey = !v.getSetting(KEY_ENABLE_BANKING_PRIVATE_KEY).isNullOrBlank()
                val ebRedirectUrl = v.getSetting(KEY_ENABLE_BANKING_REDIRECT_URL).orEmpty()
                val hasOwnFintsId = !v.getSetting(KEY_FINTS_PRODUCT_ID).isNullOrBlank()
                val builtinFintsId = runCatching { platform.core.fintsBuiltinProductIdAvailable() }.getOrDefault(false)
                val onboardingDismissed = v.getSetting(KEY_ONBOARDING_DISMISSED) == "1" ||
                    allAccounts.isNotEmpty() ||
                    page.transactions.isNotEmpty() ||
                    connections.isNotEmpty()

                // Compute true historical daily ETF valuation (replayed dated trades * historical
                // daily EUR closing prices) and anchor the final point to exact totalBalanceCents
                // when viewing up to today so Balance Trend matches the headline balance above it.
                val activeBalanceAccountIds = effectiveAccountIds.toSet()
                val activeHoldingsCents = trackedPositions
                    .filter { it.accountId in activeBalanceAccountIds }
                    .sumOf { it.marketValueCents }
                val activePortfolioSymbols = (
                    trackedPositions.filter { it.accountId in activeBalanceAccountIds }.map { it.symbol.uppercase() } +
                        portfolioTrades.filter { it.accountId in activeBalanceAccountIds }.map { it.symbol.uppercase() }
                    ).toSet()
                val dailyPricesEurBySymbol = activePortfolioSymbols.associateWith { sym ->
                    PortfolioTracker.decodeDailyPrices(v.getSetting("$KEY_ETF_HIST_PREFIX$sym"))
                }.filterValues { it.isNotEmpty() }
                val missingHistSymbols = activePortfolioSymbols.filter { sym ->
                    dailyPricesEurBySymbol[sym].isNullOrEmpty() && markHistoryFetched(sym)
                }
                if (missingHistSymbols.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val fetched = mutableMapOf<String, Map<String, Long>>()
                        for (sym in missingHistSymbols) {
                            PortfolioTracker.fetchHistoricalDailyPricesEur(sym).onSuccess { hist ->
                                if (hist.isNotEmpty()) fetched[sym] = hist
                            }
                        }
                        if (fetched.isNotEmpty()) {
                            vaultMutex.withLock {
                                val vv = vault ?: return@withLock
                                for ((sym, hist) in fetched) {
                                    vv.setSetting("$KEY_ETF_HIST_PREFIX$sym", PortfolioTracker.encodeDailyPrices(hist))
                                }
                            }
                            refreshLocked()
                        }
                    }
                }
                val sortedRawDays = page.dayBalances.sortedBy { it.date }
                val isUpToToday = toDate >= today.toString()
                val effectiveEndDate = if (isUpToToday) today.toString() else toDate
                val denseDays = densifyDailyBalances(
                    raw = sortedRawDays,
                    endDateIso = effectiveEndDate,
                    maxPoints = 84,
                )
                val historicalHoldingsByDate = PortfolioTracker.computeHistoricalHoldingsValueByDate(
                    dates = denseDays.map { it.date.take(10) },
                    activeAccountIds = activeBalanceAccountIds,
                    positions = trackedPositions,
                    trades = portfolioTrades,
                    dailyPricesEurBySymbol = dailyPricesEurBySymbol,
                )
                val cashOffsetCents = if (isUpToToday && denseDays.isNotEmpty()) {
                    (totalBalance - activeHoldingsCents) - denseDays.last().balanceCents
                } else {
                    0L
                }
                val adjustedDayBalances = denseDays.mapIndexed { idx, db ->
                    val dateKey = db.date.take(10)
                    val dayHoldings = if (isUpToToday && idx == denseDays.lastIndex) {
                        activeHoldingsCents
                    } else {
                        historicalHoldingsByDate[dateKey] ?: 0L
                    }
                    db.copy(balanceCents = db.balanceCents + cashOffsetCents + dayHoldings)
                }

                // Compute Cash Flow headline from the exact same non-transfer transactions as
                // Spending, Period Comparison, and Nature of Spending so every chart adds up 1:1.
                val computedIncomeCents = nonTransferCurrent.filter { it.amountCents > 0L }.sumOf { it.amountCents }
                val computedExpenseCents = nonTransferCurrent.filter { it.amountCents < 0L }.sumOf { abs(it.amountCents) }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = null,
                        activePeriodLabel = periodLabel,
                        accounts = accounts,
                        archivedAccounts = archivedAccounts,
                        manualAccountIds = manualAccountIds,
                        totalBalanceCents = totalBalance,
                        primaryCurrency = accounts.firstOrNull()?.currency ?: "EUR",
                        bookings = filteredBookings,
                        splitsByBookingId = splitsByBookingId,
                        dayBalances = adjustedDayBalances,
                        periodIncomeCents = computedIncomeCents,
                        periodExpenseCents = computedExpenseCents,
                        categories = categories,
                        spendingByCategory = spending,
                        spendingNature = spendingNature,
                        periodComparison = periodComparison,
                        budgets = budgets,
                        walletBudgets = walletBudgets,
                        cashflow = cashflow,
                        plannedPayments = planned,
                        recurringSeries = recurring,
                        tags = tags,
                        archivedTags = archivedTags,
                        bankConnections = connections,
                        autoSyncStatus = autoSyncStatus,
                        autoBackup = AutoBackup.info(v),
                        canBackUpAutomatically = platform.backupFolders != null,
                        possibleDuplicates = possibleDuplicates,
                        trackedPositions = trackedPositions,
                        portfolioTrades = portfolioTrades,
                        transferLinks = transferLinks,
                        splitTransferLinks = splitTransferLinks,
                        filterTemplates = filterTemplates,
                        investmentCashByAccount = investCashMap,
                        psd2State = it.psd2State.copy(
                            savedAppId = ebAppId,
                            hasPrivateKey = ebHasKey,
                            savedRedirectUrl = ebRedirectUrl,
                        ),
                        fintsBuiltinProductIdAvailable = builtinFintsId,
                        hasOwnFintsProductId = hasOwnFintsId,
                        onboardingDismissed = onboardingDismissed,
                    )
                }
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, error = e.message ?: e::class.simpleName) }
        }
    }

    fun runAutoCategorizeNow(onDone: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val count = vaultMutex.withLock {
                    val v = vault ?: return@withLock 0
                    AutoCategorizer.categorizeNew(v)
                }
                val msg = if (count > 0) {
                    tr("Auto-categorized $count transaction${if (count == 1) "" else "s"}", "$count ${if (count == 1) "Buchung" else "Buchungen"} zugeordnet")
                } else {
                    tr("No uncategorized matches found", "Keine passenden Buchungen ohne Kategorie gefunden")
                }
                _uiState.update { it.copy(snackbarMessage = msg) }
                refreshLocked()
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(msg) }
            } catch (e: Exception) {
                val err = tr("Auto-categorize failed: ${e.message}", "Zuordnen fehlgeschlagen: ${e.message}")
                _uiState.update { it.copy(snackbarMessage = err) }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onDone(err) }
            }
        }
    }

    private suspend fun refreshBookingsOnly() {
        refreshLocked()
    }

    override fun onCleared() {
        super.onCleared()
        closeActiveSyncSession()
        closeActivePsd2Enrollment()
        // Do not close the process-wide shared vault handle here; WalletVaultManager owns it
        // so Activity recreations never race on the Rust vault lock.
        vault = null
    }

    companion object {
        /**
         * The record in another synced account that belongs to a transfer: same amount and
         * currency, at most a week apart. Null if the nearest day has several, never a guess.
         */
        internal fun findTransferCounterpart(
            candidates: List<Booking>,
            signedCents: Long,
            currency: String,
            date: String,
            alreadyLinked: Set<Long>,
        ): Booking? {
            val day = LocalDate.parse(date.take(10))
            val byDistance = candidates
                .filter { it.amountCents == signedCents && it.currency == currency && it.splitCount == 0u && it.id !in alreadyLinked }
                .groupBy { abs(daysBetween(day, LocalDate.parse(it.bookingDate.take(10)))) }
            val nearest = byDistance.keys.filter { it <= 7 }.minOrNull() ?: return null
            return byDistance.getValue(nearest).singleOrNull()
        }

        private const val KEY_ENABLE_BANKING_APP_ID = "enablebanking.application_id"
        private const val KEY_ENABLE_BANKING_PRIVATE_KEY = "enablebanking.private_key_pem"
        private const val KEY_ENABLE_BANKING_REDIRECT_URL = "enablebanking.redirect_url"
        private const val KEY_FINTS_PRODUCT_ID = "fints.product_id"
        private const val KEY_ACCOUNT_ORDER = "girowallet.account_order"
        private const val KEY_TRANSFERS_MIGRATED = "girowallet.transfers_migrated_v3"
        private const val KEY_OFFLINE_BALANCES_SYNCED_V1 = "girowallet.offline_balances_synced_v1"
        private const val KEY_ETF_TRADES_SUBCAT_V1 = "girowallet.etf_trades_subcat_v1"
        private const val KEY_INVEST_CASH_PREFIX = "girowallet.invest_cash."
        private const val KEY_ETF_HIST_PREFIX = "girowallet.etf_hist."
        private const val KEY_ONBOARDING_DISMISSED = "girowallet.onboarding_dismissed"

        /**
         * Expands sparse booking-day balances into an evenly-spaced time grid (forward-filling
         * cash balance across quiet days) so Balance Trend shows realistic horizontal plateaus
         * and captures regular historical ETF price movements instead of connecting months-apart
         * bookings with straight diagonals.
         */
        internal fun densifyDailyBalances(
            raw: List<DailyBalance>,
            endDateIso: String,
            maxPoints: Int = 84,
        ): List<DailyBalance> {
            if (raw.isEmpty()) return emptyList()
            val sorted = raw.sortedBy { it.date.take(10) }
            val startDay = runCatching { LocalDate.parse(sorted.first().date.take(10)) }.getOrNull() ?: return sorted
            val rawEndDay = runCatching { LocalDate.parse(sorted.last().date.take(10)) }.getOrNull() ?: return sorted
            val reqEndDay = runCatching { LocalDate.parse(endDateIso.take(10)) }.getOrNull()
            val endDay = if (reqEndDay != null && reqEndDay.isAfter(rawEndDay)) reqEndDay else rawEndDay
            val totalDays = daysBetween(startDay, endDay).toInt()
            if (totalDays <= 1) return sorted

            val stepDays = ((totalDays + maxPoints - 1) / maxPoints).coerceAtLeast(1)
            val gridDates = ArrayList<LocalDate>(maxPoints + 2)
            var d = startDay
            while (d.isBefore(endDay)) {
                gridDates.add(d)
                d = d.plusDays(stepDays.toLong())
            }
            gridDates.add(endDay)

            var rawIdx = 0
            var currentBal = sorted.first().balanceCents
            val out = ArrayList<DailyBalance>(gridDates.size)
            for (gd in gridDates) {
                val iso = gd.toString()
                while (rawIdx < sorted.size && sorted[rawIdx].date.take(10) <= iso) {
                    currentBal = sorted[rawIdx].balanceCents
                    rawIdx++
                }
                out.add(DailyBalance(date = iso, balanceCents = currentBal))
            }
            return out
        }

        internal fun matchesCategoryFilters(
            categoryId: Long?,
            includeIds: Set<Long>,
            excludeIds: Set<Long>,
            catById: Map<Long, Category>,
        ): Boolean {
            if (includeIds.isEmpty() && excludeIds.isEmpty()) return true
            val chain = HashSet<Long>()
            var cur = categoryId
            while (cur != null && chain.add(cur)) {
                cur = catById[cur]?.parentId
            }
            if (excludeIds.isNotEmpty() && chain.any { it in excludeIds }) return false
            if (includeIds.isNotEmpty() && chain.none { it in includeIds }) return false
            return true
        }

        internal fun resolveStatsAccountIds(
            selectedAccountIds: Set<Long>,
            allAccounts: List<de.girocrab.wallet.core.Account>,
        ): List<Long> = if (selectedAccountIds.isNotEmpty()) {
            selectedAccountIds.toList()
        } else {
            // Explicitly pass every account (active + closed/archived) with "Include in Totals & Stats" ON
            // so Balance Trend & Statistics include closed accounts' historical balances until excluded.
            allAccounts.filter { it.includeInTotal }.map { it.id }
        }

        /** Rolling, so home says as much on the 1st as at the end of a month. */
        val HOME_RANGE = TimeRange.DAYS_30

        internal fun billingMonthBounds(today: LocalDate, startDay: Int): Pair<LocalDate, LocalDate> {
            val day = startDay.coerceIn(1, 28)
            val start = if (today.day >= day) {
                today.withDayOfMonth(day)
            } else {
                today.minusMonths(1).withDayOfMonth(day)
            }
            val end = start.plusMonths(1).minusDays(1)
            return start to end
        }

        private val ESSENTIALS = listOf(
            "home", "wohn", "miete", "rent", "groceries", "lebensmittel", "supermarkt", "drugstore", "drogerie",
            "getting around", "mobil", "transport", "bus & train", "fuel", "tanken",
            "bills & fees", "phone", "internet", "energie", "strom", "insurance", "versicher", "tax", "steuer", "loan", "kredit", "darlehen",
            "health", "doctor", "gesund", "children", "kinder", "education", "bildung", "child support",
        )

        private fun computeSpendingNature(bookings: List<Booking>, categories: List<Category>): SpendingNatureSummary {
            val roles = categories.associate { it.id to it.effectiveRole }
            var needs = 0L
            var wants = 0L
            var savings = 0L
            for (b in bookings) {
                if (b.amountCents >= 0L) continue
                val amount = abs(b.amountCents)
                val name = b.categoryPath.ifBlank { b.categoryName }.lowercase()
                when {
                    roles[b.categoryId] == CategoryRole.INVESTMENT || listOf("invest", "spar", "saving").any { it in name } -> savings += amount
                    ESSENTIALS.any { it in name } -> needs += amount
                    else -> wants += amount
                }
            }
            return SpendingNatureSummary(needsCents = needs, wantsCents = wants, savingsCents = savings)
        }

        private fun computePeriodComparison(
            currentBookings: List<Booking>,
            previousBookings: List<Booking>,
            lastYearBookings: List<Booking>,
            curStart: LocalDate,
            prevStart: LocalDate,
            lastYearStart: LocalDate,
            days: Int,
        ): PeriodComparisonData {
            val buckets = days.coerceIn(2, 30)
            fun buildSeries(
                list: List<Booking>,
                start: LocalDate,
                extract: (Booking) -> Long,
            ): List<Long> {
                val perBucket = LongArray(buckets)
                for (b in list) {
                    val v = extract(b)
                    if (v == 0L) continue
                    val d = runCatching { LocalDate.parse(b.bookingDate.take(10)) }.getOrNull() ?: continue
                    val dayOffset = daysBetween(start, d).toInt()
                    if (dayOffset in 0 until days) {
                        val idx = ((dayOffset.toLong() * buckets) / days).toInt().coerceIn(0, buckets - 1)
                        perBucket[idx] += v
                    }
                }
                val cumulative = ArrayList<Long>(buckets)
                var running = 0L
                for (v in perBucket) {
                    running += v
                    cumulative.add(running)
                }
                return cumulative
            }

            fun forMetric(extract: (Booking) -> Long): ComparisonMetricSeries {
                val cur = buildSeries(currentBookings, curStart, extract)
                val prev = buildSeries(previousBookings, prevStart, extract)
                val ly = buildSeries(lastYearBookings, lastYearStart, extract)
                return ComparisonMetricSeries(
                    currentTotalCents = cur.lastOrNull() ?: 0L,
                    previousTotalCents = prev.lastOrNull() ?: 0L,
                    lastYearTotalCents = ly.lastOrNull() ?: 0L,
                    currentCumulative = cur,
                    previousCumulative = prev,
                    lastYearCumulative = ly,
                )
            }

            val endDate = curStart.plusDays((days - 1).coerceAtLeast(0).toLong())
            val midDate = curStart.plusDays((days / 2).toLong())
            return PeriodComparisonData(
                cashFlow = forMetric { it.amountCents },
                expenses = forMetric { if (it.amountCents < 0L) abs(it.amountCents) else 0L },
                income = forMetric { if (it.amountCents > 0L) it.amountCents else 0L },
                startDateIso = curStart.toString(),
                midDateIso = midDate.toString(),
                endDateIso = endDate.toString(),
            )
        }
    }
}
