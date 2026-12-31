package de.girocrab.wallet

import de.girocrab.wallet.core.BankConnection
import de.girocrab.wallet.core.CoreException
import de.girocrab.wallet.core.Challenge
import de.girocrab.wallet.core.ChallengeKind
import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.core.SyncSession
import de.girocrab.wallet.core.SyncStep
import de.girocrab.wallet.core.SyncSummary
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.sync.AutoSync
import de.girocrab.wallet.sync.AutoSyncStatus
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** The automatic sync on a real vault, with a bank that answers as told. */
class AutoSyncTest {
    private val dir = kotlin.io.path.createTempDirectory("auto-sync").toFile()
    private val real = JsonWalletCore(BridgeTransport()).openVault(File(dir, "v.sqlite").path, ByteArray(32) { 7 }).also { it.seedDemoData() }
    private val asked = mutableListOf<Long>()
    private var closed = 0
    private var answer: () -> SyncStep = { finished }

    private val finished = SyncStep.Finished(SyncSummary(1u, 0u, 0u, 0u, emptyList(), emptyList(), null, emptyList(), emptyList()))

    private val vault = object : Vault by real {
        override fun beginQuietSync(connectionId: Long, secret: String, demo: Boolean): SyncSession {
            asked += connectionId
            return object : SyncSession {
                override fun bankName() = "Bank"
                override suspend fun cancel() = Unit
                override fun isFetching() = false
                override suspend fun poll() = error("nobody is there to answer")
                override suspend fun skip() = error("nobody is there to answer")
                override suspend fun submitCode(code: String) = error("nobody is there to answer")
                override suspend fun start() = answer()
                override fun close() { closed++ }
            }
        }
    }

    private val bank: BankConnection = real.listBankConnections().first { !it.allAccountsArchived && it.lastSyncUnix != null }
    private fun status() = AutoSync.status(vault, bank)

    /** How often the bank was asked. */
    private fun run(now: Long): Int = runBlocking {
        asked.clear()
        AutoSync.run(vault, nowUnix = now)
        asked.count { it == bank.id }
    }

    /** Three times in a row after the demo data was synced; which ones depends on the clock. */
    private val morning = AutoSync.nextTime(maxOf(System.currentTimeMillis() / 1000L, bank.lastSyncUnix!!))
    private val noon = AutoSync.nextTime(morning)
    private val evening = AutoSync.nextTime(noon)

    @AfterTest
    fun cleanUp() {
        AutoSync.userIsSyncing = false
        real.close()
        dir.deleteRecursively()
    }

    @Test
    fun timesAreMorningNoonAndEveningAlsoWhenTheClocksChange() {
        val zone = TimeZone.of("Europe/Berlin")
        fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
        assertEquals(at("2026-01-04T19:00"), AutoSync.lastTime(at("2026-01-05T06:59"), zone))
        assertEquals(at("2026-01-05T07:00"), AutoSync.lastTime(at("2026-01-05T07:00"), zone))
        assertEquals(at("2026-01-05T13:00"), AutoSync.nextTime(at("2026-01-05T07:00"), zone))
        assertEquals(at("2026-01-06T07:00"), AutoSync.nextTime(at("2026-01-05T22:15"), zone))
        assertEquals(at("2026-03-29T07:00"), AutoSync.nextTime(at("2026-03-28T20:00"), zone))
        assertEquals(at("2026-10-25T07:00"), AutoSync.nextTime(at("2026-10-24T20:00"), zone))
    }

    @Test
    fun asksEachBankOncePerTime() {
        assertEquals(1, run(morning))
        assertEquals(asked.size, closed, "every session is closed")
        assertEquals(0, run(morning + 600))
        assertEquals(0, run(noon - 1))
        assertEquals(1, run(noon))
    }

    @Test
    fun staysOutOfTheWayWhileTheUserSyncs() {
        AutoSync.userIsSyncing = true
        assertEquals(0, run(morning))
        AutoSync.userIsSyncing = false
        assertEquals(1, run(morning))
    }

    @Test
    fun triesAgainSoonWhenOffline() {
        answer = { throw CoreException.Network("offline") }
        assertEquals(1, run(morning))
        assertEquals(1, run(morning + 900))
        assertEquals(AutoSyncStatus.AUTOMATIC, status())
    }

    @Test
    fun aWrongPinIsNeverSentTwice() {
        answer = { throw CoreException.Authentication("PIN falsch") }
        assertEquals(1, run(morning))
        assertEquals(0, run(noon))
        assertEquals(AutoSyncStatus.NEEDS_USER, status())
        AutoSync.resume(vault, bank.id)
        assertEquals(AutoSyncStatus.AUTOMATIC, status())
    }

    @Test
    fun anExpiredApprovalStopsUntilTheUserHasSynced() {
        answer = { SyncStep.NeedsChallenge(approval) }
        assertEquals(1, run(morning))
        assertEquals(0, run(noon))
        AutoSync.resume(vault, bank.id)
        answer = { finished }
        assertEquals(1, run(noon))
        answer = { SyncStep.NeedsChallenge(approval) }
        assertEquals(1, run(evening))
        assertEquals(AutoSyncStatus.NEEDS_USER, status(), "A success in between starts the count again")
    }

    @Test
    fun aBankThatAlwaysAsksIsLeftToTheUserUntilThePinIsSaved() {
        answer = { SyncStep.NeedsChallenge(approval) }
        assertEquals(1, run(morning))
        AutoSync.resume(vault, bank.id)
        assertEquals(1, run(noon))
        AutoSync.resume(vault, bank.id)
        assertEquals(AutoSyncStatus.MANUAL_ONLY, status())
        assertEquals(0, run(evening))
        AutoSync.pinSaved(vault, bank.id)
        assertEquals(1, run(evening))
    }

    private val approval = Challenge(ChallengeKind.DECOUPLED_PUSH, "", "", "", null, null, null, 5u)
}
