package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The row a picked search result brings into view and flashes (the one written from [target]), or the [section] whose header a link lands on. */
@Stable
class SettingFocus {
    var target by mutableStateOf<Setting?>(null)

    /** The [target] whose row was on the page and took it; a target no row took is not there to land on. */
    var landed by mutableStateOf<Setting?>(null)
    var section by mutableStateOf<SettingsSection?>(null)

    /** The setting a hit landed on without giving it the keyboard, which [LandingAnnouncement] says. */
    var announced by mutableStateOf<Setting?>(null)

    /** The category whose page is drawn, and how many of its parts still read what decides their rows ([HoldLanding]). */
    var page by mutableStateOf<SettingsCategory?>(null)
    internal var loading by mutableIntStateOf(0)

    /** Returns to the results the page was opened from; false, with nothing done, when the page was not opened by a search or something else was opened since. */
    // why: it answers when Back is pressed, as whether there are results to return to changes without the page being drawn again
    var toResults: () -> Boolean = { false }

    /** Lands on the row of [setting], also when it was the last one landed on. */
    fun seek(setting: Setting) {
        if (target !== setting) landed = null
        target = setting
    }

    /** Ends the wait for a row or a header that has not taken the hit: the person went on without it, and it may not move the page or the focus under their hands. */
    fun giveUp() {
        if (landed !== target) target = null
        section = null
    }

    private fun waitsFor(setting: Setting) = landed !== setting && (page != setting.section.category || loading > 0)

    /** Waits until the row of [setting] took the hit, or until its page has what it shows and the row is not on it. */
    suspend fun awaitRow(setting: Setting) {
        // why: only so a page that never answers does not keep a hit for ever
        within(LAST_RESORT_MILLIS) {
            do {
                snapshotFlow { waitsFor(setting) }.first { !it }
                // why: a page left open closes, and the rows of new data are drawn, in the frames after
                repeat(ROW_FRAMES) { if (landed !== setting) withFrameNanos {} }
            } while (waitsFor(setting))
        }
    }

    /** Lands on the header of [section], which clears [SettingFocus.section] once it is in view. */
    suspend fun landOnHeader(section: SettingsSection) {
        this.section = section
        within(LAST_RESORT_MILLIS) { snapshotFlow { this@SettingFocus.section }.first { it != section } }
        // why: a header that never showed is not landed on later
        if (this.section == section) this.section = null
    }
}

/** Runs [wait] and gives it up after [millis]. */
// why: withTimeout runs on real time under Compose's desktop dispatcher, where a delay follows the clock of the composition, a test's included
private suspend fun within(millis: Long, wait: suspend () -> Unit) = coroutineScope {
    val waiting = launch { wait() }
    val bound = launch {
        delay(millis)
        waiting.cancel()
    }
    waiting.join()
    bound.cancel()
}

private const val LAST_RESORT_MILLIS = 10_000L
private const val ROW_FRAMES = 10

val LocalSettingFocus = staticCompositionLocalOf { SettingFocus() }

/** Keeps a search hit waiting while this part of a page is [loading] what decides which rows it shows. */
@Composable
fun HoldLanding(loading: Boolean) {
    val focus = LocalSettingFocus.current
    DisposableEffect(focus, loading) {
        if (loading) focus.loading++
        onDispose { if (loading) focus.loading-- }
    }
}

/** Says to a screen reader what a search hit landed on, when nothing took the focus that would have said it: a note, or any row in touch mode. */
@Composable
fun LandingAnnouncement(modifier: Modifier = Modifier) {
    val title = LocalSettingFocus.current.announced?.let { stringResource(it.title) }
    // why: a reader speaks a live region when it changes, so the node is always there and only its text comes and goes; one of no size is left out of the tree
    Box(
        modifier.size(1.dp).testTag("landing-announcement").semantics {
            liveRegion = LiveRegionMode.Polite
            if (title != null) contentDescription = title
        },
    )
}

/** What a row needs to be landed on: [modifier] goes on it, and [tint] is how strongly it flashes now. */
@Stable
class Landing internal constructor(private val view: BringIntoViewRequester, private val focus: FocusRequester) {
    private var flash by mutableFloatStateOf(0f)
    val modifier: Modifier = Modifier.bringIntoViewRequester(view).focusRequester(focus)
    val tint: Float get() = 0.28f * flash

    /** Brings the row into view, gives it the keyboard when [keyboard], else calls [unfocused], and flashes it. */
    internal suspend fun land(keyboard: Boolean, unfocused: () -> Unit) {
        view.bringIntoView()
        // why: in touch mode the focus would only open the keyboard of a row that is a text field
        if (!keyboard || !focus.requestFocus(FocusDirection.Enter)) unfocused()
        try {
            flash = 1f
            delay(600)
            animate(1f, 0f, animationSpec = tween(1_200)) { value, _ -> flash = value }
        } finally {
            // why: another hit, or a page that closes, ends the flash in the middle
            flash = 0f
        }
    }
}

/** Lands a search hit on the row of [setting]: scrolled into view, focused where there is a keyboard and else announced, then a tint that fades. */
@Composable
fun rememberLanding(setting: Setting?): Landing {
    val focus = LocalSettingFocus.current
    val modes = LocalInputModeManager.current
    val landing = remember { Landing(BringIntoViewRequester(), FocusRequester()) }
    val target = focus.target
    if (target != null && target.id == setting?.id) {
        LaunchedEffect(target) {
            focus.landed = target
            try {
                landing.land(keyboard = modes.inputMode != InputMode.Touch) { focus.announced = target }
            } finally {
                if (focus.announced === target) focus.announced = null
                if (focus.target === target) focus.target = null
            }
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
