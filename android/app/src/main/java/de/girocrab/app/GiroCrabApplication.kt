package de.girocrab.app

import android.app.Application
import android.content.Context
import android.util.Log

/**
 * Application entry point kept in package `de.girocrab.app` because `girocrab-core/src/android_jni.rs`
 * registers `init_tls_platform` with `#[jni_mangle("de.girocrab.app.GiroCrabApplication")]`.
 * Initializes `rustls-platform-verifier` so FinTS / PSD2 bank connectors work out of the box.
 */
class GiroCrabApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (loadCore()) {
            initTlsPlatform(applicationContext)
        }
    }

    private fun loadCore(): Boolean = try {
        System.loadLibrary("girocrab_core")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w(TAG, "Native girocrab_core library not found", e)
        false
    }

    private external fun initTlsPlatform(context: Context)

    companion object {
        private const val TAG = "GiroCrabApplication"
    }
}
