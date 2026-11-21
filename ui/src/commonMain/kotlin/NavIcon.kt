package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector

/** A navigation icon: [outlined] while not [selected]; once picked, [filled] rises from the bottom while the icon pops. */
@Composable
internal fun NavIcon(outlined: ImageVector, filled: ImageVector, selected: Boolean, modifier: Modifier = Modifier) {
    val reduce = reduceMotion()
    val fill by animateFloatAsState(
        if (selected) 1f else 0f,
        if (selected && !reduce) tween(FILL_MILLIS, easing = FastOutSlowInEasing) else snap(),
    )
    val pop = remember { Animatable(1f) }
    val was = remember { booleanArrayOf(selected) }
    LaunchedEffect(selected) {
        // why: only a change pops; the tab selected at launch shows filled and still
        if (selected && !was[0] && !reduce) {
            pop.animateTo(POP_SCALE, tween(POP_MILLIS))
            pop.animateTo(1f, spring(dampingRatio = 0.4f))
        }
        was[0] = selected
    }
    Box(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        if (fill < 1f) Icon(outlined, null)
        if (fill > 0f) Icon(filled, null, Modifier.drawWithContent { clipRect(top = size.height * (1f - fill)) { this@drawWithContent.drawContent() } })
    }
}

private const val FILL_MILLIS = 350
private const val POP_MILLIS = 120
private const val POP_SCALE = 1.15f
