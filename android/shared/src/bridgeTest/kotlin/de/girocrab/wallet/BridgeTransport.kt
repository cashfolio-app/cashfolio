package de.girocrab.wallet

import de.girocrab.wallet.core.CoreTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What the Swift class does on iOS, on top of the same Rust object. */
internal class BridgeTransport : CoreTransport {
    private val bridge = uniffi.girocrab_core.WalletBridge()
    private val scope = CoroutineScope(Dispatchers.Default)
    override fun openVault(path: String, key: ByteArray) = bridge.openVault(path, key)
    override fun call(request: String) = bridge.call(request)
    override fun callAsync(request: String, onResult: (String) -> Unit) {
        scope.launch { onResult(bridge.callAsync(request)) }
    }
    override fun release(handle: Long) = bridge.release(handle.toULong())
}
