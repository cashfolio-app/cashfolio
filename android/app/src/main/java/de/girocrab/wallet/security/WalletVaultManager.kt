package de.girocrab.wallet.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import de.girocrab.wallet.model.WalletCategoryCatalog
import uniffi.girocrab_core.AccountKind
import uniffi.girocrab_core.Vault
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages the local AES-256 SQLCipher vaults through `girocrab-core`.
 *
 * The 32-byte master key for the vault is generated locally with [SecureRandom] and wrapped
 * with a hardware-backed AES-256-GCM key stored in `AndroidKeyStore`. Nothing ever leaves
 * the device.
 */
class WalletVaultManager(context: Context) {

    enum class VaultMode { DEMO, PERSONAL }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    var privacyMode: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_PRIVACY_MODE, value).apply()

    var screenshotProtection: Boolean
        get() = prefs.getBoolean(KEY_SCREENSHOT_PROTECTION, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREENSHOT_PROTECTION, value).apply()

    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, value).apply()

    var monthStartDay: Int
        get() = prefs.getInt(KEY_MONTH_START_DAY, 25).coerceIn(1, 28)
        set(value) = prefs.edit().putInt(KEY_MONTH_START_DAY, value.coerceIn(1, 28)).apply()

    var activeMode: VaultMode
        get() = VaultMode.PERSONAL
        set(value) = prefs.edit().putString(KEY_ACTIVE_MODE, value.name).apply()

    fun openVault(mode: VaultMode): Vault = synchronized(vaultLock) {
        // Reuse the already-open process-wide vault handle if the same mode is active.
        // Prevents CoreError::VaultLocked when Android recreates MainActivity / ViewModel.
        val existing = sharedVault
        if (existing != null && sharedMode == mode) {
            return existing
        }
        closeSharedVaultLocked()

        val dbFile = vaultFile(mode)
        val isNew = !dbFile.isFile || dbFile.length() == 0L
        val key = loadOrCreateWrappedKey(mode)
        val opened = try {
            openWithRetry(dbFile.absolutePath, key)
        } finally {
            key.fill(0)
        }
        if (isNew && mode == VaultMode.DEMO) {
            opened.seedDemoData()
        }
        // Always ensure the default categories + subcategories exist (idempotent)
        runCatching { WalletCategoryCatalog.seedInto(opened) }
        sharedVault = opened
        sharedMode = mode
        return opened
    }

    fun resetDemoVault(): Vault = synchronized(vaultLock) {
        closeSharedVaultLocked()
        val dbFile = vaultFile(VaultMode.DEMO)
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}.lock").delete()
        return openVault(VaultMode.DEMO)
    }

    private fun openWithRetry(path: String, key: ByteArray): Vault {
        var lastError: Throwable? = null
        repeat(6) { attempt ->
            try {
                return Vault.open(path, key)
            } catch (e: Exception) {
                lastError = e
                val msg = (e.message ?: "").lowercase()
                val isLockError = msg.contains("lock") || msg.contains("bereits") || msg.contains("opened") || msg.contains("busy")
                if (!isLockError || attempt == 5) throw e
                Thread.sleep(150L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Could not open vault")
    }

    private fun closeSharedVaultLocked() {
        runCatching { sharedVault?.close() }
        sharedVault = null
        sharedMode = null
    }

    fun vaultFile(mode: VaultMode): File {
        val name = if (mode == VaultMode.DEMO) "wallet_demo.sqlite" else "wallet_personal.sqlite"
        return File(appContext.filesDir, name)
    }

    private fun keyFile(mode: VaultMode): File {
        val name = if (mode == VaultMode.DEMO) "wallet_demo.key" else "wallet_personal.key"
        return File(appContext.filesDir, name)
    }

    private fun loadOrCreateWrappedKey(mode: VaultMode): ByteArray {
        val file = keyFile(mode)
        val secretKey = getOrCreateKeystoreKey()
        if (file.isFile && file.length() > GCM_IV_BYTES) {
            return runCatching {
                val blob = file.readBytes()
                val iv = blob.copyOfRange(0, GCM_IV_BYTES)
                val ciphertext = blob.copyOfRange(GCM_IV_BYTES, blob.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(ciphertext)
            }.getOrElse {
                // If keystore key was invalidated, regenerate for demo; surface error for personal
                if (mode == VaultMode.DEMO) {
                    file.delete()
                    createAndStoreKey(file, secretKey)
                } else {
                    throw it
                }
            }
        }
        return createAndStoreKey(file, secretKey)
    }

    private fun createAndStoreKey(file: File, secretKey: SecretKey): ByteArray {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(rawKey)
        val blob = ByteArray(iv.size + ciphertext.size)
        iv.copyInto(blob, 0)
        ciphertext.copyInto(blob, iv.size)
        file.writeBytes(blob)
        return rawKey
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private val vaultLock = Any()
        @Volatile
        private var sharedVault: Vault? = null
        @Volatile
        private var sharedMode: VaultMode? = null

        private const val PREFS_NAME = "girowallet_prefs"
        private const val KEY_PRIVACY_MODE = "privacy_mode"
        private const val KEY_SCREENSHOT_PROTECTION = "screenshot_protection"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_MONTH_START_DAY = "month_start_day"
        private const val KEY_ACTIVE_MODE = "active_mode"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "de.girocrab.wallet.master.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}
