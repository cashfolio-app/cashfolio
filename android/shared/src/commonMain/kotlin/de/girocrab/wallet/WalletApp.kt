package de.girocrab.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletTab
import de.girocrab.wallet.model.WalletViewModel
import de.girocrab.wallet.model.previous
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.LocalWalletCore
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.IosTabBar
import de.girocrab.wallet.ui.components.LocalIosStyle
import de.girocrab.wallet.ui.components.TabItem
import de.girocrab.wallet.ui.components.TopAppBar
import de.girocrab.wallet.ui.screens.AccountEditSheet
import de.girocrab.wallet.ui.screens.AddAccountSheet
import de.girocrab.wallet.ui.screens.AllAccountsSheet
import de.girocrab.wallet.ui.screens.BankSyncSheet
import de.girocrab.wallet.ui.screens.BudgetDetailScreen
import de.girocrab.wallet.ui.screens.BudgetEditorSheet
import de.girocrab.wallet.ui.screens.CategoryManagerSheet
import de.girocrab.wallet.ui.screens.CategoryPickerDialog
import de.girocrab.wallet.ui.screens.DuplicatesSheet
import de.girocrab.wallet.ui.screens.FilterAndDateSheet
import de.girocrab.wallet.ui.screens.HomeScreen
import de.girocrab.wallet.ui.screens.PlanningScreen
import de.girocrab.wallet.ui.screens.PortfolioSheet
import de.girocrab.wallet.ui.screens.PrivacySettingsSheet
import de.girocrab.wallet.ui.screens.QuickAddRecordSheet
import de.girocrab.wallet.ui.screens.RecordDetailSheet
import de.girocrab.wallet.ui.screens.RecordsScreen
import de.girocrab.wallet.ui.screens.StatsScreen
import de.girocrab.wallet.ui.screens.TagManagerDialog
import de.girocrab.wallet.ui.screens.WalletBottomPeriodBar
import de.girocrab.wallet.ui.screens.WalletMigrationSheet
import de.girocrab.wallet.ui.screens.WelcomeOnboardingDialog
import de.girocrab.wallet.ui.theme.GiroWalletTheme
import de.girocrab.wallet.ui.theme.WalletEmerald
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the shared app needs from the activity or view controller that shows it. */
interface AppHost {
    /** Asks for biometrics or the device code. Calls [onSuccess] only if the user may enter. */
    fun unlock(onSuccess: () -> Unit)

    /** Back on the lock screen: leaves the app without touching what is open below. */
    fun leave() {}

    /** Hides the content from screenshots and the app switcher, as far as the system allows. */
    fun setPrivacyScreen(enabled: Boolean)
}

/** Bank login redirects received by the platform, waiting for the app to handle them. */
class CallbackUrls {
    private val pending = MutableStateFlow<String?>(null)
    val url: StateFlow<String?> = pending.asStateFlow()

    /** Returns false and ignores the address if it is not a bank login redirect. */
    fun offer(url: String): Boolean {
        if (!isCallback(url)) return false
        pending.value = url
        return true
    }

    fun handled(url: String) {
        pending.compareAndSet(url, null)
    }

    companion object {
        private val callback = Regex(
            "^(?:(?:cashfolio|girowallet):|https?://localhost(?::\\d+)?/(?:cashfolio|girocrab)/callback)",
            RegexOption.IGNORE_CASE,
        )

        fun isCallback(url: String): Boolean = callback.containsMatchIn(url)
    }
}

@Composable
fun WalletApp(platform: AppPlatform, host: AppHost, callbackUrls: CallbackUrls) {
    CompositionLocalProvider(LocalWalletCore provides platform.core) {
        GiroWalletTheme {
            val vm: WalletViewModel = viewModel { WalletViewModel(platform) }
            val state by vm.uiState.collectAsStateWithLifecycle()
            val callbackUrl by callbackUrls.url.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) { vm.useCurrentLanguage() }

            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(lifecycle, state.isLoading) {
                if (state.isLoading) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        vm.autoSync()
                        delay(15.minutes)
                    }
                }
            }

            LaunchedEffect(callbackUrl) {
                val url = callbackUrl ?: return@LaunchedEffect
                vm.handleOAuthCallback(url)
                callbackUrls.handled(url)
            }

            LaunchedEffect(state.screenshotProtection) { host.setPrivacyScreen(state.screenshotProtection) }

            Box(modifier = Modifier.fillMaxSize()) {
                WalletAppShell(vm = vm)
                if (state.isLocked) {
                    BiometricLockOverlay(onUnlockRequest = { host.unlock { vm.unlockApp() } }, onLeave = host::leave)
                }
            }
        }
    }
}

