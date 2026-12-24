package de.girocrab.wallet.platform

import platform.Foundation.NSBundle

// iOS restarts the app when its language changes
private val german by lazy { (NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String)?.startsWith("de") == true }

actual val isGerman: Boolean get() = german
