package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope

/**
 * The last playback of any device, synced, so a device that opens later still finds what another one played
 * even when that one is closed by then. Written only while sync is on.
 */
public val HandoffPref: Pref<RemotePlayback?> = Pref(
    "handoff.last",
    PrefScope.SYNCED,
    null,
    { it?.let { p -> wireJson.encodeToString(RemotePlayback.serializer(), p) }.orEmpty() },
    { runCatching { wireJson.decodeFromString(RemotePlayback.serializer(), it) }.getOrNull() },
)

public sealed interface HandoffEvent {
    /** This device took up what [deviceName] played, paused. */
    public data class Prepared(val deviceName: String) : HandoffEvent

    /** Another device started playing, so this one paused. */
    public data class PlayingElsewhere(val deviceName: String) : HandoffEvent
}

public const val HANDOFF_WINDOW_MILLIS: Long = 6 * 60 * 60 * 1000L
