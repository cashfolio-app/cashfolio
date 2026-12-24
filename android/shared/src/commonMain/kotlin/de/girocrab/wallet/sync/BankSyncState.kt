package de.girocrab.wallet.sync

import de.girocrab.wallet.core.Challenge
import de.girocrab.wallet.core.CoreException
import de.girocrab.wallet.core.Psd2Bank
import de.girocrab.wallet.core.SyncSummary
import de.girocrab.wallet.platform.tr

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
 * Converts a [SyncSummary] into a concise, readable description.
 */
fun SyncSummary.toReadableSummary(): String {
    val parts = buildList {
        if (accountsUpdated > 0u) {
            val n = accountsUpdated.toInt()
            add(tr("$n ${if (n == 1) "account" else "accounts"} updated", "$n ${if (n == 1) "Konto" else "Konten"} aktualisiert"))
        }
        if (transactionsImported > 0u) {
            val n = transactionsImported.toInt()
            add(tr("$n new ${if (n == 1) "booking" else "bookings"}", "$n ${if (n == 1) "neue Buchung" else "neue Buchungen"}"))
        }
        if (transactionsCategorized > 0u) {
            add(tr("${transactionsCategorized.toInt()} categorized", "${transactionsCategorized.toInt()} mit Kategorie"))
        }
        if (documentsImported > 0u) {
            val n = documentsImported.toInt()
            add(tr("$n ${if (n == 1) "document" else "documents"}", "$n ${if (n == 1) "Dokument" else "Dokumente"}"))
        }
        if (holdings > 0u) {
            add(tr("${holdings.toInt()} holdings", "${holdings.toInt()} Anlagen"))
        }
        if (newAccounts.isNotEmpty()) {
            add(tr("new accounts: ${newAccounts.joinToString(", ")}", "neue Konten: ${newAccounts.joinToString(", ")}"))
        }
    }
    return if (parts.isEmpty()) {
        tr("Up to date — no new bookings", "Alles aktuell, keine neuen Buchungen")
    } else {
        parts.joinToString(" · ")
    }
}

/**
 * Formats UniFFI [CoreException] and general exceptions into clear user-facing messages.
 */
fun formatCoreError(t: Throwable): String = when (t) {
    is CoreException.Authentication -> t.detail.ifBlank { tr("Authentication failed. Please check your login and PIN.", "Anmeldung fehlgeschlagen. Prüf deinen Anmeldenamen und deine PIN.") }
    is CoreException.Bank -> buildString {
        if (t.code.isNotBlank()) append("[${t.code}] ")
        append(t.detail.ifBlank { tr("Bank rejected the request.", "Die Bank hat die Anfrage abgelehnt.") })
    }
    is CoreException.Network -> tr("Network error: ${t.detail.ifBlank { "Could not reach bank server." }}", "Netzwerkfehler: ${t.detail.ifBlank { "Der Server der Bank ist nicht erreichbar." }}")
    is CoreException.InvalidInput -> t.detail.ifBlank { tr("Invalid input.", "Ungültige Eingabe.") }
    is CoreException.MissingSetting -> tr("Missing configuration: ${t.key}", "Einstellung fehlt: ${t.key}")
    is CoreException.Protocol -> tr("Protocol error: ${t.detail}", "Die Bank hat unerwartet geantwortet: ${t.detail}")
    is CoreException.BrowserLoginRequired -> t.detail.ifBlank { tr("Browser login is required for this bank.", "Bei dieser Bank musst du dich im Browser anmelden.") }
    is CoreException.BankingBlocked -> t.detail.ifBlank { tr("Banking access is currently disabled for this build.", "Der Bankabruf ist in dieser Version nicht verfügbar.") }
    is CoreException.Database -> tr("Vault error: ${t.detail}", "Fehler beim Speichern deiner Daten: ${t.detail}")
    is CoreException.NotFound -> tr("Not found: ${t.what}", "Nicht gefunden: ${t.what}")
    is CoreException.SessionClosed -> tr("Bank session was closed.", "Die Verbindung zur Bank wurde beendet.")
    else -> t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: tr("Unknown error", "Unbekannter Fehler")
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
        text.contains("zugangsdaten") ||
        text.contains("credentials")
}
