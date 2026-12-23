package de.girocrab.wallet

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletTab
import de.girocrab.wallet.model.WalletViewModel
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.ui.screens.AccountEditSheet
import de.girocrab.wallet.ui.screens.AddAccountSheet
import de.girocrab.wallet.ui.screens.AllAccountsSheet
import de.girocrab.wallet.ui.screens.BankSyncSheet
import de.girocrab.wallet.ui.screens.CategoryManagerSheet
import de.girocrab.wallet.ui.screens.CategoryPickerDialog
import de.girocrab.wallet.ui.screens.DuplicatesSheet
import de.girocrab.wallet.ui.screens.FilterAndDateSheet
import de.girocrab.wallet.ui.screens.BudgetDetailScreen
import de.girocrab.wallet.ui.screens.BudgetEditorSheet
import de.girocrab.wallet.ui.screens.HomeScreen
import de.girocrab.wallet.ui.screens.PlanningScreen
import de.girocrab.wallet.ui.screens.PortfolioSheet
import de.girocrab.wallet.ui.screens.PrivacySettingsSheet
import de.girocrab.wallet.ui.screens.QuickAddRecordSheet
import de.girocrab.wallet.ui.screens.QuickCategoryPickerSheet
import de.girocrab.wallet.ui.screens.RecordDetailSheet
import de.girocrab.wallet.ui.screens.RecordsScreen
import de.girocrab.wallet.ui.screens.StatsScreen
import de.girocrab.wallet.ui.screens.TagManagerDialog
import de.girocrab.wallet.ui.screens.WalletBottomPeriodBar
import de.girocrab.wallet.ui.screens.WalletMigrationSheet
import de.girocrab.wallet.ui.screens.WelcomeOnboardingDialog
import de.girocrab.wallet.ui.theme.GiroWalletTheme
import de.girocrab.wallet.ui.theme.WalletEmerald
import uniffi.girocrab_core.Account
import uniffi.girocrab_core.Booking
import uniffi.girocrab_core.CategoryBudgetStatus

class MainActivity : FragmentActivity() {

