@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.WrongBackupPassword
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.IosLoopbackRedirects
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.use
import org.koin.core.Koin
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val PASSWORD = "correct horse battery"
private const val MADE_AT = 1796L
private const val SIGN_IN_PAGE = "https://example.org/"
private const val ANSWER_MILLIS = 60_000L
private val WINDOW = 20.seconds
private val POLL = 50.milliseconds

/** A backup with [PASSWORD] at the cost every platform uses, made at [MADE_AT] outside this code with Python (argon2-cffi, then cryptography's AESGCM). */
private const val BACKUP =
    "VFlCQS1FTkMBAQAAAAMAAQAABAABAgMEBQYHCAkKCwwNDg9kZWZnaGlqa2xtbm9Osh8JphkmnuB8F0JUvWL816U4MGhxfRhhuByXVSTQMrjYcsLok4CCcR/a/ExLlqM1mjc5YBf9Havm" +
        "6aIPWlrG+XEAo/4anh+NXGi7EvYna6EC21pc7FUlbwXyYrE3E53xCoOFilc="

/** Proves that a backup with a password opens here, whoever made it, and that a tracker's sign-in comes back to the app, for the simulator job of `ios.yml`, which reads the lines it prints. */
internal fun accountsProofScreen(koin: Koin): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves the accounts" }
    return ComposeUIViewController {
        LaunchedEffect(Unit) {
            withContext(koin.get<CoroutineDispatcher>(IoDispatcher)) { prove("backup") { proveBackup(koin.get()) } }
            withContext(koin.get<CoroutineDispatcher>(IoDispatcher)) { prove("sign-in") { proveSignIn() } }
            println("proof: done")
        }
    }
}

private suspend fun proveBackup(backups: BackupRepository) {
    val asked = TimeSource.Monotonic.markNow()
    val foreign = backups.previewRestore(Base64.decode(BACKUP), PASSWORD)
    println("proof: opened a backup in ${asked.elapsedNow()}")
    check(foreign.createdAtMillis == MADE_AT) { "made at ${foreign.createdAtMillis}" }
    val own = backups.export(setOf(BackupSection.TITLES, BackupSection.SECRETS), PASSWORD)
    check(BackupSection.SECRETS in backups.previewRestore(own, PASSWORD).sections) { "its secrets section is missing" }
    val refusal = refusalOf { backups.previewRestore(own, PASSWORD + "x") }
    check(refusal is WrongBackupPassword) { "a wrong password gave $refusal" }
}

/**
 * A tracker's sign-in opens the system's window, its browser reaches the app on either loopback address, and the window closes once the answer is there.
 * `scripts/ios/accounts-proof.sh` is that browser, on the port this prints.
 */
private suspend fun proveSignIn() {
    val under = checkNotNull(withContext(Dispatchers.Main) { topController() }) { "the app has no screen" }
    // why: the window shares nothing with the browser, since iOS asks the person before one that does, and nobody answers here
    IosLoopbackRedirects { page, onClosed -> showSignIn(page, apart = true, onClosed) }.open(0).use { receiver ->
        receiver.show(SIGN_IN_PAGE)
        check(waitUntil { topController() != under }) { "the sign-in window did not open" }
        println("proof: sign-in port=${receiver.port}")
        val back = receiver.await(ANSWER_MILLIS)
        check(back == "http://localhost:${receiver.port}/callback?code=proof") { "the sign-in came back as $back" }
    }
    check(waitUntil { topController() == under && UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive }) { "the sign-in window stayed" }
}

/** Looks at the screen until [done], for as long as a window may take to come or go. */
private suspend fun waitUntil(done: () -> Boolean): Boolean = withContext(Dispatchers.Main) {
    withTimeoutOrNull(WINDOW) {
        while (!done()) delay(POLL)
        true
    } == true
}
