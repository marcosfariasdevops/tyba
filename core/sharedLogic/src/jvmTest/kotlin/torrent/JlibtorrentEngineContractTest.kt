package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import kotlin.time.Duration.Companion.seconds

// why: apart from JlibtorrentEngineTest, since the contract's tests are JUnit 4's and that class's are Jupiter's: no engine runs both in one class
class JlibtorrentEngineContractTest : TorrentEngineContract() {
    private val swarm = Swarm(joined = true)
    override val id get() = swarm.id
    override val link get() = swarm.link
    override val file get() = swarm.file
    override val contents get() = swarm.contents
    override val quiet = 2.seconds

    override fun engine(): TorrentEngine = JlibtorrentEngine { it.usableSpace }

    override fun cleanUp() = swarm.close()
}
