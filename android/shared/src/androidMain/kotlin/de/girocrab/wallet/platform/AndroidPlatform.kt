package de.girocrab.wallet.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import de.girocrab.wallet.core.UniffiWalletCore
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun androidPlatform(context: Context): AppPlatform {
    val app = context.applicationContext
    return AppPlatform(UniffiWalletCore(), AndroidFiles(app), AndroidSettings(app), AndroidVaultKeyStore(app), AndroidBackupFolders(app))
}

private class AndroidFiles(private val context: Context) : AppFiles {
    private fun file(name: String) = File(context.filesDir, name)
    override fun path(name: String): String = file(name).absolutePath
    override fun size(name: String): Long = file(name).let { if (it.isFile) it.length() else 0L }
    override fun delete(name: String) { file(name).delete() }
    override fun tempPath(name: String): String =
        File(File(context.cacheDir, "backup").apply { mkdirs() }, name).absolutePath
    override fun readAt(path: String): ByteArray = File(path).readBytes()
    override fun writeAt(path: String, bytes: ByteArray) = File(path).writeBytes(bytes)
    override fun deleteAt(path: String) { File(path).delete() }
    override fun saveBackup(fileName: String, sourcePath: String) {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups").apply { mkdirs() }
        File(sourcePath).copyTo(File(dir, fileName), overwrite = true)
    }
}

internal const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

private class AndroidBackupFolders(private val context: Context) : BackupFolders {
    private val resolver get() = context.contentResolver

    private fun document(folder: String): Uri = Uri.parse(folder).let {
        DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it))
    }

    override fun name(folder: String): String =
        resolver.query(document(folder), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            .orEmpty()

    override fun write(folder: String, fileName: String, sourcePath: String): String {
        val file = DocumentsContract.createDocument(resolver, document(folder), "application/octet-stream", fileName)
            ?: error("Could not create the file")
        try {
            val out = resolver.openOutputStream(file) ?: error("Could not open the file")
            out.use { File(sourcePath).inputStream().use { source -> source.copyTo(it) } }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw e
        }
        return file.toString()
    }

    override fun delete(file: String) {
        DocumentsContract.deleteDocument(resolver, Uri.parse(file))
    }

    override fun release(folder: String) = resolver.releasePersistableUriPermission(Uri.parse(folder), FOLDER_ACCESS)
}

private class AndroidSettings(context: Context) : AppSettings {
    private val prefs = context.getSharedPreferences("girowallet_prefs", Context.MODE_PRIVATE)
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    override fun getInt(key: String, default: Int) = prefs.getInt(key, default)
    override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
}

/**
 * Vault keys wrapped with a hardware-backed AES-256-GCM key from the `AndroidKeyStore`.
 * File names, alias and format are those of earlier versions, so existing vaults keep opening.
 */
private class AndroidVaultKeyStore(private val context: Context) : VaultKeyStore {
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    private fun file(name: String) = File(context.filesDir, name)

    override fun load(name: String): ByteArray? {
        val file = file(name)
        if (!file.isFile || file.length() <= GCM_IV_BYTES) return null
        val blob = file.readBytes()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(GCM_TAG_BITS, blob.copyOfRange(0, GCM_IV_BYTES)))
        return cipher.doFinal(blob.copyOfRange(GCM_IV_BYTES, blob.size))
    }

    override fun create(name: String): ByteArray {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        file(name).writeBytes(cipher.iv + cipher.doFinal(rawKey))
        return rawKey
    }

    override fun delete(name: String) { file(name).delete() }

    private fun wrappingKey(): SecretKey {
        (keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "de.girocrab.wallet.master.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
    }
}
