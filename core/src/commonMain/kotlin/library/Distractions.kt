package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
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

/** The parts of the app the user turned off in Settings → Distractions. */
public data class Distractions(
    val hideShorts: Boolean = false,
    val hideLives: Boolean = false,
    val hideUpNext: Boolean = false,
    val hideExploreFeeds: Boolean = false,
    /** Hidden words (ADR 0026). */
    val words: List<HiddenWord> = emptyList(),
    /** Hidden channels the user is not subscribed to; subscribing lifts the hiding. */
    val channels: Set<SubKey> = emptySet(),
) {
    private val matcher by lazy { HiddenMatcher(words) }

    /** Whether any hidden word is set, so the feed has to filter titles after SQL. */
    public val hasWords: Boolean get() = words.isNotEmpty()

    public fun hidesWords(title: String, channelName: String?): Boolean = matcher.matches(title, channelName)

    /** Feed, notifications and smart playlists: Shorts, lives and hidden words. Hidden channels do not apply to subscriptions. */
    public fun hidesFeed(item: FeedItem): Boolean = hides(item.type, item.short) || hidesWords(item.title, item.creatorName)

    /** Search and Explore results of the source [sourceKey]: Shorts, lives, hidden words and hidden channels. */
    public fun hidesBrowsed(sourceKey: String, item: Item): Boolean =
        hides(item) || hidesWords(item.title, item.creator?.name) || item.creator?.let { SubKey(sourceKey, it.id) in channels } == true

    public fun hides(type: ContentType, short: Boolean): Boolean = (hideShorts && short) || (hideLives && type == ContentType.LIVE)
    public fun hides(item: Item): Boolean = hides(item.type, item.short)
    public fun hidesTab(tab: CreatorTab): Boolean = (hideShorts && tab == CreatorTab.SHORTS) || (hideLives && tab == CreatorTab.LIVE)
    public fun upNext(detail: Detail?, sourceKey: String = ""): UpNext =
        UpNext(if (hideUpNext) emptyList() else detail?.related.orEmpty().filterNot { hidesBrowsed(sourceKey, it) }, hideUpNext)
}

/** The related items of an item as the user may see them; [hidden] when the Up next switch is on, so the player drops its tab. */
public data class UpNext(val items: List<Item>, val hidden: Boolean)

public fun Library.upNext(detail: Detail?, sourceKey: String = ""): Flow<UpNext> = distractions().map { it.upNext(detail, sourceKey) }

/** A channel's own items from the subscriptions' feed, without the Shorts and lives the user hid. */
public fun Library.visibleLocalChannelItems(source: String, creatorId: String): Flow<List<FeedItem>> =
    combine(localChannelItems(source, creatorId), distractions()) { items, d -> items.filterNot { d.hides(it.type, it.short) } }

public fun Library.distractions(): Flow<Distractions> =
    combine(
        combine(pref(HideShortsPref), pref(HideLivesPref), pref(HideUpNextPref), pref(HideExploreFeedsPref)) { s, l, u, e -> listOf(s, l, u, e) },
        pref(HiddenWordsPref), pref(HiddenChannelsPref), db.subscriptions().observe().map { subs -> subs.mapTo(HashSet()) { it.key } }.distinctUntilChanged(),
    ) { b, words, hiddenChannels, subscribed ->
        Distractions(b[0], b[1], b[2], b[3], words, hiddenChannels.map { it.key }.filterNot { it in subscribed }.toSet())
    }.distinctUntilChanged()
