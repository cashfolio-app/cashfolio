package de.girocrab.wallet.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.model.WalletUiState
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
import uniffi.girocrab_core.BankAccessMode
import uniffi.girocrab_core.BankConnection
import uniffi.girocrab_core.ChallengeKind
import uniffi.girocrab_core.ConnectorKind
import uniffi.girocrab_core.FinTsPreset
import uniffi.girocrab_core.Psd2Bank
import uniffi.girocrab_core.fintsPresets
import uniffi.girocrab_core.searchBanks
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(WalletEmerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = WalletEmerald,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bank Sync",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Direct FinTS 3.0 & PSD2 · Encrypted on-device",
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
                    text = "Connected Banks (${state.bankConnections.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { showAddForm = !showAddForm }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showAddForm) "Hide Form" else "Add Bank")
                }
            }

            if (state.bankConnections.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No bank connections yet. Connect a German FinTS 3.0 bank or an EU PSD2 bank via Enable Banking below.",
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
                    text = "Investments & ETFs (${trackedAccounts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    trackedAccounts.forEach { (acc, positions) ->
                        val latestUnix = positions.maxOfOrNull { it.updatedUnix } ?: 0L
                        val updatedLabel = if (latestUnix > 0L) {
                            runCatching {
                                Instant.ofEpochSecond(latestUnix)
                                    .atZone(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
                            }.getOrDefault("")
                        } else {
                            "Not synced yet"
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
                                        Text("Sync", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Add Bank Connection Section (Search-First 2-Step Wizard)
            if (showAddForm) {
                HorizontalDivider()
                AddBankWizard(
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
        Text("Sync All", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BankConnectionCard(
    connection: BankConnection,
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
                }

                IconButton(
                    onClick = onSync,
                    enabled = !isSyncBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Sync ${connection.displayName}",
                        tint = if (isSyncBusy) MaterialTheme.colorScheme.outline else WalletEmerald,
                    )
                }
                IconButton(
                    onClick = onRequestDelete,
                    enabled = !isSyncBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${connection.displayName}",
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
                        text = "Remove this bank connection?",
                        style = MaterialTheme.typography.bodySmall,
                        color = WalletExpenseRed,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onCancelDelete) { Text("Cancel") }
                        TextButton(
                            onClick = onConfirmDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = WalletExpenseRed),
                        ) {
                            Text("Remove", fontWeight = FontWeight.Bold)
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
    val context = LocalContext.current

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
                            text = "PIN Required · ${syncState.bankName}",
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
                        label = { Text("Online Banking PIN / Password") },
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
                            text = "Save PIN inside encrypted vault",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = onDismissResult, modifier = Modifier.weight(1f)) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = { onSubmitPin(syncState.connectionId, pin, savePin) },
                            enabled = pin.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Continue")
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
                        Text("Cancel")
                    }
                }
            }
        }

        is BankSyncState.ChallengeRequired -> {
            val challenge = syncState.challenge
            var tanInput by remember(challenge.title, challenge.message) { mutableStateOf("") }
            val imageBitmap = remember(challenge.image) {
                challenge.image?.let { bytes ->
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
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
                                text = challenge.title.ifBlank { "Bank Approval Required" },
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
                                contentDescription = "photoTAN / chipTAN graphic",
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
                                            "Approve in your banking app — checking automatically…"
                                        } else {
                                            "Bank is processing your request…"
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
                                    Text("Cancel")
                                }
                                if (syncState.isFetching) {
                                    OutlinedButton(onClick = onSkipChallenge, modifier = Modifier.weight(1f)) {
                                        Text("Skip")
                                    }
                                }
                                Button(
                                    onClick = onConfirmDecoupled,
                                    enabled = !syncState.isPolling,
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text("Check Now")
                                }
                            }
                        }

                        ChallengeKind.CODE, ChallengeKind.IMAGE_CODE -> {
                            OutlinedTextField(
                                value = tanInput,
                                onValueChange = { tanInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Enter TAN / Code") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onCancelSync, modifier = Modifier.weight(1f)) {
                                    Text("Cancel")
                                }
                                if (syncState.isFetching) {
                                    OutlinedButton(onClick = onSkipChallenge, modifier = Modifier.weight(1f)) {
                                        Text("Skip")
                                    }
                                }
                                Button(
                                    onClick = { onSubmitTan(tanInput) },
                                    enabled = tanInput.isNotBlank(),
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text("Submit TAN")
                                }
                            }
                        }

                        ChallengeKind.REDIRECT -> {
                            challenge.redirectUrl?.let { url ->
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Open Bank Authorization")
                                }
                            }
                            OutlinedTextField(
                                value = tanInput,
                                onValueChange = { tanInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Paste Redirect URL or Code") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onCancelSync, modifier = Modifier.weight(1f)) {
                                    Text("Cancel")
                                }
                                Button(
                                    onClick = { onSubmitTan(tanInput) },
                                    enabled = tanInput.isNotBlank(),
                                    modifier = Modifier.weight(1.3f),
                                ) {
                                    Text("Continue")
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
                            text = "Sync Complete · ${syncState.bankName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissResult) { Text("Done") }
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
                            text = "Sync Failed · ${syncState.bankName}",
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
                            Text("Dismiss")
                        }
                        syncState.connectionId?.let { connId ->
                            Button(
                                onClick = { onRetry(connId) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Retry")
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
    val context = LocalContext.current
    val presets = remember { runCatching { fintsPresets() }.getOrDefault(emptyList()) }
    val countries = listOf("DE", "AT", "CH", "FR", "NL", "EU")

    var selectedCountry by remember(psd2State.country) {
        mutableStateOf(if (psd2State.country in countries) psd2State.country else "DE")
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedBank by remember { mutableStateOf<UnifiedBankOption?>(null) }
    var isCustomManual by remember { mutableStateOf(false) }
    var activeProtocol by remember { mutableStateOf(PreferredSyncProtocol.FINTS) }

    // Automatically open browser when a new OAuth URL arrives
    LaunchedEffect(psd2State.enrollmentAuthUrl) {
        val url = psd2State.enrollmentAuthUrl ?: return@LaunchedEffect
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
                    text = "Connect a New Bank",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Search your bank — we'll automatically choose the best protocol",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search bank name or BLZ (e.g. ING, DKB, N26, Sparkasse…)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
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
                        text = "Loading $selectedCountry Open Banking directory…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val results = remember(searchQuery, presets, psd2State.banks, selectedCountry) {
                val qTrim = searchQuery.trim()
                val dirHits = if (qTrim.length >= 2) {
                    runCatching { searchBanks(qTrim, psd2State.banks, 30u) }.getOrDefault(emptyList())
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
                                text = "No banks matched \"$searchQuery\". You can enter a custom FinTS server below.",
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
                                text = "Enter custom FinTS server manually",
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
                        contentDescription = "Change bank",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bank?.displayName ?: "Custom FinTS Server",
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
                                text = "Switch to PSD2",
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
                                text = "Switch to FinTS",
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
                            text = if (bankCode.isNotBlank()) "BLZ $bankCode" else "FinTS 3.0 Server",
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
                        Text("Edit server details", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Bank Display Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            OutlinedTextField(
                value = bankCode,
                onValueChange = { bankCode = it.filter { ch -> ch.isDigit() }.take(8) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("BLZ / Bank Code (8 digits)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            OutlinedTextField(
                value = fintsUrl,
                onValueChange = { fintsUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("FinTS Server URL (optional if known BLZ)") },
                placeholder = { Text("https://...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            if (!isCustomManual) {
                TextButton(
                    onClick = { showServerDetails = false },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Hide server details")
                }
            }
        }

        // Minimal credentials inputs
        OutlinedTextField(
            value = loginName,
            onValueChange = { loginName = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Login / Benutzername") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("PIN (optional — saved encrypted in vault)") },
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
                                text = "Advanced: FinTS Product ID",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    builtinProductIdAvailable -> "Built-in registration active"
                                    hasOwnProductId -> "Custom Product ID saved"
                                    else -> "Required for local builds"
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
                            text = "This build includes a registered FinTS Product ID automatically. No manual configuration needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Register free at hbci-zka.de and enter your FinTS Product Registration ID below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = productIdInput,
                            onValueChange = { productIdInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("FinTS Product Registration ID") },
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
                            Text("Save FinTS Product ID")
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onConnect(bankName.trim(), bankCode.trim(), fintsUrl.trim(), loginName.trim(), pin.takeIf { it.isNotBlank() })
            },
            enabled = bankName.isNotBlank() && loginName.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
        ) {
            Text("Connect & Sync", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActivePsd2EnrollmentCard(
    psd2State: Psd2UiState,
    onCompleteEnrollment: (callbackUrl: String) -> Unit,
    onCancelEnrollment: () -> Unit,
) {
    val context = LocalContext.current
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
                text = "Authorize ${psd2State.enrollmentBankName ?: "PSD2 Bank"}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Complete the bank login in your browser or banking app, then paste the redirected callback URL below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    psd2State.enrollmentAuthUrl?.let { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Bank Website / App")
            }
            OutlinedTextField(
                value = callbackInput,
                onValueChange = { callbackInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Paste Redirect Callback URL") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onCancelEnrollment, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onCompleteEnrollment(callbackInput)
                        callbackInput = ""
                    },
                    enabled = callbackInput.isNotBlank() && !psd2State.isEnrolling,
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text("Complete")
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
    val context = LocalContext.current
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

    val pemFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        keyFileError = null
        val fileName = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment ?: "key.pem"

        val content = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytes(256 * 1024)
                bytes.toString(Charsets.UTF_8)
            }
        }.getOrNull()

        if (content.isNullOrBlank() || !content.contains("-----BEGIN") || !content.contains("PRIVATE KEY-----")) {
            keyFileError = "Not a valid PEM private key file. Select the .pem file downloaded from enablebanking.com."
            return@rememberLauncherForActivityResult
        }

        privateKeyPem = content.trim()
        pickedFileName = fileName
        if (appId.isBlank()) {
            val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
            uuidRegex.find(fileName)?.value?.lowercase()?.let { extracted ->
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
                    Text("Opening Bank Authorization…", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Connect via Bank Website / App", fontWeight = FontWeight.Bold)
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
                            "Enable Banking credentials configured"
                        } else {
                            "Enable Banking Setup Required"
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
                        text = "Upload your free Enable Banking private key (.pem) and App ID to connect PSD2 banks directly from your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { pemFilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                pickedFileName != null -> "Key file: $pickedFileName"
                                psd2State.hasPrivateKey -> "Replace Private Key (.pem file)"
                                else -> "Select Private Key (.pem file)"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (pickedFileName != null) {
                        Text(
                            text = "Private key loaded from $pickedFileName",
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
                        label = { Text("Enable Banking Application ID (auto-filled from .pem)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = redirectUrl,
                        onValueChange = { redirectUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Redirect URL (must match Enable Banking app)") },
                        placeholder = { Text("https://localhost/girocrab/callback") },
                        supportingText = {
                            Text("Enable Banking requires https://. After bank login, copy-paste the full callback URL from your browser.")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = redirectUrl == "https://localhost/girocrab/callback",
                                onClick = { redirectUrl = "https://localhost/girocrab/callback" },
                                label = { Text("https://localhost/girocrab/callback (Default)") },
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
                        Text("Save Credentials to Vault")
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
    else -> kind.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

private val syncDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, HH:mm")

private fun formatLastSync(unixSeconds: Long?): String {
    if (unixSeconds == null || unixSeconds <= 0L) return "Never synced"
    return runCatching {
        val dt = Instant.ofEpochSecond(unixSeconds).atZone(ZoneId.systemDefault())
        "Last synced ${syncDateFormatter.format(dt)}"
    }.getOrDefault("Last synced")
}
