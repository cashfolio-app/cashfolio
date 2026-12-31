package de.girocrab.wallet.platform

import de.girocrab.wallet.core.WalletCore

/** Everything the shared app needs from the operating system. */
class AppPlatform(
    val core: WalletCore,
    val files: AppFiles,
    val settings: AppSettings,
    val vaultKeys: VaultKeyStore,
    /** Null where the app cannot keep access to a folder. */
    val backupFolders: BackupFolders? = null,
)

/** Private app storage. Names are plain file names without folders. */
interface AppFiles {
    /** Absolute path of a permanent file, for the Rust core. */
    fun path(name: String): String

    /** 0 if the file does not exist. */
    fun size(name: String): Long
    fun delete(name: String)

    /** Absolute path for a temporary file that is not backed up. */
    fun tempPath(name: String): String
    fun readAt(path: String): ByteArray
    fun writeAt(path: String, bytes: ByteArray)
    fun deleteAt(path: String)

    /** Stores a backup where the app keeps its own copies. */
    fun saveBackup(fileName: String, sourcePath: String)
}

/** Folders the user picked with [rememberFolderPicker], on the phone or of a cloud app such as Nextcloud. */
interface BackupFolders {
    /** Name to show for the folder. */
    fun name(folder: String): String

    /** Copies the file into the folder and returns an id for [delete]. Throws if it is not complete. */
    fun write(folder: String, fileName: String, sourcePath: String): String
    fun delete(file: String)

    /** Gives the access to the folder back. */
    fun release(folder: String)
}

/** Small non-sensitive preferences. */
interface AppSettings {
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)
    fun putString(key: String, value: String)
}

/** Keeps the 32-byte vault keys in the Android Keystore or the iOS Keychain. */
interface VaultKeyStore {
    /** Null if no key was ever stored. Throws if a stored key cannot be read. */
    fun load(name: String): ByteArray?

    /** Creates a random key and stores it before returning it. */
    fun create(name: String): ByteArray
    fun delete(name: String)
}
