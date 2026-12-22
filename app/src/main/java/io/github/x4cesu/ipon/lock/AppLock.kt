package io.github.x4cesu.ipon.lock

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val RELOCK_AFTER_MILLIS = 60_000L

/** Remembers whether the user has unlocked the app. A new process always starts locked. */
class AppLock(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val _unlocked = MutableStateFlow(false)
    val unlocked = _unlocked.asStateFlow()
    private var leftAt: Long? = null

    fun unlock() {
        _unlocked.value = true
    }

    fun onLeave() {
        leftAt = clock()
    }

    fun onReturn() {
        val away = leftAt?.let { clock() - it } ?: 0
        if (away >= RELOCK_AFTER_MILLIS) _unlocked.value = false
        leftAt = null
    }
}

/** The one combination that works on every Android version Ipon supports. */
private const val ALLOWED = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** False when the device has no fingerprint, face, PIN, pattern or password. */
fun canUseAppLock(context: Context): Boolean =
    context.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Asks for the fingerprint, face or device PIN. [onError] is not called when the user just cancels. */
fun askToUnlock(activity: FragmentActivity, title: String, onError: (String) -> Unit = {}, onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

        override fun onAuthenticationError(code: Int, message: CharSequence) {
            val cancelled = code in listOf(
                BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            )
            if (!cancelled) onError(message.toString())
        }
    }
    val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(ALLOWED).build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}
