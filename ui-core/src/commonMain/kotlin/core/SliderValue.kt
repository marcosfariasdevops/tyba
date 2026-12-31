package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** The state of a Material slider that shows a [value] its screen keeps, from [range], with [steps] stops between its ends. */
// why: Material's rememberSliderState takes its value once, and these sliders also follow a change made elsewhere (a key, the engine, a reset)
@Composable
fun sliderAt(value: Float, range: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0): SliderState {
    val state = remember(range, steps) { SliderState(value, steps, range) }
    state.value = value
    return state
}
