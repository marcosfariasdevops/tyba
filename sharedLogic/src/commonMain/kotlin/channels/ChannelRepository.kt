package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * Channels and their pages (docs/library.md): a channel's header and tabs from its source, its items from the feed, source playlists,
 * the Distractions switches and the hidden words and channels that filter what the lists show, and whether a list loads its next page by itself.
 */
public interface ChannelRepository {
    /** The cached header, or null. hasUploads = true, tabs from the cached Creator (VIDEOS when it had none). */
    public suspend fun cachedInfo(source: String, creatorId: String): ChannelInfo?

    /** The cached first page of [tab], or null. */
    public suspend fun cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage?

    /** Fetches one page; VIDEOS -> uploads(), SHORTS/LIVE -> tabItems(), PLAYLISTS -> playlists(), COMMUNITY -> posts(). With cursor == null the result replaces the cached first page. [ExtensionRejected] when the extension is not installed. */
    public suspend fun tab(source: String, creatorId: String, tab: CreatorTab, cursor: String? = null): TabPage

    /** One page of a source playlist (opened from the Playlists tab); not cached. */
    public suspend fun remotePlaylist(source: String, playlistId: String, cursor: String? = null): Page<Item>

    /** Whether [source] is an installed extension or a built-in source that can open a creator page. */
    public suspend fun supportsCreator(source: String): Boolean

    /** The channel's header: from the source when it can open a creator page (cached for the day), else from the subscription, else [fallbackName]. */
    public suspend fun info(source: String, creatorId: String, fallbackName: String? = null): ChannelInfo

    /** What this device lacks to open the channel ([ChannelInfo.lacks]), again on each change. */
    public fun lacks(source: String, creatorId: String): Flow<SourceErrorKind?>

    /** One page of the channel's uploads from its source. */
    public suspend fun uploads(source: String, creatorId: String, cursor: String? = null): Page<Item>

    /** The channel's own items from the subscriptions' feed. */
    public fun localItems(source: String, creatorId: String): Flow<List<FeedItem>>

    /** A channel's own items from the subscriptions' feed, without the Shorts and lives the user hid. */
    public fun visibleLocalItems(source: String, creatorId: String): Flow<List<FeedItem>>

    /** The paged tabs of a channel's page, held in [scope]. */
    public fun tabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs

    /** The channel's media in pages, held in [scope], where [ChannelInfo.media] says that there is such a list. */
    public fun media(scope: CoroutineScope, source: String, creatorId: String): ChannelMedia

    /** The works found among what the creator published, held in [scope]; without any for a source that says itself what belongs to a work. */
    public fun works(scope: CoroutineScope, source: String, creatorId: String): ChannelWorks

    /** The ad that the source's service has the channel's page show, held in [scope]; none for most sources. */
    public fun ads(scope: CoroutineScope, source: String, creatorId: String): ChannelAds

    /** The ads that the source's service has shown over the video of [playing], held in [scope]; none for most sources. */
    public fun videoAds(scope: CoroutineScope, playing: Flow<PlayItem?>): VideoAds

    /** The creators the person chose in each of the app's own sources with such media, by its id; a source with none is not there. */
    public fun mediaCreators(): Flow<Map<String, List<CreatorRef>>>

    /** The media of all of [mediaCreators] of [source] in pages, held in [scope], narrowed to [filter] at first. */
    public fun mediaOfAll(scope: CoroutineScope, source: String, filter: MediaFilter): ChannelMedia

    /** The Distractions switches, hidden words and hidden channels (a subscription overrides a hidden channel), updated on every change. */
    public fun distractions(): Flow<Distractions>

    /** The related items of [detail] as the user may see them. */
    public fun upNext(detail: Detail?, sourceKey: String = ""): Flow<UpNext>

    /** Adds [word] (trimmed) unless the same entry is there; throws [IllegalArgumentException] when it does not [HiddenWord.validate]. */
    public suspend fun addHiddenWord(word: HiddenWord)

    public suspend fun removeHiddenWord(word: HiddenWord)

    /** Hides [channel] from search, Explore and Up next; a subscription to it overrides this while it lasts. */
    public suspend fun hide(channel: HiddenChannel)

    public suspend fun unhide(key: SubKey)

    /** Whether "Hide this channel" is offered: not subscribed (unsubscribing is the tool there) and not hidden already. */
    public fun canHide(source: String, creatorId: String): Flow<Boolean>

    /** [source] (an extension id or a source key) is refusing or pacing calls (its rate limit backed off), so lists stop loading from it by themselves. */
    public fun sourceBusy(source: String): Boolean
}
