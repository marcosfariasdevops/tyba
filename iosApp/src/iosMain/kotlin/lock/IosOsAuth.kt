package io.gitlab.marcosfariasdev.tyba.ios.lock

import io.gitlab.marcosfariasdev.tyba.sharedui.lock.OsAuth
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSError
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAErrorPasscodeNotSet
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

private val ACTIVE_CHECK = 50.milliseconds

/** Face ID or Touch ID, then the phone's passcode (ADR 0012). The prompt lies over the app, which stays in the foreground, so it never counts as leaving. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal object IosOsAuth : OsAuth {
    /** False only where the phone has no passcode, since the app then opens without asking: any other refusal keeps it locked. */
    override fun available(): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        // why: a context remembers the last check, so each question gets its own
        LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = error.ptr) || error.value?.code != LAErrorPasscodeNotSet
    }

    override suspend fun verify(reason: String): Boolean {
        // why: the lock screen is drawn while the app is still on its way to the front, where iOS may refuse the prompt
        while (UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive) delay(ACTIVE_CHECK)
        return ask(reason)
    }

    private suspend fun ask(reason: String): Boolean = suspendCancellableCoroutine { answer ->
        val context = LAContext()
        answer.invokeOnCancellation { context.invalidate() }
        // why: iOS answers on a queue of its own, and the coroutine goes on where it was
        context.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, localizedReason = reason) { verified, _ -> answer.resume(verified) }
    }
}
