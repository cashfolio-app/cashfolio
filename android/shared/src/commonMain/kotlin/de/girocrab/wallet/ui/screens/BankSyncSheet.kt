package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.BankAccessMode
import de.girocrab.wallet.core.BankConnection
import de.girocrab.wallet.core.ChallengeKind
import de.girocrab.wallet.core.ConnectorKind
import de.girocrab.wallet.core.FinTsPreset
import de.girocrab.wallet.core.Psd2Bank
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.LocalWalletCore
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.decodeImage
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.localDateTime
import de.girocrab.wallet.platform.rememberBankPageOpener
import de.girocrab.wallet.platform.rememberFilePicker
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.sync.AutoSyncStatus
import de.girocrab.wallet.sync.BankDiscoveryResolver
import de.girocrab.wallet.sync.BankSyncState
import de.girocrab.wallet.sync.PreferredSyncProtocol
import de.girocrab.wallet.sync.Psd2UiState
import de.girocrab.wallet.sync.UnifiedBankOption
import de.girocrab.wallet.sync.toReadableSummary
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankSyncSheet(
    state: WalletUiState,
    onDismiss: () -> Unit,
    onStartSync: (connectionId: Long, pin: String?, savePin: Boolean) -> Unit,
    onStartSyncAll: () -> Unit,
    onRefreshPortfolio: (accountId: Long?) -> Unit = {},
    onSubmitTan: (String) -> Unit,
    onConfirmDecoupled: () -> Unit,
    onSkipChallenge: () -> Unit,
    onCancelSync: () -> Unit,
    onDismissSyncResult: () -> Unit,
    onDeleteConnection: (Long) -> Unit,
    onAddFinTsConnection: (displayName: String, bankCode: String, fintsUrl: String, loginName: String, pin: String?) -> Unit,
    onSaveFintsProductId: (String) -> Unit,
    onSaveEnableBankingCredentials: (appId: String, privateKeyPem: String, redirectUrl: String) -> Unit,
    onListPsd2Banks: (country: String) -> Unit,
    onStartPsd2Enrollment: (aspsp: String, country: String, displayName: String, appId: String?, privateKeyPem: String?) -> Unit,
    onCompletePsd2Enrollment: (callbackUrl: String) -> Unit,
    onCancelPsd2Enrollment: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddForm by remember { mutableStateOf(state.bankConnections.isEmpty()) }
    var confirmDeleteId by remember { mutableStateOf<Long?>(null) }
    var bankChosen by remember { mutableStateOf(false) }
    // The form is a step of its own unless it is all there is to see
    val canCloseForm = showAddForm && state.bankConnections.isNotEmpty()

    val syncActive = state.bankSyncState is BankSyncState.Running ||
        state.bankSyncState is BankSyncState.ChallengeRequired

    ModalBottomSheet(
        onDismissRequest = {
            if (!syncActive) {
                onDismissSyncResult()
            }
            // Always dismiss the sheet so M3 never leaves an invisible Hidden sheet
            // swallowing touches; an active sync continues safely in the background.
            onDismiss()
        },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !bankChosen && !canCloseForm),
    ) {
        SystemBackHandler(enabled = canCloseForm) { showAddForm = false }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Banks and investments", "Banken und Depots"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Syncs up to three times a day", "Bis zu dreimal am Tag von allein"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if ((state.bankConnections.isNotEmpty() || state.trackedPositions.isNotEmpty()) && !syncActive) {
                    FilledSyncAllButton(onClick = onStartSyncAll)
                }
            }

            // Interactive Sync Progress / PIN / TAN / Result Card
            if (state.bankSyncState !is BankSyncState.Idle) {
                ActiveSyncCard(
                    syncState = state.bankSyncState,
                    onSubmitPin = { connId, pin, savePin -> onStartSync(connId, pin, savePin) },
                    onSubmitTan = onSubmitTan,
                    onConfirmDecoupled = onConfirmDecoupled,
                    onSkipChallenge = onSkipChallenge,
                    onCancelSync = onCancelSync,
                    onDismissResult = onDismissSyncResult,
                    onRetry = { connId -> onStartSync(connId, null, false) },
                )
            }

            HorizontalDivider()

            // Connected Banks List
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Your banks", "Deine Banken"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { showAddForm = !showAddForm }) {
                    if (!showAddForm) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(if (showAddForm) tr("Cancel", "Abbrechen") else tr("Add bank", "Bank hinzufügen"))
                }
            }

            if (state.bankConnections.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = tr("None yet. Search for your bank below.", "Noch keine. Such unten nach deiner Bank."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.bankConnections.forEach { conn ->
                        BankConnectionCard(
                            connection = conn,
                            status = state.autoSyncStatus[conn.id],
                            isSyncBusy = syncActive,
                            confirmingDelete = confirmDeleteId == conn.id,
                            onSync = { onStartSync(conn.id, null, false) },
                            onRequestDelete = { confirmDeleteId = conn.id },
                            onConfirmDelete = {
                                confirmDeleteId = null
                                onDeleteConnection(conn.id)
                            },
                            onCancelDelete = { confirmDeleteId = null },
                        )
                    }
                }
            }

            // Tracked Investment / ETF accounts (live price sync)
            val trackedAccounts = remember(state.accounts, state.trackedPositions) {
                val posByAcc = state.trackedPositions.groupBy { it.accountId }
                state.accounts.mapNotNull { acc ->
                    val list = posByAcc[acc.id]
                    if (!list.isNullOrEmpty()) acc to list else null
                }
            }
            if (trackedAccounts.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = tr("Investments", "Geldanlagen"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    trackedAccounts.forEach { (acc, positions) ->
                        val latestUnix = positions.maxOfOrNull { it.updatedUnix } ?: 0L
                        val updatedLabel = if (latestUnix > 0L) {
                            runCatching {
                                localDateTime(latestUnix).format(DatePattern("d MMM, HH:mm"))
                            }.getOrDefault("")
                        } else {
                            tr("Not synced yet", "Noch nicht abgerufen")
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = acc.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${positions.size} ETF${if (positions.size == 1) "" else "s"} · $updatedLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = { onRefreshPortfolio(acc.id) },
                                    enabled = !state.isRefreshingPrices,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    if (state.isRefreshingPrices) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("Sync", "Abrufen"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Add Bank Connection Section (Search-First 2-Step Wizard)
            if (showAddForm) {
                Column(
                    modifier = if (state.bankConnections.isEmpty()) Modifier else Modifier.showWhenOpened(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    HorizontalDivider()
                    AddBankWizard(
                        onBankChosen = { bankChosen = it },
                        builtinProductIdAvailable = state.fintsBuiltinProductIdAvailable,
                        hasOwnProductId = state.hasOwnFintsProductId,
                        psd2State = state.psd2State,
                        onSaveProductId = onSaveFintsProductId,
                        onAddFinTs = { name, blz, url, login, pin ->
                            onAddFinTsConnection(name, blz, url, login, pin)
                            showAddForm = false
                        },
                        onSaveEnableBankingCredentials = onSaveEnableBankingCredentials,
                        onListPsd2Banks = onListPsd2Banks,
                        onStartPsd2Enrollment = onStartPsd2Enrollment,
                        onCompletePsd2Enrollment = { cb ->
                            onCompletePsd2Enrollment(cb)
                            showAddForm = false
                        },
                        onCancelPsd2Enrollment = onCancelPsd2Enrollment,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun FilledSyncAllButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
    ) {
        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(tr("Sync all", "Alle abrufen"), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BankConnectionCard(
    connection: BankConnection,
    status: AutoSyncStatus?,
    isSyncBusy: Boolean,
    confirmingDelete: Boolean,
    onSync: () -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(WalletEmerald.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = WalletEmerald,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = connection.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                        add(connectorLabel(connection.connector))
                        if (connection.bankCode.isNotBlank()) add("BLZ ${connection.bankCode}")
                        if (connection.loginName.isNotBlank()) add(connection.loginName)
                    }.joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatLastSync(connection.lastSyncUnix),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val hint = when (status) {
                        AutoSyncStatus.NEEDS_USER -> tr("Sync once, then it runs by itself", "Einmal abrufen, dann läuft es von allein")
                        AutoSyncStatus.MANUAL_ONLY -> tr("Needs you every time", "Braucht dich jedes Mal")
                        else -> null
                    }
                    if (hint != null) {
                        Text(hint, style = MaterialTheme.typography.labelSmall, color = WalletAmber, fontWeight = FontWeight.Medium)
                    }
                }

                IconButton(
                    onClick = onSync,
                    enabled = !isSyncBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = tr("Sync ${connection.displayName}", "${connection.displayName} abrufen"),
                        tint = if (isSyncBusy) MaterialTheme.colorScheme.outline else WalletEmerald,
                    )
                }
                IconButton(
                    onClick = onRequestDelete,
                    enabled = !isSyncBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = tr("Delete ${connection.displayName}", "${connection.displayName} löschen"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (confirmingDelete) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("Remove this bank connection?", "Diese Bankverbindung entfernen?"),
                        style = MaterialTheme.typography.bodySmall,
                        color = WalletExpenseRed,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onCancelDelete) { Text(tr("Cancel", "Abbrechen")) }
                        TextButton(
                            onClick = onConfirmDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = WalletExpenseRed),
                        ) {
                            Text(tr("Remove", "Entfernen"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveSyncCard(
    syncState: BankSyncState,
    onSubmitPin: (connectionId: Long, pin: String, savePin: Boolean) -> Unit,
    onSubmitTan: (String) -> Unit,
    onConfirmDecoupled: () -> Unit,
    onSkipChallenge: () -> Unit,
    onCancelSync: () -> Unit,
    onDismissResult: () -> Unit,
    onRetry: (Long) -> Unit,
) {
    val openBankPage = rememberBankPageOpener()

    when (syncState) {
        BankSyncState.Idle -> Unit

        is BankSyncState.PinRequired -> {
            var pin by remember(syncState.connectionId) { mutableStateOf("") }
            var savePin by remember(syncState.connectionId) { mutableStateOf(true) }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = WalletEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("PIN needed · ${syncState.bankName}", "PIN nötig · ${syncState.bankName}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    syncState.promptMessage?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("PIN or password of your online banking", "PIN oder Passwort fürs Online-Banking")) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { savePin = !savePin },
                    ) {
                        Checkbox(checked = savePin, onCheckedChange = { savePin = it })
                        Text(
                            text = tr("Remember the PIN (encrypted on this phone)", "PIN merken (verschlüsselt auf diesem Handy)"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = onDismissResult, modifier = Modifier.weight(1f)) {
                            Text(tr("Cancel", "Abbrechen"))
                        }
                        Button(
                            onClick = { onSubmitPin(syncState.connectionId, pin, savePin) },
                            enabled = pin.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(tr("Continue", "Weiter"))
                        }
                    }
                }
            }
        }

        is BankSyncState.Running -> {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = WalletEmerald,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = syncState.bankName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = syncState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onCancelSync) {
                        Text(tr("Cancel", "Abbrechen"))
                    }
                }
            }
        }

        is BankSyncState.ChallengeRequired -> {
            val challenge = syncState.challenge
            var tanInput by remember(challenge.title, challenge.message) { mutableStateOf("") }
            val imageBitmap = remember(challenge.image) {
                challenge.image?.let { bytes ->
                    runCatching { decodeImage(bytes) }.getOrNull()
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WalletAmber.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = WalletAmber)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = challenge.title.ifBlank { tr("Your bank asks for approval", "Deine Bank braucht eine Freigabe") },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            val subtitle = buildList {
                                add(syncState.bankName)
                                if (challenge.methodName.isNotBlank()) add(challenge.methodName)
                            }.joinToString(" · ")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (challenge.message.isNotBlank()) {
                        Text(
                            text = challenge.message,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    if (imageBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = tr("photoTAN / chipTAN graphic", "photoTAN- oder chipTAN-Grafik"),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 220.dp),
                            )
                        }
                    }

                    when (challenge.kind) {
                        ChallengeKind.DECOUPLED_PUSH, ChallengeKind.PROGRESS -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = WalletEmerald,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = syncState.statusMessage
                                        ?: if (challenge.kind == ChallengeKind.DECOUPLED_PUSH) {
                                            tr("Approve it in your banking app. CashFolio notices by itself.", "Gib den Auftrag in deiner Banking-App frei. CashFolio merkt das von selbst.")
                                        } else {
                                            tr("Your bank is working on it…", "Deine Bank arbeitet daran …")
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onCancelSync, modifier = Modifier.weight(1f)) {
                                    Text(tr("Cancel", "Abbrechen"))
                                }
                                if (syncState.isFetching) {
                                    OutlinedButton(onClick = onSkipChallenge, modifier = Modifier.weight(1f)) {
                                        Text(tr("Skip", "Überspringen"))
                                    }
                                }
                                Button(
                                    onClick = onConfirmDecoupled,
                                    enabled = !syncState.isPolling,
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text(tr("Check now", "Jetzt prüfen"))
                                }
                            }
                        }

                        ChallengeKind.CODE, ChallengeKind.IMAGE_CODE -> {
                            OutlinedTextField(
                                value = tanInput,
                                onValueChange = { tanInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(tr("TAN or code", "TAN oder Code")) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onCancelSync, modifier = Modifier.weight(1f)) {
                                    Text(tr("Cancel", "Abbrechen"))
                                }
                                if (syncState.isFetching) {
                                    OutlinedButton(onClick = onSkipChallenge, modifier = Modifier.weight(1f)) {
                                        Text(tr("Skip", "Überspringen"))
                                    }
                                }
                                Button(
                                    onClick = { onSubmitTan(tanInput) },
                                    enabled = tanInput.isNotBlank(),
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text(tr("Send", "Senden"))
                                }
                            }
                        }

                        ChallengeKind.REDIRECT -> {
                            challenge.redirectUrl?.let { url ->
                                Button(
                                    onClick = {
                                        runCatching {
                                            openBankPage(url)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("Open the bank's page", "Seite der Bank öffnen"))
                                }
                            }
                            OutlinedTextField(
                                value = tanInput,
                                onValueChange = { tanInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(tr("Paste the address or code", "Adresse oder Code einfügen")) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onCancelSync, modifier = Modifier.weight(1f)) {
                                    Text(tr("Cancel", "Abbrechen"))
                                }
                                Button(
                                    onClick = { onSubmitTan(tanInput) },
                                    enabled = tanInput.isNotBlank(),
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text(tr("Continue", "Weiter"))
                                }
                            }
                        }
                    }
                }
            }
        }

        is BankSyncState.Completed -> {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WalletIncomeGreen.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = WalletIncomeGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("Up to date · ${syncState.bankName}", "Aktuell · ${syncState.bankName}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissResult) { Text(tr("Done", "Fertig")) }
                    }
                    Text(
                        text = syncState.summary.toReadableSummary(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (syncState.summary.warnings.isNotEmpty()) {
                        syncState.summary.warnings.forEach { warning ->
                            Text(
                                text = "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        is BankSyncState.Failed -> {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WalletExpenseRed.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WalletExpenseRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("Sync failed · ${syncState.bankName}", "Abruf fehlgeschlagen · ${syncState.bankName}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = syncState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = onDismissResult, modifier = Modifier.weight(1f)) {
                            Text(tr("Dismiss", "Schließen"))
                        }
                        syncState.connectionId?.let { connId ->
                            Button(
                                onClick = { onRetry(connId) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(tr("Retry", "Erneut versuchen"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddBankWizard(
    onBankChosen: (Boolean) -> Unit,
    builtinProductIdAvailable: Boolean,
    hasOwnProductId: Boolean,
    psd2State: Psd2UiState,
    onSaveProductId: (String) -> Unit,
    onAddFinTs: (displayName: String, bankCode: String, fintsUrl: String, loginName: String, pin: String?) -> Unit,
    onSaveEnableBankingCredentials: (appId: String, privateKeyPem: String, redirectUrl: String) -> Unit,
    onListPsd2Banks: (country: String) -> Unit,
    onStartPsd2Enrollment: (aspsp: String, country: String, displayName: String, appId: String?, privateKeyPem: String?) -> Unit,
    onCompletePsd2Enrollment: (callbackUrl: String) -> Unit,
    onCancelPsd2Enrollment: () -> Unit,
) {
    val openBankPage = rememberBankPageOpener()
    val core = LocalWalletCore.current
    val presets = remember(core) { runCatching { core!!.fintsPresets() }.getOrDefault(emptyList()) }
    val countries = listOf("DE", "AT", "CH", "FR", "NL", "EU")

    var selectedCountry by remember(psd2State.country) {
        mutableStateOf(if (psd2State.country in countries) psd2State.country else "DE")
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedBank by remember { mutableStateOf<UnifiedBankOption?>(null) }
    var isCustomManual by remember { mutableStateOf(false) }
    var activeProtocol by remember { mutableStateOf(PreferredSyncProtocol.FINTS) }

    val chosen = selectedBank != null || isCustomManual
    DisposableEffect(chosen) {
        onBankChosen(chosen)
        onDispose { onBankChosen(false) }
    }
    SystemBackHandler(enabled = chosen) {
        selectedBank = null
        isCustomManual = false
    }

    // Automatically open browser when a new OAuth URL arrives
    LaunchedEffect(psd2State.enrollmentAuthUrl) {
        val url = psd2State.enrollmentAuthUrl ?: return@LaunchedEffect
        runCatching {
            openBankPage(url)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // If an OAuth enrollment is active, always surface the callback completion card
        if (psd2State.enrollmentAuthUrl != null) {
            ActivePsd2EnrollmentCard(
                psd2State = psd2State,
                onCompleteEnrollment = onCompletePsd2Enrollment,
                onCancelEnrollment = onCancelPsd2Enrollment,
            )
        }

        if (selectedBank == null && !isCustomManual) {
            // STEP 1 — Search Your Bank
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("Add a bank", "Bank hinzufügen"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = tr("CashFolio finds the right way to connect.", "CashFolio findet den passenden Zugang."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("Bank name or BLZ", "Name der Bank oder BLZ")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("Clear search", "Suche leeren"))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )

            // Compact country chip row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(countries) { code ->
                    FilterChip(
                        selected = selectedCountry == code,
                        onClick = {
                            selectedCountry = code
                            if (psd2State.hasPrivateKey && code != "EU") {
                                onListPsd2Banks(code)
                            }
                        },
                        label = { Text(code, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }

            if (psd2State.isLoadingBanks) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = WalletTransferBlue,
                    )
                    Text(
                        text = tr("Loading banks…", "Banken werden geladen …"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val results = remember(searchQuery, presets, psd2State.banks, selectedCountry) {
                val qTrim = searchQuery.trim()
                val dirHits = if (qTrim.length >= 2) {
                    runCatching { core!!.searchBanks(qTrim, psd2State.banks, 30u) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val presetBlzs = presets.map { it.blz.trim() }.toSet()
                val dirFints = dirHits
                    .filter { it.mode == BankAccessMode.FIN_TS && it.url.isNotBlank() && it.blz.trim() !in presetBlzs }
                    .distinctBy { it.blz.trim() }
                    .map { hit ->
                        FinTsPreset(
                            id = hit.id,
                            name = hit.name,
                            blz = hit.blz,
                            url = hit.url,
                            note = "",
                        )
                    }
                val existingPsd2Keys = psd2State.banks.map { "${it.country.uppercase()}:${it.aspsp.lowercase()}" }.toSet()
                val dirPsd2 = dirHits
                    .filter { hit ->
                        hit.mode == BankAccessMode.PSD2 &&
                            (selectedCountry == "EU" || hit.country.equals(selectedCountry, ignoreCase = true)) &&
                            "${hit.country.uppercase()}:${hit.aspsp.lowercase()}" !in existingPsd2Keys
                    }
                    .map { hit ->
                        Psd2Bank(
                            name = hit.name,
                            country = hit.country,
                            aspsp = hit.aspsp,
                            connector = hit.connector,
                            live = false,
                            tested = hit.tested,
                        )
                    }
                BankDiscoveryResolver.mergeAndSearchBanks(
                    query = searchQuery,
                    fintsPresets = presets + dirFints,
                    psd2Banks = psd2State.banks + dirPsd2,
                    country = selectedCountry,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (results.isEmpty()) {
                    item(key = "empty_results") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = tr("No bank found for \"$searchQuery\". You can enter its server below.", "Keine Bank zu „$searchQuery“ gefunden. Du kannst den Server unten selbst eintragen."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = results,
                        key = { "${it.preferredProtocol.name}|${it.displayName}|${it.fintsBankCode.orEmpty()}|${it.psd2AspspName.orEmpty()}|${it.psd2Country}" },
                    ) { option ->
                        Surface(
                            onClick = {
                                selectedBank = option
                                isCustomManual = false
                                activeProtocol = option.preferredProtocol
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                ProtocolBadge(protocol = option.preferredProtocol)
                            }
                        }
                    }
                }

                item(key = "manual_fints_row") {
                    Surface(
                        onClick = {
                            selectedBank = null
                            isCustomManual = true
                            activeProtocol = PreferredSyncProtocol.FINTS
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = tr("Enter a FinTS server myself", "FinTS-Server selbst eintragen"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        } else {
            // STEP 2 — Auto-Selected Connection Setup
            val bank = selectedBank
            val canSwitchToPsd2 = activeProtocol == PreferredSyncProtocol.FINTS &&
                bank != null &&
                (bank.alsoSupportsPsd2 || bank.psd2AspspName != null)
            val canSwitchToFints = activeProtocol == PreferredSyncProtocol.PSD2 &&
                bank != null &&
                (bank.fintsBankCode != null || bank.fintsUrl != null || bank.preferredProtocol == PreferredSyncProtocol.FINTS)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        selectedBank = null
                        isCustomManual = false
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("Change bank", "Bank wechseln"),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bank?.displayName ?: tr("Own FinTS server", "Eigener FinTS-Server"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProtocolBadge(protocol = activeProtocol)
                        if (canSwitchToPsd2) {
                            Text(
                                text = tr("Switch to PSD2", "Zu PSD2 wechseln"),
                                style = MaterialTheme.typography.labelSmall,
                                color = WalletTransferBlue,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { activeProtocol = PreferredSyncProtocol.PSD2 }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        } else if (canSwitchToFints) {
                            Text(
                                text = tr("Switch to FinTS", "Zu FinTS wechseln"),
                                style = MaterialTheme.typography.labelSmall,
                                color = WalletEmerald,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { activeProtocol = PreferredSyncProtocol.FINTS }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (activeProtocol == PreferredSyncProtocol.FINTS) {
                FinTsStep2Form(
                    selectedBank = bank,
                    isCustomManual = isCustomManual,
                    builtinProductIdAvailable = builtinProductIdAvailable,
                    hasOwnProductId = hasOwnProductId,
                    onSaveProductId = onSaveProductId,
                    onConnect = { name, blz, url, login, pin ->
                        onAddFinTs(name, blz, url, login, pin)
                    },
                )
            } else {
                Psd2Step2Form(
                    selectedBank = bank,
                    fallbackCountry = if (selectedCountry == "EU") "DE" else selectedCountry,
                    psd2State = psd2State,
                    onSaveCredentials = onSaveEnableBankingCredentials,
                    onStartEnrollment = onStartPsd2Enrollment,
                )
            }
        }
    }
}

@Composable
private fun ProtocolBadge(protocol: PreferredSyncProtocol) {
    val isFints = protocol == PreferredSyncProtocol.FINTS
    val accent = if (isFints) WalletEmerald else WalletTransferBlue
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
    ) {
        Text(
            text = if (isFints) "FinTS 3.0" else "PSD2",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun FinTsStep2Form(
    selectedBank: UnifiedBankOption?,
    isCustomManual: Boolean,
    builtinProductIdAvailable: Boolean,
    hasOwnProductId: Boolean,
    onSaveProductId: (String) -> Unit,
    onConnect: (displayName: String, bankCode: String, fintsUrl: String, loginName: String, pin: String?) -> Unit,
) {
    var bankName by remember(selectedBank, isCustomManual) {
        mutableStateOf(selectedBank?.displayName.orEmpty())
    }
    var bankCode by remember(selectedBank, isCustomManual) {
        mutableStateOf(selectedBank?.fintsBankCode.orEmpty())
    }
    // Banks with several bank codes (comdirect) come without one: ask for it in plain sight
    val askBankCode = !isCustomManual && selectedBank?.fintsBankCode.isNullOrBlank()
    var fintsUrl by remember(selectedBank, isCustomManual) {
        mutableStateOf(selectedBank?.fintsUrl.orEmpty())
    }
    var loginName by remember(selectedBank, isCustomManual) { mutableStateOf("") }
    var pin by remember(selectedBank, isCustomManual) { mutableStateOf("") }
    var showServerDetails by remember(selectedBank, isCustomManual) {
        mutableStateOf(isCustomManual)
    }
    var productIdInput by remember { mutableStateOf("") }
    var showProductIdSection by remember(builtinProductIdAvailable, hasOwnProductId) {
        mutableStateOf(!builtinProductIdAvailable && !hasOwnProductId)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Pre-filled server summary (collapsed unless editing or custom manual)
        if (!showServerDetails && !isCustomManual) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (bankCode.isNotBlank()) "BLZ $bankCode" else tr("FinTS 3.0 Server", "FinTS-3.0-Server"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (fintsUrl.isNotBlank()) {
                            Text(
                                text = fintsUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TextButton(onClick = { showServerDetails = true }) {
                        Text(tr("Edit server details", "Serverdaten bearbeiten"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            if (!askBankCode) {
                OutlinedTextField(
                    value = bankCode,
                    onValueChange = { bankCode = BankDiscoveryResolver.bankCodeInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("BLZ (8 digits)", "BLZ (8 Ziffern)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }
            OutlinedTextField(
                value = fintsUrl,
                onValueChange = { fintsUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("FinTS server address (optional)", "Adresse des FinTS-Servers (optional)")) },
                placeholder = { Text("https://...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            if (!isCustomManual) {
                TextButton(
                    onClick = { showServerDetails = false },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(tr("Hide server details", "Serverdaten ausblenden"))
                }
            }
        }

        if (askBankCode) {
            OutlinedTextField(
                value = bankCode,
                onValueChange = { bankCode = BankDiscoveryResolver.bankCodeInput(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("BLZ or IBAN", "BLZ oder IBAN")) },
                supportingText = {
                    Text(tr("The BLZ is characters 5 to 12 of your IBAN.", "Die BLZ steht in deiner IBAN an Stelle 5 bis 12."))
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
        }

        // Minimal credentials inputs
        OutlinedTextField(
            value = loginName,
            onValueChange = { loginName = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(tr("Login name", "Anmeldename")) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(tr("PIN (optional, stored encrypted)", "PIN (optional, verschlüsselt)")) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
            ),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )

        // Collapsible Advanced: FinTS Product ID
        val needsProductId = !builtinProductIdAvailable && !hasOwnProductId
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (needsProductId) {
                WalletAmber.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showProductIdSection = !showProductIdSection }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = if (needsProductId) WalletAmber else WalletIncomeGreen,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = tr("Advanced: FinTS Product ID", "Erweitert: FinTS-Produkt-ID"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    builtinProductIdAvailable -> tr("Built-in registration active", "Eingebaute Registrierung aktiv")
                                    hasOwnProductId -> tr("Custom Product ID saved", "Eigene Produkt-ID gespeichert")
                                    else -> tr("Required for local builds", "Für selbst gebaute Versionen nötig")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showProductIdSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (showProductIdSection) {
                    if (builtinProductIdAvailable) {
                        Text(
                            text = tr("This build includes a registered FinTS Product ID automatically. No manual configuration needed.", "Diese Version enthält schon eine registrierte FinTS-Produkt-ID. Du musst nichts einstellen."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = tr("Register free at hbci-zka.de and enter your FinTS Product Registration ID below.", "Registriere dich kostenlos auf hbci-zka.de und trag deine FinTS-Produkt-ID hier ein."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = productIdInput,
                            onValueChange = { productIdInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("FinTS Product Registration ID", "FinTS-Produkt-ID")) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Button(
                            onClick = {
                                onSaveProductId(productIdInput)
                                productIdInput = ""
                                showProductIdSection = false
                            },
                            enabled = productIdInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(tr("Save FinTS Product ID", "Produkt-ID speichern"))
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onConnect(bankName.trim(), bankCode.trim(), fintsUrl.trim(), loginName.trim(), pin.takeIf { it.isNotBlank() })
            },
            enabled = bankName.isNotBlank() && loginName.isNotBlank() &&
                BankDiscoveryResolver.isCompleteBankCode(bankCode),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
        ) {
            Text(tr("Connect", "Verbinden"), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActivePsd2EnrollmentCard(
    psd2State: Psd2UiState,
    onCompleteEnrollment: (callbackUrl: String) -> Unit,
    onCancelEnrollment: () -> Unit,
) {
    val openBankPage = rememberBankPageOpener()
    var callbackInput by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = WalletTransferBlue.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = tr("Authorize ${psd2State.enrollmentBankName ?: "PSD2 Bank"}", "Zugriff auf ${psd2State.enrollmentBankName ?: "deine Bank"} freigeben"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = tr("Log in to your bank. If you do not come back here by yourself, paste the address of the last page below.", "Melde dich bei deiner Bank an. Falls du danach nicht automatisch hierher zurückkommst, füge unten die Adresse der letzten Seite ein."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    psd2State.enrollmentAuthUrl?.let { url ->
                        runCatching {
                            openBankPage(url)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Open the bank's page", "Seite der Bank öffnen"))
            }
            OutlinedTextField(
                value = callbackInput,
                onValueChange = { callbackInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Address of the last page", "Adresse der letzten Seite")) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onCancelEnrollment, modifier = Modifier.weight(1f)) {
                    Text(tr("Cancel", "Abbrechen"))
                }
                Button(
                    onClick = {
                        onCompleteEnrollment(callbackInput)
                        callbackInput = ""
                    },
                    enabled = callbackInput.isNotBlank() && !psd2State.isEnrolling,
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text(tr("Complete", "Abschließen"))
                }
            }
        }
    }
}

@Composable
private fun Psd2Step2Form(
    selectedBank: UnifiedBankOption?,
    fallbackCountry: String,
    psd2State: Psd2UiState,
    onSaveCredentials: (appId: String, privateKeyPem: String, redirectUrl: String) -> Unit,
    onStartEnrollment: (aspsp: String, country: String, displayName: String, appId: String?, privateKeyPem: String?) -> Unit,
) {
    val aspspName = selectedBank?.psd2AspspName ?: selectedBank?.displayName.orEmpty()
    val bankCountry = selectedBank?.psd2Country?.ifBlank { fallbackCountry } ?: fallbackCountry
    val displayName = selectedBank?.displayName ?: aspspName

    var showCredentials by remember(psd2State.hasPrivateKey) {
        mutableStateOf(!psd2State.hasPrivateKey)
    }
    var appId by remember(psd2State.savedAppId) { mutableStateOf(psd2State.savedAppId) }
    var privateKeyPem by remember { mutableStateOf("") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }
    var keyFileError by remember { mutableStateOf<String?>(null) }
    var redirectUrl by remember(psd2State.savedRedirectUrl) { mutableStateOf(psd2State.savedRedirectUrl) }

    val pemFilePicker = rememberFilePicker { picked ->
        keyFileError = null
        val file = picked.getOrNull()
        val content = file?.bytes?.takeIf { it.size <= 256 * 1024 }?.decodeToString()

        if (file == null || content.isNullOrBlank() || !content.contains("-----BEGIN") || !content.contains("PRIVATE KEY-----")) {
            keyFileError = tr("Not a valid PEM private key file. Select the .pem file downloaded from enablebanking.com.", "Das ist kein gültiger Schlüssel. Wähl die .pem-Datei aus, die du bei enablebanking.com heruntergeladen hast.")
            return@rememberFilePicker
        }

        privateKeyPem = content.trim()
        pickedFileName = file.name
        if (appId.isBlank()) {
            val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
            uuidRegex.find(file.name)?.value?.lowercase()?.let { extracted ->
                appId = extracted
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Pre-filled ASPSP summary
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Open Banking (Enable Banking) · $bankCountry",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "ASPSP: $aspspName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (psd2State.hasPrivateKey) {
            // 1-tap connect straight to bank website / app
            Button(
                onClick = {
                    if (!psd2State.isEnrolling && aspspName.isNotBlank()) {
                        onStartEnrollment(
                            aspspName,
                            bankCountry,
                            displayName,
                            appId.takeIf { it.isNotBlank() },
                            privateKeyPem.takeIf { it.isNotBlank() },
                        )
                    }
                },
                enabled = !psd2State.isEnrolling && aspspName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WalletTransferBlue),
            ) {
                if (psd2State.isEnrolling) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Opening your bank…", "Deine Bank wird geöffnet …"), fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Connect", "Verbinden"), fontWeight = FontWeight.Bold)
                }
            }
        }

        // Credentials setup card (expanded by default when not configured, collapsible when already saved)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (psd2State.hasPrivateKey) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            } else {
                WalletTransferBlue.copy(alpha = 0.08f)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showCredentials = !showCredentials }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (psd2State.hasPrivateKey) {
                            tr("Enable Banking credentials configured", "Enable Banking ist eingerichtet")
                        } else {
                            tr("Enable Banking Setup Required", "Enable Banking muss noch eingerichtet werden")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (psd2State.hasPrivateKey) WalletIncomeGreen else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = if (showCredentials) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (showCredentials) {
                    Text(
                        text = tr("Upload your free Enable Banking private key (.pem) and App ID to connect PSD2 banks directly from your device.", "Mit deinem kostenlosen Enable-Banking-Schlüssel (.pem) und der App-ID verbindest du PSD2-Banken direkt von deinem Gerät aus."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { pemFilePicker.launch() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                pickedFileName != null -> tr("Key file: $pickedFileName", "Schlüsseldatei: $pickedFileName")
                                psd2State.hasPrivateKey -> tr("Replace Private Key (.pem file)", "Schlüssel ersetzen (.pem-Datei)")
                                else -> tr("Select Private Key (.pem file)", "Schlüssel auswählen (.pem-Datei)")
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (pickedFileName != null) {
                        Text(
                            text = tr("Private key loaded from $pickedFileName", "Schlüssel aus $pickedFileName geladen"),
                            style = MaterialTheme.typography.labelSmall,
                            color = WalletIncomeGreen,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (keyFileError != null) {
                        Text(
                            text = keyFileError ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = WalletExpenseRed,
                        )
                    }
                    OutlinedTextField(
                        value = appId,
                        onValueChange = { appId = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Enable Banking Application ID (auto-filled from .pem)", "App-ID von Enable Banking (wird aus der .pem-Datei übernommen)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = redirectUrl,
                        onValueChange = { redirectUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Redirect URL (must match Enable Banking app)", "Redirect-URL (wie bei Enable Banking eingetragen)")) },
                        placeholder = { Text("https://localhost/girocrab/callback") },
                        supportingText = {
                            Text(tr("Enable Banking requires https://. After bank login, copy-paste the full callback URL from your browser.", "Enable Banking verlangt https://. Kopiere nach der Anmeldung bei der Bank die ganze Adresse aus dem Browser hierher."))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = redirectUrl == "https://localhost/girocrab/callback",
                                onClick = { redirectUrl = "https://localhost/girocrab/callback" },
                                label = { Text(tr("https://localhost/girocrab/callback (Default)", "https://localhost/girocrab/callback (Standard)")) },
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onSaveCredentials(appId, privateKeyPem, redirectUrl)
                            showCredentials = false
                        },
                        enabled = appId.isNotBlank() || privateKeyPem.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(tr("Save Credentials to Vault", "Zugangsdaten speichern"))
                    }
                }
            }
        }

        psd2State.error?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = WalletExpenseRed,
            )
        }
    }
}

private fun connectorLabel(kind: ConnectorKind): String = when (kind) {
    ConnectorKind.FIN_TS_GENERIC,
    ConnectorKind.VOLKSBANK_KASSEL_GOETTINGEN,
    ConnectorKind.DIREKT1822,
    -> "FinTS 3.0"
    ConnectorKind.ENABLE_BANKING,
    ConnectorKind.AMERICAN_EXPRESS,
    ConnectorKind.AMAZON_VISA,
    -> "PSD2"
    ConnectorKind.COMDIRECT -> "comdirect"
    ConnectorKind.PAY_PAL -> "PayPal"
    ConnectorKind.TRADE_REPUBLIC -> "Trade Republic"
    ConnectorKind.TRADING212 -> "Trading 212"
    ConnectorKind.BUNQ -> "bunq"
    ConnectorKind.SCALABLE_CAPITAL -> "Scalable Capital"
    ConnectorKind.AMAZON_ORDERS -> tr("Amazon orders", "Amazon-Bestellungen")
    else -> kind.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

private val syncDateFormatter = DatePattern("dd MMM, HH:mm")

private fun formatLastSync(unixSeconds: Long?): String {
    if (unixSeconds == null || unixSeconds <= 0L) return tr("Never synced", "Noch nie abgerufen")
    return runCatching {
        val dt = localDateTime(unixSeconds)
        tr("Last synced ${syncDateFormatter.format(dt)}", "Abgerufen: ${syncDateFormatter.format(dt)}")
    }.getOrDefault(tr("Last synced", "Zuletzt abgerufen"))
}
