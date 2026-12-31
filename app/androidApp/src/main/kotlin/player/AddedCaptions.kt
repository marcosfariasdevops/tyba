package io.gitlab.marcosfariasdev.tyba.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue

/** Captions that came while their item played: [track] as the player lists it, and its lines by the time they are spoken. */
internal class AddedCaptions(val track: Track, lines: List<TranscriptCue>) {
    private val lines = lines.sortedBy { it.startMillis }

    private fun begunBy(millis: Long) = lines.asSequence().takeWhile { it.startMillis <= millis }.filter { it.endMillis > millis }

    /** What is said at [millis]. */
    fun at(millis: Long): List<String> = begunBy(millis).map { it.text }.toList()

    /** When [at] next changes after [millis]; null when it does not. */
    fun nextChange(millis: Long): Long? = listOfNotNull(begunBy(millis).minOfOrNull { it.endMillis }, lines.firstOrNull { it.startMillis > millis }?.startMillis).minOrNull()
}
