package io.gitlab.marcosfariasdev.tyba.lock

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.withResumed
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedui.OsAuth
import kotlinx.coroutines.CompletableDeferred

// why: androidx.biometric refuses BIOMETRIC_STRONG | DEVICE_CREDENTIAL on API 28-29 (AuthenticatorUtils.isSupportedCombination)
internal fun authenticators(sdk: Int): Int =
    if (sdk == Build.VERSION_CODES.P || sdk == Build.VERSION_CODES.Q) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_STRONG or DEVICE_CREDENTIAL

// why: created in onCreate, since it registers an activity result (ADR 0017: the device credential)
internal class AndroidOsAuth(private val activity: FragmentActivity) : OsAuth {
    private val keyguard = activity.getSystemService(KeyguardManager::class.java)
    private var pending: CompletableDeferred<Boolean>? = null
    private var prompt: BiometricPrompt? = null
    private val confirm = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pending?.complete(it.resultCode == Activity.RESULT_OK)
    }

    override fun available(): Boolean = keyguard.isDeviceSecure

    override suspend fun verify(reason: String): Boolean {
        if (!available()) return false
        pending?.cancel()
        val result = CompletableDeferred<Boolean>().also { pending = it }
        // why: a prompt started while the Activity is stopped fails (its fragment cannot be added), so it waits for the user to come back
        activity.withResumed { start(reason, result) }
        return try {
            result.await()
        } finally {
            if (!result.isCompleted) prompt?.cancelAuthentication()
        }
    }

    private fun start(reason: String, result: CompletableDeferred<Boolean>) {
        val title = activity.getString(R.string.app_name)
        // why: below API 28 the library draws its fingerprint dialog with AppCompat, which this Activity's theme is not, so the system's confirm screen is used
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            // why: createConfirmDeviceCredentialIntent is only deprecated from API 29, and this branch runs only below API 28
            @Suppress("DEPRECATION")
            val intent = keyguard.createConfirmDeviceCredentialIntent(title, reason) ?: return run { result.complete(false) }
            confirm.launch(intent)
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                result.complete(true)
            }
            override fun onAuthenticationError(code: Int, message: CharSequence) {
                result.complete(false)
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(reason)
            .setAllowedAuthenticators(authenticators(Build.VERSION.SDK_INT)).build()
        prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).also { it.authenticate(info) }
    }
}
