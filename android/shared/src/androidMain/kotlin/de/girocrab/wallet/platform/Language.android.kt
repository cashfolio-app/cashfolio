package de.girocrab.wallet.platform

import java.util.Locale

actual val isGerman: Boolean get() = Locale.getDefault().language == "de"
