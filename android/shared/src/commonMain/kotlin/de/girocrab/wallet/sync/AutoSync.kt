package de.girocrab.wallet.sync

import de.girocrab.wallet.core.BankConnection
import de.girocrab.wallet.core.CoreException
import de.girocrab.wallet.core.SyncStep
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.model.AutoCategorizer
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.isGerman
import de.girocrab.wallet.platform.nowMillis
import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.security.WalletVaultManager
import kotlin.concurrent.Volatile
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** How a bank connection gets its new bookings. */
enum class AutoSyncStatus {
    AUTOMATIC,

    /** Stopped until the user syncs once: first sync, expired approval, or a wrong or missing PIN. */
    NEEDS_USER,

    /** Needs an approval or a PIN that is not saved every time, so only the user can start a sync. */
    MANUAL_ONLY,
}

/**
 * Fetches bookings without the user: when the app is on screen, and on Android also in the
 * background. Never asks for anything. A bank that wants a PIN or an approval is left alone
 * until the user has synced it, so nobody gets approval requests they did not expect and no
 * login is blocked by repeated wrong PINs.
 */
object AutoSync {
    /**
     * After the banks have booked the night, around noon and after the last bookings of the day.
     * Three times leaves one spare: PSD2 allows four fetches a day without the user.
     */
    private val times = listOf(LocalTime(7, 0), LocalTime(13, 0), LocalTime(19, 0))

    private val running = Mutex()

    /** While the user syncs, no automatic sync starts. */
    @Volatile
    var userIsSyncing = false

    /** Counts syncs that brought data, so an open app knows when to reload. */
    @Volatile
    var finishedSyncs = 0
        private set

    /** The latest of [times] that has passed. */
    fun lastTime(nowUnix: Long, zone: TimeZone = TimeZone.currentSystemDefault()): Long =
        around(nowUnix, zone).last { it <= nowUnix }

    fun nextTime(nowUnix: Long, zone: TimeZone = TimeZone.currentSystemDefault()): Long =
        around(nowUnix, zone).first { it > nowUnix }

    private fun around(nowUnix: Long, zone: TimeZone): List<Long> {
        val today = Instant.fromEpochSeconds(nowUnix).toLocalDateTime(zone).date
        return listOf(-1L, 0L, 1L).flatMap { day ->
            times.map { today.plusDays(day).atTime(it).toInstant(zone).epochSeconds }
        }
    }

    fun status(v: Vault, connection: BankConnection): AutoSyncStatus = when {
        refusals(v, connection.id) >= MAX_REFUSALS -> AutoSyncStatus.MANUAL_ONLY
        connection.lastSyncUnix == null || v.getSetting(stoppedKey(connection.id)) == "1" -> AutoSyncStatus.NEEDS_USER
        else -> AutoSyncStatus.AUTOMATIC
    }

    /** The user has synced this bank, so it can go on by itself. */
    fun resume(v: Vault, connectionId: Long) {
        v.setSetting(stoppedKey(connectionId), "0")
    }

    /** With a saved PIN, a bank that was manual before gets another chance. */
    fun pinSaved(v: Vault, connectionId: Long) {
        v.setSetting(refusalsKey(connectionId), "0")
    }

    /** Waits for a running automatic sync: a bank may refuse a second login at the same time. */
    suspend fun awaitIdle() = running.withLock { }

    /** Syncs every bank that is due. */
    suspend fun run(v: Vault, demo: Boolean = false, nowUnix: Long = nowMillis() / 1000L) {
        if (!running.tryLock()) return
        try {
            val lastTime = lastTime(nowUnix)
            for (connection in v.listBankConnections()) {
                if (userIsSyncing) return
                if (connection.allAccountsArchived || status(v, connection) != AutoSyncStatus.AUTOMATIC) continue
                val attempt = v.getSetting(attemptKey(connection.id))?.toLongOrNull() ?: 0L
                if (maxOf(attempt, connection.lastSyncUnix ?: 0L) < lastTime) sync(v, connection.id, demo, attempt, nowUnix)
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun sync(v: Vault, id: Long, demo: Boolean, lastAttempt: Long, nowUnix: Long) {
        // Saved first, so a crash cannot lead to a login at every start
        v.setSetting(attemptKey(id), nowUnix.toString())
        try {
            val session = v.beginQuietSync(id, "", demo)
            try {
                if (session.start() is SyncStep.Finished) {
                    v.setSetting(refusalsKey(id), "0")
                    finishedSyncs++
                } else {
                    stop(v, id)
                }
            } finally {
                withContext(NonCancellable) { runCatching { session.cancel() } }
                runCatching { session.close() }
            }
        } catch (e: CancellationException) {
            v.setSetting(attemptKey(id), lastAttempt.toString())
            throw e
        } catch (e: Exception) {
            when {
                // Offline: the next chance is as good as this one
                e is CoreException.Network -> v.setSetting(attemptKey(id), lastAttempt.toString())
                needsUser(e) -> stop(v, id)
            }
        }
    }

    private fun stop(v: Vault, id: Long) {
        v.setSetting(refusalsKey(id), (refusals(v, id) + 1).toString())
        v.setSetting(stoppedKey(id), "1")
    }

    private fun needsUser(e: Exception) = e is CoreException.Authentication ||
        e is CoreException.BrowserLoginRequired ||
        e is CoreException.MissingSetting ||
        isPinRequiredError(e)

    /** For the background job of the system, with or without the app open. */
    suspend fun runInBackground(platform: AppPlatform) {
        val vaults = WalletVaultManager(platform)
        if (!vaults.hasPersonalVault) return
        runCatching { platform.core.setLanguage(if (isGerman) "de" else "en") }
        val v = vaults.openVault(WalletVaultManager.VaultMode.PERSONAL)
        val before = finishedSyncs
        run(v)
        if (finishedSyncs != before) AutoCategorizer.categorizeNew(v)
        AutoBackup.run(v, platform)
    }

    private fun refusals(v: Vault, id: Long) = v.getSetting(refusalsKey(id))?.toIntOrNull() ?: 0

    private fun attemptKey(id: Long) = "cashfolio.auto_sync.attempt.$id"
    private fun stoppedKey(id: Long) = "cashfolio.auto_sync.stopped.$id"
    private fun refusalsKey(id: Long) = "cashfolio.auto_sync.refusals.$id"

    /** One refusal is an expired approval. A second one without a success in between is how this bank works. */
    private const val MAX_REFUSALS = 2
}
