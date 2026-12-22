package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import kotlinx.coroutines.delay

/** The row a picked search result brings into view and flashes (the one written from [target]), or the [section] whose header a link lands on. */
@Stable
class SettingFocus {
    var target by mutableStateOf<Setting?>(null)

    /** The [target] whose row was on the page and took it; a target no row took is not there to land on. */
    var landed by mutableStateOf<Setting?>(null)
    var section by mutableStateOf<SettingsSection?>(null)

    /** Lands on the row of [setting], also when it was the last one landed on. */
    fun seek(setting: Setting) {
        if (target !== setting) landed = null
        target = setting
    }
}

val LocalSettingFocus = staticCompositionLocalOf { SettingFocus() }

/** What a row needs to be landed on: [modifier] goes on it, and [tint] is how strongly it flashes now. */
@Stable
class Landing internal constructor(private val view: BringIntoViewRequester, private val focus: FocusRequester, private val flash: Animatable<Float, AnimationVector1D>) {
    val modifier: Modifier = Modifier.bringIntoViewRequester(view).focusRequester(focus)
    val tint: Float get() = 0.28f * flash.value

    internal suspend fun land(keyboard: Boolean) {
        view.bringIntoView()
        // why: in touch mode the focus would only open the keyboard of a row that is a text field
        if (keyboard) focus.requestFocus()
        flash.snapTo(1f)
        delay(600)
        flash.animateTo(0f, tween(1_200))
    }
}

/** Lands a search hit on the row of [setting]: scrolled into view, focused where there is a keyboard, then a tint that fades. */
@Composable
fun rememberLanding(setting: Setting?): Landing {
    val focus = LocalSettingFocus.current
    val modes = LocalInputModeManager.current
    val landing = remember { Landing(BringIntoViewRequester(), FocusRequester(), Animatable(0f)) }
    val target = focus.target
    if (target != null && target.id == setting?.id) {
        LaunchedEffect(target) {
            focus.landed = target
            landing.land(keyboard = modes.inputMode != InputMode.Touch)
            if (focus.target === target) focus.target = null
        }
    }
    return landing
}

/** Makes this the place a search hit on [setting] lands on, for a setting that is no [SettingRow]: a note, a slider, a chip, a button of a card. */
@Composable
fun Modifier.landsOn(setting: Setting): Modifier {
    val landing = rememberLanding(setting)
    val color = MaterialTheme.colorScheme.primary
    return then(landing.modifier).drawWithContent {
        drawContent()
        if (landing.tint > 0f) drawRect(color.copy(alpha = landing.tint))
    }
}
