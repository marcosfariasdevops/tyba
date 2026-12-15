package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A user action that runs in the background (a save, an import, a page load): whether one runs, and the text of the last failure.
 * One rule for every screen: a cancellation is never a failure; any other exception becomes [describe]'s text, which goes to [report]
 * when given (a notice), else to [error].
 */
internal class ActionRunner(
    private val scope: CoroutineScope,
    private val describe: suspend (Throwable) -> String = { it.errorText() },
    private val report: (suspend (String) -> Unit)? = null,
) {
    private var running by mutableIntStateOf(0)

    /** Some run started here has not ended. */
    val busy: Boolean get() = running > 0

    /** The text of the last failure; a new [run] clears it, and a screen may set or clear it too. */
    var error by mutableStateOf<String?>(null)

    private var failed by mutableStateOf<(suspend () -> Unit)?>(null)

    /** Runs the block that failed last again; null when the last run did not fail, so a screen offers Try again only then. */
    val retry: (() -> Unit)? get() = failed?.let { block -> { run(block) } }

    /** Runs [block]; [busy] at once, [error] cleared. */
    fun run(block: suspend () -> Unit): Job {
        running++
        error = null
        failed = null
        return scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                val text = describe(e)
                failed = block
                val sink = report
                if (sink != null) sink(text) else error = text
            }
        }.also {
            // why: a job cancelled before it is dispatched never enters its block, so a finally there would leave busy on for good
            it.invokeOnCompletion { running-- }
        }
    }

    /** [run], unless one is still running: then nothing. */
    fun runIfIdle(block: suspend () -> Unit): Job? = if (busy) null else run(block)
}

@Composable
internal fun rememberActionRunner(
    vararg keys: Any?,
    describe: suspend (Throwable) -> String = { it.errorText() },
    report: (suspend (String) -> Unit)? = null,
): ActionRunner {
    val scope = rememberCoroutineScope()
    val currentDescribe by rememberUpdatedState(describe)
    val currentReport by rememberUpdatedState(report)
    return remember(*keys) {
        ActionRunner(scope, { currentDescribe(it) }, if (report == null) null else { text -> currentReport?.invoke(text) })
    }
}