@Composable
private fun BiometricLockOverlay(onUnlockRequest: () -> Unit, onLeave: () -> Unit) {
    SystemBackHandler(onBack = onLeave)
    LaunchedEffect(Unit) { onUnlockRequest() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(WalletEmerald.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = WalletEmerald,
                    modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = tr("CashFolio Locked", "CashFolio ist gesperrt"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("Your financial data is encrypted locally on this device.", "Deine Finanzdaten liegen verschlüsselt auf diesem Gerät."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onUnlockRequest) {
                Text(tr("Unlock", "Entsperren"))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletAppShell(vm: WalletViewModel) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showQuickAdd by remember { mutableStateOf(false) }
    var showAddAccount by remember { mutableStateOf(false) }
    var showAllAccounts by remember { mutableStateOf(false) }
    var showDuplicates by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showPrivacySettings by remember { mutableStateOf(false) }
    var showBankSync by remember { mutableStateOf(false) }
    var showWalletMigration by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var showTagManager by remember { mutableStateOf(false) }
    var activeBooking by remember { mutableStateOf<Booking?>(null) }
    var quickCategoryBooking by remember { mutableStateOf<Booking?>(null) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var portfolioAccount by remember { mutableStateOf<Account?>(null) }
    var editingBudget by remember { mutableStateOf<WalletBudgetStatus?>(null) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    var detailBudgetId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearSnackbar()
    }

    // Re-open Bank Sync sheet automatically if a TAN/PIN/app-approval prompt arrives while minimized
    LaunchedEffect(state.bankSyncState) {
        if (state.bankSyncState is de.girocrab.wallet.sync.BankSyncState.ChallengeRequired ||
            state.bankSyncState is de.girocrab.wallet.sync.BankSyncState.PinRequired
        ) {
            showBankSync = true
        }
    }

    SystemBackHandler(enabled = !state.isLocked && state.previous() != null) { vm.goBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Text(
                        text = when (state.selectedTab) {
                            WalletTab.HOME -> "CashFolio"
                            WalletTab.RECORDS -> tr("Records", "Buchungen")
                            WalletTab.PLANNING -> tr("Planning", "Planung")
                            WalletTab.STATS -> tr("Statistics", "Statistik")
                        },
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = { vm.togglePrivacyMode() }) {
                        Icon(
                            imageVector = if (state.privacyMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = tr("Toggle privacy mode", "Beträge ein- oder ausblenden"),
                            tint = if (state.privacyMode) WalletEmerald else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showPrivacySettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = tr("Settings", "Einstellungen"),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showQuickAdd = true },
                containerColor = WalletEmerald,
                contentColor = Color.White,
                shape = CircleShape,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = tr("Add Record", "Neue Buchung"), modifier = Modifier.size(28.dp))
            }
        },
        bottomBar = {
            Column {
                if (state.selectedTab == WalletTab.RECORDS || state.selectedTab == WalletTab.STATS) {
                    WalletBottomPeriodBar(
                        state = state,
                        showDirectionAndCategory = state.selectedTab == WalletTab.RECORDS,
                        onSelectRange = vm::selectRange,
                        onStepPeriod = vm::stepPeriod,
                        onSetCustomRange = vm::setCustomDateRange,
                        onOpenSheet = { showFilterSheet = true },
                    )
                }
                val tabs = WalletTab.entries.map { tab ->
                    val icon = when (tab) {
                        WalletTab.HOME -> Icons.Rounded.Home
                        WalletTab.RECORDS -> Icons.Rounded.ReceiptLong
                        WalletTab.PLANNING -> Icons.Rounded.CalendarMonth
                        WalletTab.STATS -> Icons.Rounded.BarChart
                    }
                    TabItem(tab.label, icon, state.selectedTab == tab) { vm.selectTab(tab) }
                }
                if (LocalIosStyle.current) {
                    IosTabBar(tabs)
                } else {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = tab.selected,
                                onClick = tab.onClick,
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                state.isLoading && state.accounts.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = WalletEmerald)
                    }
                }
                state.error != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr("Vault Error", "Deine Daten konnten nicht geöffnet werden"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(state.error ?: "", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = vm::retryOpen) {
                            Text(tr("Retry", "Erneut versuchen"))
                        }
                    }
                }
                else -> {
                    when (state.selectedTab) {
                        WalletTab.HOME -> HomeScreen(
                            state = state,
                            onSelectSingleAccount = vm::selectSingleAccount,
                            onToggleAccount = vm::toggleAccountSelection,
                            onClearAccounts = vm::clearAccountSelection,
                            onAddAccountClick = { showAddAccount = true },
                            onOpenRecords = { vm.selectTab(WalletTab.RECORDS) },
                            onOpenPlanning = { vm.selectTab(WalletTab.PLANNING) },
                            onOpenBudgetDetail = { detailBudgetId = it.id },
                            onOpenStatsTab = vm::openStatsTab,
                            onBookingClick = { activeBooking = it },
                            onCategoryIconClick = { quickCategoryBooking = it },
                            onEditAccountClick = { editingAccount = it },
                            onManageAccountsClick = { showAllAccounts = true },
                            onFixBackup = { showPrivacySettings = true },
                            onSyncBank = {
                                showBankSync = true
                                vm.startSync(it.id)
                            },
                            onRefreshPrices = { vm.refreshPortfolioPrices() },
                            onOpenPortfolio = { portfolioAccount = it },
                        )
                        WalletTab.RECORDS -> RecordsScreen(
                            state = state,
                            onSearchChange = vm::setSearchQuery,
                            onBookingClick = { activeBooking = it },
                            onCategoryIconClick = { quickCategoryBooking = it },
                            onToggleChecked = vm::toggleBookingChecked,
                            onDeleteBookings = vm::deleteBookings,
                            onOpenDuplicates = { showDuplicates = true },
                            onApplyTemplate = vm::applyFilterTemplate,
                            onClearAllFilters = vm::clearAllInstantFilters,
                            onRemoveFilter = vm::removeFilter,
                        )
                        WalletTab.PLANNING -> PlanningScreen(
                            state = state,
                            onAddOrEditBudget = { existing ->
                                editingBudget = existing
                                showBudgetEditor = true
                            },
                            onOpenBudgetDetail = { budget ->
                                detailBudgetId = budget.id
                            },
                        )
                        WalletTab.STATS -> StatsScreen(
                            state = state,
                            onSelectStatsTab = vm::selectStatsTab,
                            onBookingClick = { activeBooking = it },
                            onOpenCategory = vm::openStatsCategory,
                            onOpenCategoryRecords = vm::openCategoryRecords,
                            onApplyTemplate = vm::applyFilterTemplate,
                            onClearAllFilters = vm::clearAllInstantFilters,
                            onRemoveFilter = vm::removeFilter,
                        )
                    }
                }
            }
        }
    }

    if (showQuickAdd) {
        val manualAccounts = state.accounts.filter { it.id in state.manualAccountIds }
        val recentPayees = remember(state.bookings) {
            state.bookings.mapNotNull { it.merchantName.ifBlank { it.counterparty }.takeIf { s -> s.isNotBlank() } }
                .distinct()
                .take(20)
        }
        QuickAddRecordSheet(
            accounts = manualAccounts,
            allAccounts = state.accounts + state.archivedAccounts,
            manualAccountIds = state.manualAccountIds,
            categories = state.categories,
            tags = state.tags,
            recentPayees = recentPayees,
            categoryByPayee = remember(state.bookings) {
                state.bookings.sortedBy { it.bookingDate }
                    .mapNotNull { b -> b.categoryId?.let { b.counterparty.trim().lowercase() to it } }.toMap()
            },
            defaultAccountId = state.selectedAccountIds.firstOrNull { it in state.manualAccountIds },
            currency = state.primaryCurrency,
            privacyMode = state.privacyMode,
            onDismiss = { showQuickAdd = false },
            onCreateAccountClick = {
                showQuickAdd = false
                showAddAccount = true
            },
            onCreateTag = { name, cb -> vm.createTag(name, onCreated = cb) },
            onSave = vm::addRecord,
        )
    }

    if (showFilterSheet) {
        FilterAndDateSheet(
            state = state,
            showDirectionAndCategory = state.selectedTab == WalletTab.RECORDS,
            onDismiss = { showFilterSheet = false },
            onApply = vm::applyFilters,
            onApplyTemplate = { vm.applyFilterTemplate(it) },
            onSaveTemplate = vm::saveFilterTemplate,
            onDeleteTemplate = vm::deleteFilterTemplate,
        )
    }

    if (showAllAccounts) {
        AllAccountsSheet(
            activeAccounts = state.accounts,
            archivedAccounts = state.archivedAccounts,
            privacyMode = state.privacyMode,
            onDismiss = { showAllAccounts = false },
            onAddAccount = { showAddAccount = true },
            onEditAccount = { editingAccount = it },
            onReopenAccount = vm::reopenAccount,
            onMoveAccount = vm::moveAccountOrder,
        )
    }

    editingAccount?.let { acc ->
        val fresh = (state.accounts + state.archivedAccounts).firstOrNull { it.id == acc.id } ?: acc
        AccountEditSheet(
            account = fresh,
            isManualAccount = fresh.id in state.manualAccountIds,
            onDismiss = { editingAccount = null },
            onSave = vm::updateAccount,
            onArchive = vm::archiveAccount,
            onReopen = vm::reopenAccount,
            onDelete = vm::deleteAccount,
            onOpenPortfolio = { portfolioAccount = it },
            onLoadEarliestDate = vm::earliestBookingDateForAccount,
            onPreviewImport = vm::previewFileImport,
            onCommitImport = { bytes, fileName, accountId, onDone ->
                vm.importFileIntoAccount(bytes, fileName, accountId, null, onDone)
            },
        )
    }

    portfolioAccount?.let { acc ->
        val fresh = state.accounts.firstOrNull { it.id == acc.id } ?: acc
        PortfolioSheet(
            account = fresh,
            positions = state.trackedPositions.filter { it.accountId == fresh.id },
            trades = state.portfolioTrades.filter { it.accountId == fresh.id },
            availableCashCents = state.investmentCashByAccount[fresh.id] ?: 0L,
            privacyMode = state.privacyMode,
            isRefreshing = state.isRefreshingPrices,
            onDismiss = { portfolioAccount = null },
            onSearch = vm::searchSecurities,
            onSetAvailableCash = vm::setInvestmentCash,
            onAddPosition = vm::addTrackedPosition,
            onTradePosition = vm::tradeTrackedPosition,
            onEditTrade = vm::updatePortfolioTrade,
            onDeletePosition = vm::deleteTrackedPosition,
            onDeleteTrade = vm::deletePortfolioTrade,
            onRefreshPrices = { accId -> vm.refreshPortfolioPrices(accId) },
            onImportTradesCsv = vm::importPortfolioTradesCsv,
        )
    }

    if (showDuplicates) {
        DuplicatesSheet(
            duplicates = state.possibleDuplicates,
            privacyMode = state.privacyMode,
            onDismiss = { showDuplicates = false },
            onMerge = { vm.mergeDuplicate(it, keepBank = true) },
            onDismissDuplicate = vm::dismissDuplicate,
            onMergeAll = vm::mergeAllDuplicates,
        )
    }

    if (showAddAccount) {
        AddAccountSheet(
            onDismiss = { showAddAccount = false },
            onCreate = vm::createAccount,
            onPreviewCsvImport = { bytes, fileName -> vm.previewFileImport(bytes, fileName, null) },
            onCommitCsvImport = { bytes, fileName, customName, onDone ->
                vm.importFileIntoAccount(bytes, fileName, null, customName, onDone)
            },
        )
    }

    activeBooking?.let { booking ->
        val fresh = state.bookings.firstOrNull { it.id == booking.id } ?: booking
        val link = state.transferLinks.firstOrNull { it.outId == fresh.id || it.inId == fresh.id }
        val splitLinks = state.splitTransferLinks.filter { it.parentBookingId == fresh.id }
        val trade = state.portfolioTrades.firstOrNull { it.bookingId == fresh.id }
        val allWithArchived = state.accounts + state.archivedAccounts
        RecordDetailSheet(
            booking = fresh,
            isManualAccount = fresh.accountId in state.manualAccountIds,
            allAccounts = allWithArchived,
            manualAccounts = allWithArchived.filter { it.id in state.manualAccountIds },
            transferLink = link,
            splitTransferLinks = splitLinks,
            linkedTrade = trade,
            categories = state.categories,
            tags = state.tags,
            privacyMode = state.privacyMode,
            onDismiss = { activeBooking = null },
            onOpenPortfolio = if (trade != null) {
                {
                    portfolioAccount = state.accounts.firstOrNull { it.id == fresh.accountId }
                }
            } else {
                null
            },
            onCreateTag = { name, cb -> vm.createTag(name, onCreated = cb) },
            onLoadSplits = vm::loadBookingSplits,
            onSaveFull = { amount, date, catId, cp, purpose, note, tagIds, checked, splits, splitTransfers ->
                vm.saveRecordFull(fresh, amount, date, catId, cp, purpose, note, tagIds, checked, splits, splitTransfers)
            },
            onSaveTransfer = { fromId, toId, absAmt, date, label, purpose, note, tagIds, checked ->
                vm.updateTransfer(fresh, fromId, toId, absAmt, date, label, purpose, note, tagIds, checked)
            },
            onMarkRecurring = { interval -> vm.markBookingRecurring(fresh.id, interval) },
            onDuplicate = { vm.duplicateBooking(fresh) },
            onDelete = { vm.deleteBooking(fresh.id) },
        )
    }

    quickCategoryBooking?.let { booking ->
        val fresh = state.bookings.firstOrNull { it.id == booking.id } ?: booking
        CategoryPickerDialog(
            categories = state.categories,
            selectedId = fresh.categoryId,
            title = tr("Change Category", "Kategorie ändern"),
            topLevelOptionLabel = tr("Uncategorized", "Ohne Kategorie"),
            onDismiss = { quickCategoryBooking = null },
            onSelect = { catId ->
                vm.updateBookingCategory(fresh.id, catId)
                quickCategoryBooking = null
            },
        )
    }

    detailBudgetId?.let { id ->
        val detailBudget = state.walletBudgets.firstOrNull { it.id == id }
        if (detailBudget != null) {
            BudgetDetailScreen(
                budget = detailBudget,
                state = state,
                refreshKey = state.bookings.size to state.walletBudgets,
                onLoadAnalysis = vm::loadBudgetAnalysis,
                onEditBudget = {
                    editingBudget = detailBudget
                    showBudgetEditor = true
                },
                onBookingClick = { activeBooking = it },
                onCategoryIconClick = { quickCategoryBooking = it },
                onDismiss = { detailBudgetId = null },
            )
        } else if (!state.isLoading && state.walletBudgets.isNotEmpty()) {
            detailBudgetId = null
        }
    }

    if (showBudgetEditor) {
        BudgetEditorSheet(
            categories = state.categories,
            accounts = state.accounts,
            tags = state.tags,
            primaryCurrency = state.primaryCurrency,
            editingBudget = editingBudget,
            onDismiss = { showBudgetEditor = false },
            onSaveBudget = vm::saveWalletBudget,
            onDeleteBudget = vm::deleteWalletBudget,
        )
    }

    // Steps aside for the pages opened from it and is back when they close
    if (showPrivacySettings && !showCategoryManager && !showTagManager) {
        PrivacySettingsSheet(
            state = state,
            onDismiss = { showPrivacySettings = false },
            onTogglePrivacyMode = vm::togglePrivacyMode,
            onToggleScreenshotProtection = vm::setScreenshotProtection,
            onToggleBiometricLock = vm::setBiometricLockEnabled,
            onSetMonthStartDay = vm::setMonthStartDay,
            onExportBackup = vm::exportEncryptedBackup,
            onRestoreBackup = vm::restoreEncryptedBackup,
            onStartAutoBackup = vm::startAutoBackup,
            onStopAutoBackup = vm::stopAutoBackup,
            onOpenBankSync = { showBankSync = true },
            onOpenWalletMigration = {
                showWalletMigration = true
            },
            onOpenCategoryManager = {
                showCategoryManager = true
            },
            onOpenTagManager = {
                showTagManager = true
            },
        )
    }

    if (showTagManager) {
        TagManagerDialog(
            activeTags = state.tags,
            archivedTags = state.archivedTags,
            onDismiss = { showTagManager = false },
            onCreateTag = { name -> vm.createTag(name) },
            onSetTagArchived = vm::setTagArchived,
            onRenameTag = vm::renameTag,
            onDeleteTag = vm::deleteTag,
        )
    }

    if (showCategoryManager) {
        CategoryManagerSheet(
            categories = state.categories,
            snackbarMessage = state.snackbarMessage,
            onClearSnackbar = vm::clearSnackbar,
            onDismiss = { showCategoryManager = false },
            onAutoFixImported = vm::reconcileCategoriesNow,
            onAutoCategorize = { onDone -> vm.runAutoCategorizeNow(onDone) },
            onMergeCategory = vm::mergeCategoryInto,
            onMoveCategoryUnder = vm::moveCategoryUnder,
            onRenameCategory = vm::renameCategory,
            onDeleteCategory = vm::deleteCategorySafe,
        )
    }

    if (showBankSync) {
        BankSyncSheet(
            state = state,
            onDismiss = { showBankSync = false },
            onStartSync = vm::startSync,
            onStartSyncAll = vm::startSyncAll,
            onRefreshPortfolio = { accId -> vm.refreshPortfolioPrices(accId) },
            onSubmitTan = vm::submitTan,
            onConfirmDecoupled = vm::confirmDecoupled,
            onSkipChallenge = vm::skipChallenge,
            onCancelSync = vm::cancelSync,
            onDismissSyncResult = vm::dismissSyncResult,
            onDeleteConnection = vm::deleteBankConnection,
            onAddFinTsConnection = vm::addFinTsConnection,
            onSaveFintsProductId = vm::saveFintsProductId,
            onSaveEnableBankingCredentials = vm::saveEnableBankingCredentials,
            onListPsd2Banks = vm::listPsd2Banks,
            onStartPsd2Enrollment = vm::startPsd2Enrollment,
            onCompletePsd2Enrollment = vm::completePsd2Enrollment,
            onCancelPsd2Enrollment = vm::cancelPsd2Enrollment,
        )
    }

    if (showWalletMigration) {
        WalletMigrationSheet(
            onDismiss = { showWalletMigration = false },
            onImportApi = vm::importFromBudgetBakersApi,
            onImportCsv = { bytes, fileName, onDone ->
                vm.importFileIntoAccount(bytes, fileName, null, null) { summary ->
                    if (!summary.startsWith(tr("Import failed", "Import fehlgeschlagen"), ignoreCase = true)) {
                        vm.dismissOnboarding()
                    }
                    onDone(summary)
                }
            },
        )
    }

    if (!state.isLoading &&
        !state.isLocked &&
        !state.onboardingDismissed &&
        state.bookings.isEmpty() &&
        state.bankConnections.isEmpty() &&
        !showWalletMigration &&
        !showBankSync &&
        !showAddAccount
    ) {
        WelcomeOnboardingDialog(
            onConnectBank = { showBankSync = true },
            onMigrateFromWallet = {
                showWalletMigration = true
            },
            onStartManually = {
                showAddAccount = true
            },
            onRestoreBackup = vm::restoreEncryptedBackup,
            onSkip = vm::dismissOnboarding,
        )
    }
}
