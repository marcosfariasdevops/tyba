package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Built-in sources under [id], one per channel in [listed], which a test changes while the graph runs. They answer from [items], each item in
 * the channel its creator names, a stream being an address on this device; [failure] fails every call. [opened] and [closed] count the runtimes.
 * [onUploads] runs before the uploads of a channel are answered, which it can hold up or fail; [uploadsAsked] are the channels asked for.
 * [onCreator] and [creatorsAsked] are the same for a channel's details, whose picture is [avatar].
 */
public class FakeBuiltInSources(
    override val id: String = "@fake",
    channels: List<String> = listOf("one"),
    public var items: List<Item> = emptyList(),
) : BuiltInSources {
    override val sources: MutableStateFlow<List<BrowseSource>> = MutableStateFlow(channels.map { listed(it) })

    public var failure: Exception? = null

    /** Where the first page of a channel's uploads says that the next one starts; null when it has them all. */
    public var nextUploads: String? = null
    public var onUploads: suspend (creatorId: String) -> Unit = {}
    public val uploadsAsked: MutableList<String> = copyOnWriteList()
    public var onCreator: suspend (creatorId: String) -> Unit = {}
    public val creatorsAsked: MutableList<String> = copyOnWriteList()
    public var avatar: (creatorId: String) -> String? = { null }
    override var keepsPages: Boolean = true

    /** The media its channels have, for those that a test gives any. */
    override var media: MediaSource? = null

    /** The works found in its channels, for those that a test gives any. */
    override var works: WorkSource? = null

    /** The ads of its channels, for those that a test gives any. */
    override var ads: AdSource? = null
    public var opened: Int = 0
        private set
    public var closed: Int = 0
        private set

    /** The entry of [channel], as [sources] lists it. */
    public fun listed(channel: String, audience: Audience = Audience.GENERAL): BrowseSource = BrowseSource(id, channel, "Channel $channel", icon = null, capabilities = setOf(Capability.SEARCH, Capability.FEED, Capability.CREATOR, Capability.DETAIL, Capability.STREAMS), audience = audience)

    override suspend fun open(sourceId: String?): ExtensionRuntime {
        opened++
        return Runtime(sourceId)
    }

    private inner class Runtime(override val sourceId: String?) : ExtensionRuntime {
        private fun ofChannel(channel: String?): List<Item> {
            failure?.let { throw it }
            return items.filter { channel == null || it.creator?.id == channel }
        }

        override suspend fun search(query: String, cursor: String?): Page<Item> = Page(ofChannel(sourceId).filter { query in it.title })
        override suspend fun feeds(): List<FeedSection> = listOf(FeedSection("newest", "Newest"))
        override suspend fun feed(cursor: String?, section: String?): Page<Item> = Page(ofChannel(sourceId))
        override suspend fun creator(id: String): Creator {
            creatorsAsked += id
            onCreator(id)
            return Creator(id, "Channel $id", "https://fake.test/$id", avatar = avatar(id))
        }
        override suspend fun uploads(creatorId: String, cursor: String?): Page<Item> {
            uploadsAsked += creatorId
            onUploads(creatorId)
            return Page(ofChannel(creatorId), nextUploads)
        }

        override suspend fun detail(id: String): Detail = Detail(ofChannel(null).first { it.id == id }, description = "About $id")
        override suspend fun streams(id: String, playback: PlaybackHint?): Streams = Streams(listOf(Stream("http://127.0.0.1:8080/$id", StreamKind.PROGRESSIVE)))

        override fun close() {
            closed++
        }
    }
}
