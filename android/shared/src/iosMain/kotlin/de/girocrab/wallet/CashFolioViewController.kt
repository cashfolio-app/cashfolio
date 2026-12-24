package de.girocrab.wallet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import de.girocrab.wallet.core.CoreTransport
import de.girocrab.wallet.platform.AppForeground
import de.girocrab.wallet.platform.LocalBankPageOpener
import de.girocrab.wallet.platform.iosPlatform
import de.girocrab.wallet.platform.tr
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIBackgroundTaskIdentifier
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.systemBackgroundColor
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Entry point for Swift. Create it once per app launch. */
class CashFolioApp(transport: CoreTransport) {
    private val platform = iosPlatform(transport)
    private val callbackUrls = CallbackUrls()
    private val bankPage = BankPage(callbackUrls)
    private val screen = ScreenGuard()

    /** For links that open the app. Returns false if the link is not a bank login redirect. */
    fun openUrl(url: String): Boolean = callbackUrls.offer(url)

    fun viewController(): UIViewController {
        lateinit var controller: UIViewController
        val host = object : AppHost {
            override fun setPrivacyScreen(enabled: Boolean) {
                screen.coverInAppSwitcher = enabled
            }
            override fun unlock(onSuccess: () -> Unit) = authenticate(onSuccess)
        }
        controller = ComposeUIViewController {
            CompositionLocalProvider(LocalBankPageOpener provides { url -> bankPage.open(url, controller) }) {
                WalletApp(platform, host, callbackUrls)
            }
        }
        return controller
    }
}

/**
 * Face ID or Touch ID, with the device code as fallback. Like on Android, the app opens if
 * the phone has no code at all: there is nothing to check then, and data must stay reachable.
 */
@OptIn(ExperimentalForeignApi::class)
private fun authenticate(onSuccess: () -> Unit) {
    val context = LAContext()
    if (!context.canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)) {
        onSuccess()
        return
    }
    context.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, localizedReason = tr("Unlock your encrypted finances", "CashFolio entsperren")) { ok, _ ->
        if (ok) dispatch_async(dispatch_get_main_queue()) { onSuccess() }
    }
}

/** Covers the app in the app switcher and tells the bank sync when iOS may cut the network. */
@OptIn(ExperimentalForeignApi::class)
private class ScreenGuard {
    var coverInAppSwitcher = true
    private var cover: UIView? = null
    private var backgroundTask: UIBackgroundTaskIdentifier = UIBackgroundTaskInvalid

    init {
        on(UIApplicationWillResignActiveNotification) { if (coverInAppSwitcher) showCover() }
        on(UIApplicationDidBecomeActiveNotification) { hideCover() }
        on(UIApplicationDidEnterBackgroundNotification) {
            AppForeground.active.value = false
            // Lets a running bank request finish instead of breaking off
            backgroundTask = UIApplication.sharedApplication.beginBackgroundTaskWithName("bank-sync") { endTask() }
        }
        on(UIApplicationWillEnterForegroundNotification) {
            endTask()
            AppForeground.active.value = true
        }
    }

    private fun on(name: String?, action: () -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { action() }
    }

    private fun endTask() {
        if (backgroundTask == UIBackgroundTaskInvalid) return
        UIApplication.sharedApplication.endBackgroundTask(backgroundTask)
        backgroundTask = UIBackgroundTaskInvalid
    }

    private fun showCover() {
        val window = UIApplication.sharedApplication.keyWindow ?: return
        if (cover != null) return
        cover = UIView(frame = window.bounds).apply {
            backgroundColor = UIColor.systemBackgroundColor
            autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
            window.addSubview(this)
        }
    }

    private fun hideCover() {
        cover?.removeFromSuperview()
        cover = null
    }
}
