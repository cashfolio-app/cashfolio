package de.girocrab.wallet.sync

import de.girocrab.wallet.core.Challenge
import de.girocrab.wallet.core.CoreException
import de.girocrab.wallet.core.Psd2Bank
import de.girocrab.wallet.core.SyncSummary

/**
 * Interactive state machine for running a [de.girocrab.wallet.core.SyncSession] in GiroWallet.
 */
sealed interface BankSyncState {

    data object Idle : BankSyncState

    data class PinRequired(
        val connectionId: Long,
        val bankName: String,
        val promptMessage: String? = null,
    ) : BankSyncState

    data class Running(
        val connectionId: Long,
        val bankName: String,
        val statusMessage: String,
    ) : BankSyncState

    data class ChallengeRequired(
        val connectionId: Long,
        val bankName: String,
        val challenge: Challenge,
        val isFetching: Boolean,
        val isPolling: Boolean = false,
        val statusMessage: String? = null,
    ) : BankSyncState

    data class Completed(
        val connectionId: Long,
        val bankName: String,
        val summary: SyncSummary,
        val syncedConnections: Int = 1,
    ) : BankSyncState

    data class Failed(
        val connectionId: Long?,
        val bankName: String,
        val errorMessage: String,
    ) : BankSyncState
}

/**
 * UI state for Enable Banking (PSD2) bank discovery and OAuth enrollment.
 */
data class Psd2UiState(
    val country: String = "DE",
    val isLoadingBanks: Boolean = false,
    val banks: List<Psd2Bank> = emptyList(),
    val error: String? = null,
    val savedAppId: String = "",
    val hasPrivateKey: Boolean = false,
    val savedRedirectUrl: String = "",
    val isEnrolling: Boolean = false,
    val enrollmentBankName: String? = null,
    val enrollmentAuthUrl: String? = null,
    val enrollmentRedirectUrl: String? = null,
)

/**
 * Converts a [SyncSummary] into a concise, human-readable English description.
 */
fun SyncSummary.toReadableSummary(): String {
    val parts = buildList {
        if (accountsUpdated > 0u) {
            val n = accountsUpdated.toInt()
            add("$n ${if (n == 1) "account" else "accounts"} updated")
        }
        if (transactionsImported > 0u) {
            val n = transactionsImported.toInt()
            add("$n new ${if (n == 1) "booking" else "bookings"}")
        }
        if (transactionsCategorized > 0u) {
            add("${transactionsCategorized.toInt()} categorized")
        }
        if (documentsImported > 0u) {
            val n = documentsImported.toInt()
            add("$n ${if (n == 1) "document" else "documents"}")
        }
        if (holdings > 0u) {
            add("${holdings.toInt()} holdings")
        }
        if (newAccounts.isNotEmpty()) {
            add("new accounts: ${newAccounts.joinToString(", ")}")
        }
    }
    return if (parts.isEmpty()) {
        "Up to date — no new bookings"
    } else {
        parts.joinToString(" · ")
    }
}

/**
 * Formats UniFFI [CoreException] and general exceptions into clear user-facing messages.
 */
fun formatCoreError(t: Throwable): String = when (t) {
    is CoreException.Authentication -> t.detail.ifBlank { "Authentication failed. Please check your login and PIN." }
    is CoreException.Bank -> buildString {
        if (t.code.isNotBlank()) append("[${t.code}] ")
        append(t.detail.ifBlank { "Bank rejected the request." })
    }
    is CoreException.Network -> "Network error: ${t.detail.ifBlank { "Could not reach bank server." }}"
    is CoreException.InvalidInput -> t.detail.ifBlank { "Invalid input." }
    is CoreException.MissingSetting -> "Missing configuration: ${t.key}"
    is CoreException.Protocol -> "Protocol error: ${t.detail}"
    is CoreException.BrowserLoginRequired -> t.detail.ifBlank { "Browser login is required for this bank." }
    is CoreException.BankingBlocked -> t.detail.ifBlank { "Banking access is currently disabled for this build." }
    is CoreException.Database -> "Vault error: ${t.detail}"
    is CoreException.NotFound -> "Not found: ${t.what}"
    is CoreException.SessionClosed -> "Bank session was closed."
    else -> t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "Unknown error"
}

/**
 * Heuristic check for whether an error from [de.girocrab.wallet.core.Vault.beginSync] or
 * [de.girocrab.wallet.core.SyncSession.start] indicates that a PIN/password must be entered.
 */
fun isPinRequiredError(t: Throwable): Boolean {
    val text = when (t) {
        is CoreException.InvalidInput -> t.detail
        is CoreException.Authentication -> t.detail
        is CoreException.MissingSetting -> t.key
        else -> t.message ?: ""
    }.lowercase()
    return text.contains("pin") ||
        text.contains("passwort") ||
        text.contains("password") ||
        text.contains("secret") ||
        text.contains("zugangsdaten")
}
