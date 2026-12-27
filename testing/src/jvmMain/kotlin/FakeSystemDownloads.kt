package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.HandOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RestOfFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SystemDownloads
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okio.Path

/** What iOS does for a suspended app, in this process: [answer] is what becomes of each file it is asked for. */
public class FakeSystemDownloads(public var answer: suspend (RestOfFile) -> Boolean = { true }) : SystemDownloads {
    override val wanted: MutableStateFlow<HandOver> = MutableStateFlow(HandOver.NOTHING)
    public val asked: MutableStateFlow<List<RestOfFile>> = MutableStateFlow(emptyList())
    public val stopped: MutableList<Path> = mutableListOf()
    public val stoppedBases: MutableStateFlow<List<String>> = MutableStateFlow(emptyList())

    /** What an earlier run of the app left to the system: called when the app looks for it. */
    public var earlier: suspend (Path) -> Boolean = { false }

    override fun isFetching(base: String): Boolean = asked.value.any { it.part.name.startsWith("$base.") }

    override suspend fun join(part: Path, onProgress: (done: Long, total: Long?) -> Unit): Boolean = earlier(part)

    override suspend fun fetch(rest: RestOfFile, onProgress: (done: Long, total: Long?) -> Unit): Boolean {
        asked.value += rest
        return answer(rest)
    }

    override suspend fun stop(part: Path) {
        stopped += part
    }

    override suspend fun stopAll(base: String) {
        stoppedBases.update { it + base }
    }
}
