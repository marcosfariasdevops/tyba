package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion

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
