package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/** The first fetches of new follows that go on after their call returned, one per follow, on the app's background scope (docs/library.md). */
internal class FirstFetches(private val scope: CoroutineScope) {
    private val jobs = concurrentMap<SubKey, Job>()

    /** Runs [fetch] for [key], unless one for it is under way. */
    fun start(key: SubKey, fetch: suspend () -> Unit) {
        val job = jobs.update(key) { _, old ->
            old?.takeUnless { it.isCancelled || it.isCompleted } ?: scope.launch(start = CoroutineStart.LAZY) {
                runCatchingContained {
                    fetch()
                }.onFailure { e ->
                    CrashReports.error("first-fetch", e)
                    // why: the follow is stored and has never been refreshed, so the next round fetches it
                }
            }
        } ?: return
        job.invokeOnCompletion { jobs.removeIf(key, job) }
        job.start()
    }

    fun isRunning(key: SubKey): Boolean = jobs[key]?.isCompleted == false

    /** Stops the fetch of [key] and waits until it can write nothing more. */
    suspend fun cancel(key: SubKey) {
        jobs[key]?.cancelAndJoin()
    }
}
