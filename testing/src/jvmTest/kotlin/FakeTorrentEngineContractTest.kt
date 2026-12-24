package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import okio.ByteString.Companion.encodeUtf8
import kotlin.random.Random

class FakeTorrentEngineContractTest : TorrentEngineContract() {
    override val id = "0123456789abcdef0123456789abcdef01234567"
    override val link = TorrentSource.Link("magnet:?xt=urn:btih:$id")
    override val file = TorrentSource.File("a torrent".encodeUtf8())
    override val contents = mapOf("Pack/one.bin" to Random(1).nextBytes(150_000), "Pack/two.bin" to Random(2).nextBytes(120_000))

    override fun engine(): TorrentEngine = FakeTorrentEngine(listOf(FakeTorrentContent(id, setOf(link, file), contents)))
}
