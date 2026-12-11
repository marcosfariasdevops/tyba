package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Whether the player shows comments below the video for any source; off overrides every per-source switch. */
public val CommentsBelowPref: Pref<Boolean> = boolPref("player.commentsBelow", PrefScope.SYNCED, true)
public val HideShortsPref: Pref<Boolean> = boolPref("distractions.hideShorts", PrefScope.SYNCED, false)
public val HideLivesPref: Pref<Boolean> = boolPref("distractions.hideLives", PrefScope.SYNCED, false)
public val HideUpNextPref: Pref<Boolean> = boolPref("distractions.hideUpNext", PrefScope.SYNCED, false)
public val HideExploreFeedsPref: Pref<Boolean> = boolPref("distractions.hideExploreFeeds", PrefScope.SYNCED, false)
public val HideMembersOnlyPref: Pref<Boolean> = boolPref("distractions.hideMembersOnly", PrefScope.SYNCED, false)

/** The parts of the app the user turned off in Settings → Distractions. */
public data class Distractions(
    val hideShorts: Boolean = false,
    val hideLives: Boolean = false,
    val hideUpNext: Boolean = false,
    val hideExploreFeeds: Boolean = false,
    /** Members-only items and posts, on every surface. */
    val hideMembersOnly: Boolean = false,
    /** Hidden words (docs/library.md). */
    val words: List<HiddenWord> = emptyList(),
    /** Hidden channels the user is not subscribed to; subscribing lifts the hiding. */
    val channels: Set<SubKey> = emptySet(),
) {
    private val matcher by lazy { HiddenMatcher(words) }

    /**
     * Whether [item] is hidden on [surface] (docs/library.md): the Shorts and lives switches apply on every surface but smart playlist
     * collection and the reader's next and previous chapter, hidden words on every surface but a channel or media link page, hidden channels only where [Surface.hidesChannels].
     */
    public fun hides(surface: Surface, item: Candidate): Boolean = (hideMembersOnly && item.membersOnly) ||
        (surface.hidesSwitches && ((hideShorts && item.short) || (hideLives && item.type == ContentType.LIVE))) ||
        (surface.hidesWords && matcher.matches(item.title, item.creatorName)) ||
        (surface.hidesChannels && item.creatorId != null && SubKey(item.source, item.creatorId) in channels)

    public fun hidesPost(post: Post): Boolean = hideMembersOnly && post.membersOnly

    /** Whether [surface] reads rows from SQL that [hides] must still check, because words cannot be matched in the database. */
    public fun filtersAfterSql(surface: Surface): Boolean = surface.hidesWords && words.isNotEmpty()

    public fun hidesTab(tab: CreatorTab): Boolean = (hideShorts && tab == CreatorTab.SHORTS) || (hideLives && tab == CreatorTab.LIVE)

    public fun upNext(detail: Detail?, sourceKey: String = ""): UpNext = UpNext(if (hideUpNext) emptyList() else detail?.related.orEmpty().distinctBy { it.id }.filterNot { hides(Surface.UP_NEXT, it.candidate(sourceKey)) }, hideUpNext)
}

/** Where an item is listed; decides which of the Distractions rules apply to it (docs/library.md). */
public enum class Surface(internal val hidesSwitches: Boolean, internal val hidesWords: Boolean, internal val hidesChannels: Boolean) {
    FEED(true, true, false),
    NOTIFICATION(true, true, false),
    SMART_PLAYLIST(false, true, false),
    SEARCH(true, true, true),
    EXPLORE(true, true, true),
    UP_NEXT(true, true, true),
    READER(false, true, false),
    CHANNEL_PAGE(true, false, false),
    MEDIA_LINK_PAGE(true, false, false),
}

/** What the rules look at in an item, whatever type it comes in: [source] is the source key, [creatorId] null when the item has no creator. */
public class Candidate(
    public val source: String,
    public val creatorId: String?,
    public val creatorName: String?,
    public val title: String,
    public val type: ContentType,
    public val short: Boolean,
    public val membersOnly: Boolean = false,
)

public fun FeedItem.candidate(): Candidate = Candidate(source, creatorId, creatorName, title, type, short, membersOnly)
public fun Item.candidate(sourceKey: String): Candidate = Candidate(sourceKey, creator?.id, creator?.name, title, type, short, membersOnly)

/** The related items of an item as the user may see them; [hidden] when the Up next switch is on, so the player drops its tab. */
public data class UpNext(val items: List<Item>, val hidden: Boolean)

public fun Library.upNext(detail: Detail?, sourceKey: String = ""): Flow<UpNext> = distractions().map { it.upNext(detail, sourceKey) }

/** A channel's own items from the subscriptions' feed, without the Shorts and lives the user hid. */
public fun Library.visibleLocalChannelItems(source: String, creatorId: String): Flow<List<FeedItem>> = combine(localChannelItems(source, creatorId), distractions()) { items, d -> items.filterNot { d.hides(Surface.CHANNEL_PAGE, it.candidate()) } }

public fun Library.distractions(): Flow<Distractions> = combine(
    combine(pref(HideShortsPref), pref(HideLivesPref), pref(HideUpNextPref), pref(HideExploreFeedsPref), pref(HideMembersOnlyPref)) { s, l, u, e, m -> listOf(s, l, u, e, m) },
    pref(HiddenWordsPref),
    pref(HiddenChannelsPref),
    db.subscriptions().observe().map { subs -> subs.mapTo(HashSet()) { it.key } }.distinctUntilChanged(),
) { b, words, hiddenChannels, subscribed ->
    Distractions(b[0], b[1], b[2], b[3], b[4], words, hiddenChannels.map { it.key }.filterNot { it in subscribed }.toSet())
}.distinctUntilChanged()

/**
 * The switches and words as they are now, for the surfaces that never hide a channel (feed, notifications, smart playlists): safe inside a
 * transaction, since it reads prefs only.
 */
internal suspend fun Library.distractionsNow(): Distractions = Distractions(prefValue(HideShortsPref), prefValue(HideLivesPref), prefValue(HideUpNextPref), prefValue(HideExploreFeedsPref), prefValue(HideMembersOnlyPref), prefValue(HiddenWordsPref))
