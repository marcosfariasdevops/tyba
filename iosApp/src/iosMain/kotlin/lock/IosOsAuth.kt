package io.gitlab.marcosfariasdev.tyba.ios.lock

import io.gitlab.marcosfariasdev.tyba.sharedui.lock.OsAuth
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import kotlin.coroutines.resume

/** Face ID or Touch ID, then the phone's passcode (ADR 0012). The prompt lies over the app, which stays in the foreground, so it never counts as leaving. */
@OptIn(ExperimentalForeignApi::class)
internal object IosOsAuth : OsAuth {
    // why: a context remembers the last check, so each question gets its own
    override fun available(): Boolean = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null)

    override suspend fun verify(reason: String): Boolean = suspendCancellableCoroutine { answer ->
        val context = LAContext()
        answer.invokeOnCancellation { context.invalidate() }
        // why: iOS answers on a queue of its own, and the coroutine goes on where it was
        context.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, localizedReason = reason) { verified, _ -> answer.resume(verified) }
    }
}
