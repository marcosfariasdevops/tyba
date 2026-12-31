package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Motion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion

/** How a navigation icon moves when it is picked, in keeping with what it pictures. */
internal enum class NavMotion(val fillMillis: Int, val spec: AnimationSpec<Float>, val target: Float = 0f) {
    /** The house hops and lands with a small second bounce (dp of lift). */
    HOP(
        FILL_MILLIS,
        keyframes {
            durationMillis = Motion.LONG1
            0f at 0
            (-5f) at 150 using FastOutSlowInEasing
            0f at 300
            (-1.5f) at 380
            0f at 450
        },
    ),

    /** The shelf tips on its base, as if a title were pulled out (degrees). */
    SHELVE(
        FILL_MILLIS,
        keyframes {
            durationMillis = Motion.LONG2
            0f at 0
            (-14f) at 150 using FastOutSlowInEasing
            6f at 320
            0f at 500
        },
    ),

    /** The compass swings left, then right, and settles on north (degrees). */
    COMPASS(
        Motion.EXTRA_LONG2,
        keyframes {
            durationMillis = Motion.EXTRA_LONG2
            0f at 0
            (-28f) at 160 using FastOutSlowInEasing
            22f at 340 using FastOutSlowInEasing
            (-12f) at 500
            5f at 640
            0f at 800
        },
    ),

    /** The gear turns half a revolution while it fills; half a turn of a gear looks like no turn, so it ends where it began (degrees). */
    SPIN(Motion.LONG4, tween(Motion.LONG4, easing = FastOutSlowInEasing), target = 180f),
}

/** A navigation icon: [outlined] while not [selected]; once picked, [filled] rises from the bottom while the icon makes its [motion]. */
@Composable
internal fun NavIcon(outlined: ImageVector, filled: ImageVector, selected: Boolean, motion: NavMotion, modifier: Modifier = Modifier) {
    val reduce = reduceMotion()
    val fill by animateFloatAsState(
        if (selected) 1f else 0f,
        if (selected && !reduce) tween(motion.fillMillis, easing = FastOutSlowInEasing) else snap(),
    )
    val move = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(selected) }
    LaunchedEffect(selected) {
        // why: only a change moves; the tab selected at launch shows filled and still
        if (selected && !was[0] && !reduce) {
            move.snapTo(0f)
            move.animateTo(motion.target, motion.spec)
            move.snapTo(0f)
        }
        was[0] = selected
    }
    Box(
        modifier.graphicsLayer {
            when (motion) {
                NavMotion.HOP -> translationY = move.value.dp.toPx()

                NavMotion.SHELVE -> {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    rotationZ = move.value
                }

                NavMotion.COMPASS, NavMotion.SPIN -> rotationZ = move.value
            }
        },
    ) {
        if (fill < 1f) Icon(outlined, null)
        if (fill > 0f) Icon(filled, null, Modifier.drawWithContent { clipRect(top = size.height * (1f - fill)) { this@drawWithContent.drawContent() } })
    }
}

private const val FILL_MILLIS = 350
