package de.girocrab.wallet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.platform.AppFiles
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.AppSettings
import de.girocrab.wallet.platform.VaultKeyStore
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.ui.components.LocalIosStyle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** Runs the whole app as on iOS: its styling and its JSON connection to the real Rust core. */
@OptIn(ExperimentalTestApi::class)
class IosAppTest {
    private val dir = kotlin.io.path.createTempDirectory("ios-app").toFile()
    private val keys = mutableMapOf<String, ByteArray>()

    private val platform = AppPlatform(
        core = JsonWalletCore(BridgeTransport()),
        files = object : AppFiles {
            override fun path(name: String) = File(dir, name).path
            override fun size(name: String) = File(dir, name).length()
            override fun delete(name: String) { File(dir, name).delete() }
            override fun tempPath(name: String) = File(dir, "tmp-$name").path
            override fun readAt(path: String) = File(path).readBytes()
            override fun writeAt(path: String, bytes: ByteArray) = File(path).writeBytes(bytes)
            override fun deleteAt(path: String) { File(path).delete() }
            override fun saveBackup(fileName: String, sourcePath: String) = Unit
        },
        settings = object : AppSettings {
            private val map = mutableMapOf<String, Any>()
            override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
            override fun putBoolean(key: String, value: Boolean) { map[key] = value }
            override fun getInt(key: String, default: Int) = map[key] as? Int ?: default
            override fun putInt(key: String, value: Int) { map[key] = value }
            override fun putString(key: String, value: String) { map[key] = value }
        },
        vaultKeys = object : VaultKeyStore {
            override fun load(name: String) = keys[name]?.copyOf()
            override fun create(name: String) = ByteArray(32) { 9 }.also { keys[name] = it.copyOf() }
            override fun delete(name: String) { keys.remove(name) }
        },
    )

    private val host = object : AppHost {
        override fun unlock(onSuccess: () -> Unit) = onSuccess()
        override fun setPrivacyScreen(enabled: Boolean) = Unit
    }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        val out = File("build/ios-style").apply { mkdirs() }
        val bitmap = onAllNodes(isRoot()).onLast().captureToImage().asSkiaBitmap()
        File(out, "$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun appShowsVaultDataOnEveryTab() {
        keys["wallet_personal.key"] = ByteArray(32) { 5 }
        platform.core.openVault(platform.files.path("wallet_personal.sqlite"), ByteArray(32) { 5 }).use { it.seedDemoData() }
        runDesktopComposeUiTest(width = 393, height = 852) {
            setContent {
                CompositionLocalProvider(LocalIosStyle provides true) { WalletApp(platform, host, CallbackUrls()) }
            }
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            shot("1-home")
            for ((i, tab) in listOf("Records", "Planning", "Stats").withIndex()) {
                onAllNodesWithText(tab).onLast().performClick()
                waitForIdle()
                Thread.sleep(700)
                shot("${i + 2}-${tab.lowercase()}")
            }
            onAllNodesWithContentDescription("Privacy & Vault Settings").onFirst().performClick()
            shot("5-settings")
        }
    }

    @Test
    fun missingKeyNeverReplacesAnExistingVault() = runBlocking {
        val name = "wallet_personal.sqlite"
        val vaults = WalletVaultManager(platform)
        platform.core.openVault(platform.files.path(name), ByteArray(32) { 5 }).close()
        val before = File(dir, name).readBytes()
        assertFailsWith<IllegalStateException> { vaults.openVault(WalletVaultManager.VaultMode.PERSONAL) }
        assertNull(keys["wallet_personal.key"], "No new key may be created")
        assertContentEquals(before, File(dir, name).readBytes())
    }

    @Test
    fun bankRedirectsAreRecognized() {
        val yes = listOf("https://localhost/girocrab/callback?code=1", "https://localhost:8080/cashfolio/callback", "cashfolio://callback?code=1", "HTTPS://LOCALHOST/girocrab/callback")
        val no = listOf("https://example.com/girocrab/callback", "https://localhost.evil.com/girocrab/callback", "https://bank.de/?next=https://localhost/girocrab/callback", "https://localhost/other")
        assertEquals(yes, (yes + no).filter(CallbackUrls::isCallback))
    }
}
