package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.WatchMeter
import io.gitlab.marcosfariasdev.tyba.core.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle

/**
 * One item's time in the player, from its load until the next item or close: what it showed, recorded and measured. A reload (quality,
 * audio, audio only, translated captions) stays in the same session; a new item makes a new one. [startedAtMillis] is when it began, for
 * the watch session it records.
 */
internal class PlaybackSession(val item: PlayItem, val startedAtMillis: Long) {
    /** Segments already skipped or offered, so each is handled once. */
    val handled: MutableSet<Segment> = mutableSetOf()
    val meter: WatchMeter = WatchMeter()
    var wasPlaying: Boolean = false
    var lastRecordMillis: Long = startedAtMillis
    /** The captions language to pick from the tracks ("" = off). */
    var subtitleLanguage: String = ""
    /** The machine-translated track, already made readable by the engine; a reload reuses it. */
    var translation: Subtitle? = null
    /** The speed every load of this session plays at: the plan's (1 for live), then the user's [PlayerController.setSpeed]. */
    var speed: Float = 1f
    /** The paired device this item loads through (ADR 0037); null when direct. */
    var relay: RelayProxy? = null
    /** The captions pick was applied to the current load's tracks; each load clears it. */
    var subtitleApplied: Boolean = false
}
