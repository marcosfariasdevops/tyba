package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

public class FakeSessionControl(override val selfId: String, private val clock: () -> Long) : SessionControl {
    override val state: MutableStateFlow<SessionState?> = MutableStateFlow(null)
    override val rejections = emptyFlow<RejectReason>()
    public val commands: MutableList<Command> = mutableListOf()

    // why: the readiness load of a watch item runs off the test scheduler, so a test reads the reports from another thread
    private val reported = MutableStateFlow<List<Readiness>>(emptyList())
    public val reports: List<Readiness> get() = reported.value
    public var clockAvailable: Boolean = true

    public val liveReports: MutableList<Boolean> = mutableListOf()
    public val probes: MutableList<Pair<Long, LoadFailure?>> = mutableListOf()

    override fun sessionNow(): Long? = clock().takeIf { clockAvailable }

    override suspend fun command(c: Command) {
        commands += c
    }

    override suspend fun ready(r: Readiness) {
        reported.update { it + r }
    }

    override suspend fun liveReachable(reachable: Boolean) {
        liveReports += reachable
    }

    override suspend fun probe(entryId: Long, failure: LoadFailure?) {
        probes += entryId to failure
    }
}
