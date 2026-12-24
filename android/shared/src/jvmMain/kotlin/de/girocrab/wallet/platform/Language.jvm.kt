package de.girocrab.wallet.platform

/** Tests run in English on every computer unless they ask for German. */
var germanForTests: Boolean = System.getenv("CASHFOLIO_LANGUAGE") == "de"

actual val isGerman: Boolean get() = germanForTests
