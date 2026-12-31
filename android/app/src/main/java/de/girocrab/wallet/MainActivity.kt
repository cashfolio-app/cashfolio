package de.girocrab.wallet

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.girocrab.wallet.platform.DebugLog
import de.girocrab.wallet.platform.androidPlatform
import de.girocrab.wallet.platform.tr

class MainActivity : FragmentActivity(), AppHost {

    private val callbackUrls = CallbackUrls()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) DebugLog.sink = { tag, message -> Log.d(tag, message) }
        offerCallback(intent)
        AutoSyncWorker.schedule(this)
        enableEdgeToEdge()
        val platform = androidPlatform(applicationContext)
        setContent { WalletApp(platform = platform, host = this, callbackUrls = callbackUrls) }
    }

    /** Rotating or switching to dark mode keeps the page with everything typed; only the bar icons need an update. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerCallback(intent)
    }

    private fun offerCallback(intent: Intent?) {
        intent?.dataString?.let(callbackUrls::offer)
    }

    override fun leave() {
        moveTaskToBack(true)
    }

    override fun setPrivacyScreen(enabled: Boolean) {
        if (enabled) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun unlock(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(tr("Unlock CashFolio", "CashFolio entsperren"))
            .setSubtitle(tr("Authenticate to access your local encrypted vault", "Bestätige, dass du es bist"))
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
