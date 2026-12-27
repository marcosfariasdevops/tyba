package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing

/** One choice of a [ChoiceChips] row: what picks it ([key]), its [label], its test [tag] and the [count] of what it would list. */
class Choice<out T>(val key: T, val label: String, val tag: String, val count: Int? = null, val icon: ImageVector? = null)

/** The [choices] as single-select chips on one line that scrolls (docs/ui.md), which brings the [picked] one into sight; none is while the list holds a [custom] mix. [startMargin] and [endMargin] scroll with the chips. */
@Composable
fun <T> ChoiceChips(choices: List<Choice<T>>, picked: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, startMargin: Dp = 0.dp, endMargin: Dp = 0.dp, custom: Boolean = false) {
    val state = rememberScrollState()
    HorizontalScrollFrame(state, modifier) {
        Row(Modifier.horizontalScroll(state).padding(start = startMargin, end = endMargin), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            choices.forEach { choice ->
                key(choice.key) {
                    val on = !custom && choice.key == picked
                    val sight = remember { BringIntoViewRequester() }
                    LaunchedEffect(on) {
                        if (!on) return@LaunchedEffect
                        // why: a chip has no place before the first layout, and its check makes it wider in the next
                        withFrameNanos {}
                        sight.bringIntoView()
                    }
                    Box(Modifier.bringIntoViewRequester(sight)) { ChoiceChip(choice.label, on, choice.tag, choice.count, choice.icon) { onPick(choice.key) } }
                }
            }
        }
    }
}
