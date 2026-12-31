package de.girocrab.wallet

import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.platform.AppFiles
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.AppSettings
import de.girocrab.wallet.platform.BackupFolders
import de.girocrab.wallet.platform.VaultKeyStore
import de.girocrab.wallet.sync.AutoBackup
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** The daily backup of a real vault into a folder that can break. */
class AutoBackupTest {
    private val dir = kotlin.io.path.createTempDirectory("auto-backup").toFile()
    private val core = JsonWalletCore(BridgeTransport())
    private val vault = core.openVault(File(dir, "v.sqlite").path, ByteArray(32) { 7 })
    private var broken = false
    private val released = mutableListOf<String>()

    private val platform = AppPlatform(
        core = core,
        files = object : AppFiles by unused() {
            override fun tempPath(name: String) = File(dir, name).path
            override fun deleteAt(path: String) { File(path).delete() }
        },
        settings = unused<AppSettings>(),
        vaultKeys = unused<VaultKeyStore>(),
        backupFolders = object : BackupFolders {
            override fun name(folder: String) = folder
            override fun write(folder: String, fileName: String, sourcePath: String): String {
                if (broken) error("folder is gone")
                return File(sourcePath).copyTo(File(dir, "$folder/$fileName")).path
            }
            override fun delete(file: String) { File(file).delete() }
            override fun release(folder: String) { released += folder }
        },
    )

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ -> error("${m.name} is not expected") } as T

    private fun files(folder: String = "cloud") = File(dir, folder).listFiles().orEmpty().sortedBy { it.name }
    private fun start(folder: String = "cloud") = runBlocking { AutoBackup.start(vault, platform, folder, PASSWORD, day(0)) }
    private fun run(now: Long) = runBlocking { AutoBackup.run(vault, platform, now) }
    private fun day(n: Int) = 1_767_268_800L + n * 86_400L // 2026-01-01, noon UTC

    @AfterTest
    fun cleanUp() {
        vault.close()
        dir.deleteRecursively()
    }

    @Test
    fun aBackupCanBeRestoredOnANewPhone() {
        vault.createTag("Urlaub", "#112233")
        start()
        core.openVault(File(dir, "new.sqlite").path, ByteArray(32) { 1 }).use { phone ->
            phone.restoreBackup(files().single().path, PASSWORD)
            assertEquals(1, phone.listTags().count { it.name == "Urlaub" })
        }
        assertEquals(emptyList(), dir.listFiles()!!.filter { it.name.startsWith("auto-backup-") }, "no copy is left behind")
    }

    @Test
    fun keepsOnePerDayAndTheLastSevenOfItsOwn() {
        start()
        val other = File(dir, "cloud/cashfolio-auto-2025-01-01-0700.sqlite").apply { writeText("from another phone") }
        run(day(0) + 60)
        assertEquals(2, files().size, "only one a day")
        for (n in 1..9) run(day(n))
        assertEquals(8, files().size)
        assertEquals(true, other.exists())
        assertEquals(true, files().last().name.startsWith("cashfolio-auto-2026-01-10"))
    }

    @Test
    fun aBrokenFolderIsReportedAndKeepsTheOldBackups() {
        start()
        broken = true
        run(day(1))
        val soon = assertNotNull(AutoBackup.info(vault, day(1)))
        assertEquals(listOf(true, false), listOf(soon.failing, soon.overdue))
        assertEquals(true, AutoBackup.info(vault, day(4))!!.overdue)
        assertEquals(1, files().size)
        broken = false
        run(day(4))
        assertEquals(false, AutoBackup.info(vault, day(4))!!.failing)
    }

    @Test
    fun staysOffIfTheFirstBackupFails() {
        broken = true
        assertFailsWith<IllegalStateException> { start() }
        assertNull(AutoBackup.info(vault))
        assertEquals(listOf("cloud"), released)
    }

    @Test
    fun turningItOffKeepsTheFilesAndForgetsThePassword() {
        start()
        runBlocking { AutoBackup.stop(vault, platform) }
        run(day(1))
        assertEquals(1, files().size)
        assertNull(AutoBackup.info(vault))
        assertEquals("", vault.getSetting("cashfolio.auto_backup.password").orEmpty())
        assertEquals(listOf("cloud"), released)
    }

    private companion object {
        const val PASSWORD = "correct horse"
    }
}