    private var pendingCallbackUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractCallbackUrl(intent)?.let { pendingCallbackUrl = it }
        enableEdgeToEdge()
        setContent {
            GiroWalletTheme {
                val vm: WalletViewModel = viewModel()
                val state by vm.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(pendingCallbackUrl) {
                    val url = pendingCallbackUrl ?: return@LaunchedEffect
                    vm.handleOAuthCallback(url)
                    pendingCallbackUrl = null
                }

                LaunchedEffect(state.screenshotProtection) {
                    if (state.screenshotProtection) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    WalletAppShell(
                        vm = vm,
                    )
                    if (state.isLocked) {
                        BiometricLockOverlay(
                            onUnlockRequest = {
                                promptBiometric(
                                    onSuccess = { vm.unlockApp() },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractCallbackUrl(intent)?.let { pendingCallbackUrl = it }
    }

    private fun extractCallbackUrl(intent: Intent?): String? {
        val data = intent?.data ?: return null
        val scheme = data.scheme?.lowercase() ?: return null
        val isLocalhostCallback = data.host == "localhost" && (
            data.path?.startsWith("/cashfolio/callback") == true ||
                data.path?.startsWith("/girocrab/callback") == true
            )
        return if (scheme == "cashfolio" || scheme == "girowallet" || isLocalhostCallback) {
            data.toString()
        } else {
            null
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock CashFolio")
            .setSubtitle("Authenticate to access your local encrypted vault")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun BiometricLockOverlay(onUnlockRequest: () -> Unit) {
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
                text = "CashFolio Locked",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your financial data is encrypted locally on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onUnlockRequest) {
                Text("Unlock")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletAppShell(
    vm: WalletViewModel,
) {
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

    BackHandler(enabled = state.selectedTab != WalletTab.HOME) {
        vm.selectTab(WalletTab.HOME)
    }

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
                            WalletTab.RECORDS -> "Records"
                            WalletTab.PLANNING -> "Planning"
                            WalletTab.STATS -> "Statistics"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (state.selectedTab == WalletTab.HOME || state.selectedTab == WalletTab.RECORDS) {
                        IconButton(onClick = { showBankSync = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Bank Sync",
                                tint = WalletEmerald,
                            )
                        }
                    }
                    IconButton(onClick = { vm.togglePrivacyMode() }) {
                        Icon(
                            imageVector = if (state.privacyMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle privacy mode",
                            tint = if (state.privacyMode) WalletEmerald else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showPrivacySettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Privacy & Vault Settings",
                            tint = WalletEmerald,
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
                Icon(Icons.Rounded.Add, contentDescription = "Add Record", modifier = Modifier.size(28.dp))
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
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    WalletTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            WalletTab.HOME -> Icons.Rounded.Home
                            WalletTab.RECORDS -> Icons.Rounded.ReceiptLong
                            WalletTab.PLANNING -> Icons.Rounded.CalendarMonth
                            WalletTab.STATS -> Icons.Rounded.BarChart
                        }
                        NavigationBarItem(
                            selected = state.selectedTab == tab,
                            onClick = { vm.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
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
                        Text("Vault Error", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(state.error ?: "", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = vm::retryOpen) {
                            Text("Retry")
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
                            onOpenFilterSheet = { showFilterSheet = true },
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
                            onOpenCategoryRecords = vm::openCategoryRecords,
                            onApplyTemplate = vm::applyFilterTemplate,
                            onClearAllFilters = vm::clearAllInstantFilters,
                            onOpenFilterSheet = { showFilterSheet = true },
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
                    activeBooking = null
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
            onSaveTransfer = { fromId, toId, absAmt, date, label, note, tagIds, checked ->
                vm.updateTransfer(fresh, fromId, toId, absAmt, date, label, note, tagIds, checked)
            },
            onMirrorAsTransfer = { targetId -> vm.mirrorBankBookingAsTransfer(fresh, targetId) },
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
            title = "Change Category",
            topLevelOptionLabel = "Uncategorized",
            onDismiss = { quickCategoryBooking = null },
            onSelect = { catId ->
                vm.updateBookingCategory(fresh.id, catId)
                quickCategoryBooking = null
            },
        )
    }

    if (!state.isLocked) {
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
            } else if (!state.isLoading) {
                detailBudgetId = null
            }
        }
    }

    if (showBudgetEditor) {
        BudgetEditorSheet(
            categories = state.categories,
            accounts = state.accounts,
            tags = state.tags,
            primaryCurrency = state.primaryCurrency,
            activePeriodLabel = state.activePeriodLabel,
            editingBudget = editingBudget,
            onDismiss = { showBudgetEditor = false },
            onSaveBudget = vm::saveWalletBudget,
            onDeleteBudget = vm::deleteWalletBudget,
        )
    }

    if (showPrivacySettings) {
        PrivacySettingsSheet(
            state = state,
            onDismiss = { showPrivacySettings = false },
            onTogglePrivacyMode = vm::togglePrivacyMode,
            onToggleScreenshotProtection = vm::setScreenshotProtection,
            onToggleBiometricLock = vm::setBiometricLockEnabled,
            onSetMonthStartDay = vm::setMonthStartDay,
            onExportBackup = vm::exportEncryptedBackup,
            onRestoreBackup = vm::restoreEncryptedBackup,
            onOpenBankSync = {
                showPrivacySettings = false
                showBankSync = true
            },
            onOpenWalletMigration = {
                showPrivacySettings = false
                showWalletMigration = true
            },
            onOpenCategoryManager = {
                showPrivacySettings = false
                showCategoryManager = true
            },
            onOpenTagManager = {
                showPrivacySettings = false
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
                    if (!summary.startsWith("Import failed", ignoreCase = true)) {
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
            onConnectBank = {
                vm.dismissOnboarding()
                showBankSync = true
            },
            onMigrateFromWallet = {
                vm.dismissOnboarding()
                showWalletMigration = true
            },
            onStartManually = {
                vm.dismissOnboarding()
                showAddAccount = true
            },
            onRestoreBackup = vm::restoreEncryptedBackup,
            onSkip = vm::dismissOnboarding,
        )
    }
}
