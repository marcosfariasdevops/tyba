package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import kotlinx.serialization.Serializable

/** why: callers cannot tell from the fields alone. [hasUploads]: the source can page this channel's uploads ([ChannelRepository.uploads]); otherwise show [ChannelRepository.localItems]. [error]: creator() failed and the rest is from the subscription. [tags]: the source's tags for the channel (API 1.22.0). */
public data class ChannelInfo(
    val source: String,
    val creatorId: String,
    val name: String,
    val url: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val description: String? = null,
    val subscribers: Long? = null,
    val hasUploads: Boolean = false,
    val error: String? = null,
    /** Tabs the page shows, in order. A creator that reports none gets [CreatorTab.VIDEOS] when [hasUploads]; local-only channels get none. */
    val tabs: List<CreatorTab> = emptyList(),
    val tags: List<String> = emptyList(),
    /** The set-up this device lacks to open the channel ([SourceErrorKind.isSetUp]); the rest is then from the subscription. */
    val lacks: SourceErrorKind? = null,
    /** Where the page shows the channel's media ([ChannelRepository.media]); null when the source has no such list of it. */
    val media: MediaPlace? = null,
)

/** One page of a channel tab: [items] for Videos/Shorts/Live, [playlists] for Playlists, [posts] for Community. */
@Serializable
public data class TabPage(
    val items: List<Item> = emptyList(),
    val playlists: List<PlaylistRef> = emptyList(),
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
)
