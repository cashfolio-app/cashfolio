package de.girocrab.wallet.sync

import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.localDateTime
import de.girocrab.wallet.platform.nowMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [failing]: the last try did not work. [overdue]: and there is no backup of the last days. */
data class AutoBackupInfo(val folderName: String, val lastUnix: Long, val failing: Boolean, val overdue: Boolean)

/**
 * Writes an encrypted backup into a folder of the user once a day. Password and folder are kept
 * in the encrypted vault. Only files it wrote itself are ever deleted, so a new phone that uses
 * the same folder cannot push out the backups of the old one.
 */
object AutoBackup {
    private val running = Mutex()

    fun info(v: Vault, nowUnix: Long = nowMillis() / 1000L): AutoBackupInfo? {
        if (v.getSetting(FOLDER).isNullOrEmpty()) return null
        val last = lastUnix(v)
        val failing = v.getSetting(FAILING) == "1"
        return AutoBackupInfo(v.getSetting(FOLDER_NAME).orEmpty(), last, failing, failing && nowUnix - last > OVERDUE_SECONDS)
    }

    /** Writes the first backup. If that throws, everything stays as it was. */
    suspend fun start(v: Vault, platform: AppPlatform, folder: String, password: String, nowUnix: Long = nowMillis() / 1000L) = running.withLock {
        val folders = checkNotNull(platform.backupFolders)
        require(password.length >= MIN_PASSWORD) { "Password too short" }
        val before = v.getSetting(FOLDER).orEmpty()
        val file = try {
            write(v, platform, folder, password, nowUnix)
        } catch (e: Exception) {
            if (folder != before) runCatching { folders.release(folder) }
            throw e
        }
        if (before.isNotEmpty() && before != folder) runCatching { folders.release(before) }
        // Backups with the old password or in the old folder stay
        v.setSetting(FILES, file)
        v.setSetting(PASSWORD, password)
        v.setSetting(FOLDER_NAME, runCatching { folders.name(folder) }.getOrDefault(""))
        v.setSetting(LAST, nowUnix.toString())
        v.setSetting(FAILING, "0")
        v.setSetting(FOLDER, folder)
    }

    /** The backups already written stay in the folder. */
    suspend fun stop(v: Vault, platform: AppPlatform) = running.withLock {
        v.getSetting(FOLDER)?.takeIf { it.isNotEmpty() }?.let { runCatching { platform.backupFolders?.release(it) } }
        for (key in listOf(FOLDER, PASSWORD, FILES, FOLDER_NAME, FAILING)) v.setSetting(key, "")
    }

    /** Writes the backup of today if there is none yet. */
    suspend fun run(v: Vault, platform: AppPlatform, nowUnix: Long = nowMillis() / 1000L) = running.withLock {
        val folders = platform.backupFolders ?: return@withLock
        val folder = v.getSetting(FOLDER)?.takeIf { it.isNotEmpty() } ?: return@withLock
        val password = v.getSetting(PASSWORD)?.takeIf { it.isNotEmpty() } ?: return@withLock
        if (localDateTime(lastUnix(v)).date >= localDateTime(nowUnix).date) return@withLock
        try {
            val file = write(v, platform, folder, password, nowUnix)
            v.setSetting(LAST, nowUnix.toString())
            v.setSetting(FAILING, "0")
            val files = v.getSetting(FILES).orEmpty().lines().filter { it.isNotEmpty() } + file
            // A file the user has deleted is fine too
            for (old in files.dropLast(KEEP)) runCatching { folders.delete(old) }
            v.setSetting(FILES, files.takeLast(KEEP).joinToString("\n"))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            v.setSetting(FAILING, "1")
        }
    }

    private fun write(v: Vault, platform: AppPlatform, folder: String, password: String, nowUnix: Long): String {
        val temp = platform.files.tempPath("auto-backup-$nowUnix.sqlite")
        try {
            v.writeBackup(temp, password)
            val now = localDateTime(nowUnix)
            val name = "cashfolio-auto-${now.date}-${now.format(DatePattern("HHmm"))}.sqlite"
            return checkNotNull(platform.backupFolders).write(folder, name, temp)
        } finally {
            runCatching { platform.files.deleteAt(temp) }
        }
    }

    private fun lastUnix(v: Vault) = v.getSetting(LAST)?.toLongOrNull() ?: 0L

    /** Cloud folders are easier to reach for others than the phone, so more than for a file saved by hand. */
    const val MIN_PASSWORD = 8
    private const val KEEP = 7
    private const val OVERDUE_SECONDS = 3 * 86_400L

    private const val FOLDER = "cashfolio.auto_backup.folder"
    private const val FOLDER_NAME = "cashfolio.auto_backup.folder_name"
    private const val PASSWORD = "cashfolio.auto_backup.password"
    private const val LAST = "cashfolio.auto_backup.last"
    private const val FAILING = "cashfolio.auto_backup.failing"
    private const val FILES = "cashfolio.auto_backup.files"
}
