package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

public class FakeSessionControl(override val selfId: String, private val clock: () -> Long) : SessionControl {
    override val state: MutableStateFlow<SessionState?> = MutableStateFlow(null)
    override val rejections = emptyFlow<RejectReason>()
    public val commands: MutableList<Command> = mutableListOf()
    public val reports: MutableList<Readiness> = mutableListOf()
    public var clockAvailable: Boolean = true

    override fun sessionNow(): Long? = clock().takeIf { clockAvailable }

    override suspend fun command(c: Command) {
        commands += c
    }

    override suspend fun ready(r: Readiness) {
        reports += r
    }
}
