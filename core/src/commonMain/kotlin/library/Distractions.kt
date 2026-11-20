package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Whether the player shows comments below the video for any source; off overrides every per-source switch. */
public val CommentsBelowPref: Pref<Boolean> = boolPref("player.commentsBelow", true)
public val HideShortsPref: Pref<Boolean> = boolPref("distractions.hideShorts", false)
public val HideLivesPref: Pref<Boolean> = boolPref("distractions.hideLives", false)
public val HideUpNextPref: Pref<Boolean> = boolPref("distractions.hideUpNext", false)
public val HideExploreFeedsPref: Pref<Boolean> = boolPref("distractions.hideExploreFeeds", false)

/** The parts of the app the user turned off in Settings → Distractions. */
public data class Distractions(
    val hideShorts: Boolean = false,
    val hideLives: Boolean = false,
    val hideUpNext: Boolean = false,
    val hideExploreFeeds: Boolean = false,
) {
    public fun hides(type: ContentType, short: Boolean): Boolean = (hideShorts && short) || (hideLives && type == ContentType.LIVE)
    public fun hides(item: Item): Boolean = hides(item.type, item.short)
}

public fun Library.distractions(): Flow<Distractions> =
    combine(pref(HideShortsPref), pref(HideLivesPref), pref(HideUpNextPref), pref(HideExploreFeedsPref)) { s, l, u, e -> Distractions(s, l, u, e) }
