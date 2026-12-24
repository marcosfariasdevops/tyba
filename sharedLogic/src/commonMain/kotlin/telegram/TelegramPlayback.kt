package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Arrival
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ServedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

private val SPEED_OVER = 1.seconds

/** Plays the file of a message while it arrives (docs/telegram.md): each of its qualities gets an address of [server], until the item is closed. */
internal class TelegramPlayback(
    private val telegram: Telegram,
    private val server: FileServer,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
) {
    private val leftovers = TelegramLeftovers()

    /** What plays [media], a video or a sound with [TelegramMedia.files]; [detail] goes with it. */
    fun open(media: TelegramMedia, detail: Detail, sound: Boolean): ResolvedMedia {
        val session = Session(media)
        val streams = media.files.zip(session.addresses) { file, address ->
            Stream(address, if (sound) StreamKind.AUDIO_ONLY else StreamKind.PROGRESSIVE, file.mimeType.ifEmpty { null }, height = file.height)
        }
        return ResolvedMedia(detail, Streams(streams), null, null, arriving = session)
    }

    private inner class Session(media: TelegramMedia) : ArrivingMedia {
        override val server: FileServer get() = this@TelegramPlayback.server
        private val arrivals = media.files.map { TelegramArrival(telegram, media.channel, media.message, it.id, it.size, scope, leftovers) }
        private val served: List<ServedFile> = arrivals.map(server::serve)
        private val _arrival = MutableStateFlow(Arrival(people = null))
        override val arrival: StateFlow<Arrival> = _arrival
        private val following = scope.launch {
            // why: only the quality that plays is asked for, and a failure of it is one of the item
            for (one in arrivals) launch { one.progress.first { it.failure != null }.let { end -> _arrival.update { it.copy(failure = it.failure ?: end.failure) } } }
            var before = 0L
            while (true) {
                delay(SPEED_OVER)
                val here = arrivals.sumOf { it.progress.value.arrived }
                // why: what an earlier watch left on the device counts all at once when the file is found
                val speed = if (before == 0L) 0 else (here - before).coerceAtLeast(0)
                before = here
                _arrival.update { it.copy(speed = speed) }
            }
        }

        val addresses: List<String> get() = served.map { it.url }

        override suspend fun subtitles(): List<Subtitle> = emptyList()

        // why: a wait for Telegram has no end of its own: it ends with an answer, or with the person
        override fun starving(now: Boolean) = Unit

        override fun close() {
            following.cancel()
            served.forEach { it.close() }
            arrivals.forEach { it.close() }
        }
    }
}
