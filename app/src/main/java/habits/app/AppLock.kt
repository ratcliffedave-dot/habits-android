package habits.app

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Optional lock using the phone's own fingerprint, face, PIN, pattern or password. */
object AppLock {
    /** Locks again if the app was away for longer than this. */
    const val GRACE_MS = 30_000L

    private val authenticators =
        if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK

    fun available(activity: FragmentActivity): Boolean {
        val bm = BiometricManager.from(activity)
        return if (Build.VERSION.SDK_INT >= 30) {
            bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            val km = activity.getSystemService(android.app.KeyguardManager::class.java)
            km?.isDeviceSecure == true
        }
    }

    fun prompt(activity: FragmentActivity, onUnlocked: () -> Unit, onFailed: (String) -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
                override fun onAuthenticationError(code: Int, msg: CharSequence) = onFailed(msg.toString())
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock ${activity.getString(R.string.app_name)}")
            .setSubtitle("Use your phone's screen lock")
        if (Build.VERSION.SDK_INT >= 30) {
            info.setAllowedAuthenticators(authenticators)
        } else {
            @Suppress("DEPRECATION")
            info.setDeviceCredentialAllowed(true)
        }
        prompt.authenticate(info.build())
    }
}
