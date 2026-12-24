package de.girocrab.wallet.platform

/** True if the phone or the app's own language setting is German. English is used for everything else. */
expect val isGerman: Boolean

/**
 * A text the user sees, in the language of the app. Call it where the text is shown and do not
 * keep the result: the language can change while the app runs. Never use it for text that is
 * saved or compared.
 */
fun tr(en: String, de: String): String = if (isGerman) de else en

/** A formatted date within a sentence: "ab heute" instead of "ab Heute". */
fun inSentence(date: String): String = if (date == "Heute" || date == "Gestern") date.lowercase() else date
