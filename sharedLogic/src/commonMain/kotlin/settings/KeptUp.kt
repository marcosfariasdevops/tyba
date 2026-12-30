package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.retryWhen
import kotlin.time.Duration.Companion.seconds

private val READ_AGAIN = 2.seconds

/**
 * This flow of stored settings, for a collector that has to follow them as long as the app runs: when reading them fails, the failure goes
 * to the error log and they are read again, and until then the collector stands on what [meanwhile] says.
 */
// why: the app goes on after a coroutine that failed (reportingScope), so a collector that ended would leave the network, the lock or sync on old settings with nobody told
internal fun <T> Flow<T>.keptUp(meanwhile: suspend FlowCollector<T>.() -> Unit = {}): Flow<T> = retryWhen { e, _ ->
    meanwhile()
    // why: the VM itself failing is not this flow's to outlive; everything else, an Error included, is (Boundary.kt)
    if (e.isFatal()) return@retryWhen false
    CrashReports.error("settings", e)
    delay(READ_AGAIN)
    true
}
