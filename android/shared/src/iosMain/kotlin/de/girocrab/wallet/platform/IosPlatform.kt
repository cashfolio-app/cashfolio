package de.girocrab.wallet.platform

import de.girocrab.wallet.core.CoreTransport
import de.girocrab.wallet.core.JsonWalletCore
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

fun iosPlatform(transport: CoreTransport): AppPlatform =
    AppPlatform(JsonWalletCore(transport), IosFiles(), IosSettings(), KeychainVaultKeys())

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toBytes(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return ByteArray(size).also { bytes -> bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) } }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

@OptIn(ExperimentalForeignApi::class)
private class IosFiles : AppFiles {
    private val manager = NSFileManager.defaultManager

    /**
     * Left out of device backups: the key never leaves this device, so a restored vault
     * could not be opened. Users move data with the password-protected backup instead.
     */
    private val vaultDir: String by lazy {
        directory(NSApplicationSupportDirectory, "Vault").also {
            NSURL.fileURLWithPath(it).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
        }
    }

    private fun directory(base: ULong, name: String): String {
        val root = NSSearchPathForDirectoriesInDomains(base, NSUserDomainMask, true).first() as String
        val path = "$root/$name"
        val ok = manager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
        check(ok) { "Could not create the app's data folder" }
        return path
    }

    override fun path(name: String): String = "$vaultDir/$name"
    override fun size(name: String): Long =
        (manager.attributesOfItemAtPath(path(name), null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
    override fun delete(name: String) = deleteAt(path(name))

    override fun tempPath(name: String): String = NSTemporaryDirectory().trimEnd('/') + "/" + name
    override fun readAt(path: String): ByteArray = (NSData.dataWithContentsOfFile(path) ?: error("Could not read the file")).toBytes()
    override fun writeAt(path: String, bytes: ByteArray) {
        check(bytes.toNSData().writeToFile(path, atomically = true)) { "Could not write the file" }
    }
    override fun deleteAt(path: String) {
        manager.removeItemAtPath(path, null)
    }

    override fun saveBackup(fileName: String, sourcePath: String) {
        val target = directory(NSDocumentDirectory, "Backups") + "/" + fileName
        writeAt(target, readAt(sourcePath))
    }
}

private class IosSettings : AppSettings {
    private val defaults = NSUserDefaults.standardUserDefaults
    private fun has(key: String) = defaults.objectForKey(key) != null
    override fun getBoolean(key: String, default: Boolean) = if (has(key)) defaults.boolForKey(key) else default
    override fun putBoolean(key: String, value: Boolean) = defaults.setBool(value, key)
    override fun getInt(key: String, default: Int) = if (has(key)) defaults.integerForKey(key).toInt() else default
    override fun putInt(key: String, value: Int) = defaults.setInteger(value.toLong(), key)
    override fun putString(key: String, value: String) = defaults.setObject(value, key)
}

/** Keys that stay on this device: not in iCloud Keychain and not in device backups. */
@OptIn(ExperimentalForeignApi::class)
private class KeychainVaultKeys : VaultKeyStore {

    override fun load(name: String): ByteArray? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = withQuery(name) { query ->
            CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
            SecItemCopyMatching(query, result.ptr)
        }
        when (status) {
            errSecSuccess -> (CFBridgingRelease(result.value) as NSData).toBytes()
            errSecItemNotFound -> null
            // For example before the first unlock after a restart. The key exists, so don't replace it.
            else -> error("The vault key could not be read from the Keychain (error $status). Try again after unlocking your iPhone.")
        }
    }

    override fun create(name: String): ByteArray {
        val key = ByteArray(32)
        val random = key.usePinned { SecRandomCopyBytes(kSecRandomDefault, key.size.convert(), it.addressOf(0)) }
        check(random == errSecSuccess) { "Could not create a vault key (error $random)" }
        val data = CFBridgingRetain(key.toNSData())
        val status = withQuery(name) { query ->
            CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            CFDictionaryAddValue(query, kSecValueData, data)
            SecItemAdd(query, null)
        }
        CFRelease(data)
        check(status == errSecSuccess) { "The vault key could not be stored in the Keychain (error $status)" }
        return key
    }

    override fun delete(name: String) {
        withQuery(name) { SecItemDelete(it) }
    }

    private fun <T> withQuery(name: String, block: (CFMutableDictionaryRef?) -> T): T {
        val query = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val service = CFBridgingRetain("de.cashfolio.app.vault")
        val account = CFBridgingRetain(name)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, service)
            CFDictionaryAddValue(query, kSecAttrAccount, account)
            return block(query)
        } finally {
            CFRelease(query)
            CFRelease(service)
            CFRelease(account)
        }
    }
}
