package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion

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

@Composable
internal fun Modifier.queueBounce(pulse: Int): Modifier {
    val reduce = reduceMotion()
    val scale = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(pulse) {
        if (pulse > 0 && !reduce) {
            scale.animateTo(1.15f, spec)
            scale.animateTo(1f, spec)
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
