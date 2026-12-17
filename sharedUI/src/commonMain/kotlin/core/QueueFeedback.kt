package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Pulses the places the queue lives: the Library nav item, or the Queue tab inside the expanded player while [inPlayer] says it is open. */
internal class QueueFeedback(private val inPlayer: () -> Boolean = { false }) {
    var navPulse by mutableIntStateOf(0)
        private set
    var tabPulse by mutableIntStateOf(0)
        private set
    var plusOnes by mutableIntStateOf(0)
        private set

    fun pulse(plusOne: Boolean) {
        val player = inPlayer()
        if (player) tabPulse++ else navPulse++
        if (plusOne && !player) plusOnes++
    }
}

internal val LocalQueueFeedback = staticCompositionLocalOf { QueueFeedback() }
