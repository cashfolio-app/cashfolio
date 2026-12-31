package de.girocrab.wallet.security

import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.model.CategoryCatalog
import de.girocrab.wallet.platform.AppPlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Manages the local AES-256 SQLCipher vaults through `girocrab-core`.
 *
 * The 32-byte master key is generated on the device and protected by the Android Keystore
 * or the iOS Keychain. Nothing ever leaves the device.
 */
class WalletVaultManager(private val platform: AppPlatform) {

    enum class VaultMode { DEMO, PERSONAL }

    private val prefs = platform.settings
    private val files = platform.files

    var privacyMode: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_MODE, false)
        set(value) = prefs.putBoolean(KEY_PRIVACY_MODE, value)

    var screenshotProtection: Boolean
        get() = prefs.getBoolean(KEY_SCREENSHOT_PROTECTION, true)
        set(value) = prefs.putBoolean(KEY_SCREENSHOT_PROTECTION, value)

    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.putBoolean(KEY_BIOMETRIC_LOCK, value)

    var monthStartDay: Int
        get() = prefs.getInt(KEY_MONTH_START_DAY, 25).coerceIn(1, 28)
        set(value) = prefs.putInt(KEY_MONTH_START_DAY, value.coerceIn(1, 28))

    var activeMode: VaultMode
        get() = VaultMode.PERSONAL
        set(value) = prefs.putString(KEY_ACTIVE_MODE, value.name)

    val hasPersonalVault: Boolean get() = files.size(vaultName(VaultMode.PERSONAL)) > 0L

    suspend fun openVault(mode: VaultMode): Vault = vaultLock.withLock { openLocked(mode) }

    suspend fun resetDemoVault(): Vault = vaultLock.withLock {
        closeLocked()
        val name = vaultName(VaultMode.DEMO)
        for (suffix in listOf("", "-wal", "-shm", ".lock")) files.delete(name + suffix)
        openLocked(VaultMode.DEMO)
    }

    private suspend fun openLocked(mode: VaultMode): Vault {
        // Reuse the already-open process-wide vault handle if the same mode is active.
        // Prevents a locked vault when Android recreates the activity and its view model.
        sharedVault?.let { if (sharedMode == mode) return it }
        closeLocked()

        val name = vaultName(mode)
        val isNew = files.size(name) == 0L
        val key = vaultKey(mode, isNew)
        val opened = try {
            openWithRetry(files.path(name), key)
        } finally {
            key.fill(0)
        }
        if (isNew && mode == VaultMode.DEMO) opened.seedDemoData()
        // The demo data brings its own categories
        if (mode == VaultMode.PERSONAL) runCatching { CategoryCatalog.prepare(opened) }
        sharedVault = opened
        sharedMode = mode
        return opened
    }

    private fun vaultKey(mode: VaultMode, isNewVault: Boolean): ByteArray {
        val name = keyName(mode)
        val stored = runCatching { platform.vaultKeys.load(name) }.getOrElse {
            // The demo vault can be recreated; for personal data the error must surface.
            if (mode != VaultMode.DEMO) throw it
            platform.vaultKeys.delete(name)
            null
        }
        if (stored != null) return stored
        // A new key could never open an existing vault, it would only hide the real problem.
        if (!isNewVault && mode == VaultMode.PERSONAL) {
            error("The key for this vault is missing on this device. Restore an encrypted backup to recover your data.")
        }
        return platform.vaultKeys.create(name)
    }

    private suspend fun openWithRetry(path: String, key: ByteArray): Vault {
        repeat(5) { attempt ->
            try {
                return platform.core.openVault(path, key)
            } catch (e: Exception) {
                val msg = (e.message ?: "").lowercase()
                val isLockError = listOf("lock", "bereits", "opened", "busy").any { it in msg }
                if (!isLockError) throw e
                delay(150L * (attempt + 1))
            }
        }
        return platform.core.openVault(path, key)
    }

    private fun closeLocked() {
        runCatching { sharedVault?.close() }
        sharedVault = null
        sharedMode = null
    }

    private fun vaultName(mode: VaultMode) = if (mode == VaultMode.DEMO) "wallet_demo.sqlite" else "wallet_personal.sqlite"
    private fun keyName(mode: VaultMode) = if (mode == VaultMode.DEMO) "wallet_demo.key" else "wallet_personal.key"

    companion object {
        private val vaultLock = Mutex()
        private var sharedVault: Vault? = null
        private var sharedMode: VaultMode? = null

        private const val KEY_PRIVACY_MODE = "privacy_mode"
        private const val KEY_SCREENSHOT_PROTECTION = "screenshot_protection"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_MONTH_START_DAY = "month_start_day"
        private const val KEY_ACTIVE_MODE = "active_mode"
    }
}
