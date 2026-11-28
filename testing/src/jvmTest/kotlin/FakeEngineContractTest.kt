package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

class FakeEngineContractTest : EngineContract() {
    override fun engine(): PlayerEngine = FakeEngine(autoStart = false)
    override suspend fun startPlayback(e: PlayerEngine) = (e as FakeEngine).begin()
    override suspend fun reachEnd(e: PlayerEngine) = (e as FakeEngine).finish()
}
