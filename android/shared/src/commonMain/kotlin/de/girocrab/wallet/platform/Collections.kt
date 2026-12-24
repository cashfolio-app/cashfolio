package de.girocrab.wallet.platform

/** `Map.putIfAbsent` only exists on the JVM. */
fun <K, V : Any> MutableMap<K, V>.putIfMissing(key: K, value: V) {
    if (this[key] == null) this[key] = value
}
