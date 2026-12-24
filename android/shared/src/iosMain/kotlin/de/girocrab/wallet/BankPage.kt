package de.girocrab.wallet

import de.girocrab.wallet.platform.topmost
import de.girocrab.wallet.platform.tr
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.UIKit.UIAction
import platform.UIKit.UIApplication
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIBarButtonSystemItem
import platform.UIKit.UINavigationController
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.WebKit.WKFrameInfo
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

/**
 * Shows a bank's login page and catches its redirect to `https://localhost/…`, which iOS
 * apps cannot register for. If a bank does not allow such pages, the user can continue in
 * Safari and paste the address of the last page.
 */
@OptIn(ExperimentalForeignApi::class)
internal class BankPage(private val callbackUrls: CallbackUrls) {
    private var shown: UIViewController? = null
    private var delegate: Delegate? = null

    fun open(address: String, from: UIViewController) {
        val url = NSURL.URLWithString(address) ?: return
        close()
        // Nothing of the bank session stays on the phone afterwards
        val configuration = WKWebViewConfiguration().apply { websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore() }
        val web = WKWebView(frame = kotlinx.cinterop.cValue { CGRectZero }, configuration = configuration)
        val delegate = Delegate()
        this.delegate = delegate
        web.navigationDelegate = delegate
        web.UIDelegate = delegate
        web.allowsBackForwardNavigationGestures = true

        val page = UIViewController()
        page.view = web
        page.navigationItem.title = tr("Bank login", "Anmeldung bei der Bank")
        page.navigationItem.leftBarButtonItem = UIBarButtonItem(
            barButtonSystemItem = UIBarButtonSystemItem.UIBarButtonSystemItemCancel,
            primaryAction = UIAction.actionWithHandler { close() },
        )
        page.navigationItem.rightBarButtonItem = UIBarButtonItem(
            primaryAction = UIAction.actionWithTitle("Safari", image = null, identifier = null) {
                openOutside(web.URL?.takeIf { it.scheme == "https" } ?: url)
            },
        )
        val navigation = UINavigationController(rootViewController = page)
        shown = navigation
        from.topmost().presentViewController(navigation, animated = true, completion = null)
        web.loadRequest(NSURLRequest(uRL = url))
    }

    private fun close() {
        shown?.dismissViewControllerAnimated(true, completion = null)
        shown = null
        delegate = null
    }

    private fun openOutside(url: NSURL) =
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)

    private inner class Delegate : NSObject(), WKNavigationDelegateProtocol, WKUIDelegateProtocol {
        override fun webView(
            webView: WKWebView,
            decidePolicyForNavigationAction: WKNavigationAction,
            decisionHandler: (WKNavigationActionPolicy) -> Unit,
        ) {
            val url = decidePolicyForNavigationAction.request.URL
            val scheme = url?.scheme?.lowercase()
            when {
                url != null && callbackUrls.offer(url.absoluteString.orEmpty()) -> {
                    decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
                    close()
                }
                // Links into the bank's own app
                url != null && scheme !in setOf("https", "http", "about", "data", "blob") -> {
                    decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
                    openOutside(url)
                }
                else -> decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyAllow)
            }
        }

        /** Links that ask for a new window open in the same page. */
        override fun webView(
            webView: WKWebView,
            createWebViewWithConfiguration: WKWebViewConfiguration,
            forNavigationAction: WKNavigationAction,
            windowFeatures: WKWindowFeatures,
        ): WKWebView? {
            webView.loadRequest(forNavigationAction.request)
            return null
        }
    }
}
