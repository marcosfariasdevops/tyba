package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What the player did, as the memory history marks it (docs/performance.md); [text] is the marker's text in the report, frozen. */
public enum class PlaybackMarker(public val text: String) {
    OPENED("playback opened"),
    OPENED_AUDIO_ONLY("playback opened (audio only)"),
    CLOSED("playback closed"),
}

/** What a playback marker looks at: which item plays, and whether as audio only. */
internal data class Playing(val source: String, val itemId: String, val audioOnly: Boolean)

/**
 * The markers for the player moving from [before] to [after] (null: nothing plays). An item opening marks OPENED or OPENED_AUDIO_ONLY;
 * nothing playing after something played marks CLOSED; the same item switching audio-only marks CLOSED then the new open; another item
 * replacing one marks only its open, as before. Nothing when they are equal.
 */
internal fun playbackMarkers(before: Playing?, after: Playing?): List<PlaybackMarker> {
    if (before == after) return emptyList()
    if (after == null) return listOf(PlaybackMarker.CLOSED)
    val open = if (after.audioOnly) PlaybackMarker.OPENED_AUDIO_ONLY else PlaybackMarker.OPENED
    val sameItem = before != null && before.source == after.source && before.itemId == after.itemId
    return if (sameItem) listOf(PlaybackMarker.CLOSED, open) else listOf(open)
}

/** Marks each change of [nowPlaying] with [mark]; remembers what it saw open, so a close is marked only after an open in this run. */
internal suspend fun observePlayback(nowPlaying: Flow<NowPlaying?>, mark: (PlaybackMarker) -> Unit) {
    var open: Playing? = null
    nowPlaying.map { n -> n?.let { Playing(it.item.source, it.item.itemId, it.audioOnly) } }.distinctUntilChanged().collect {
        playbackMarkers(open, it).forEach(mark)
        open = it
    }
}
