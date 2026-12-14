package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tapRegions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.navExit
import io.gitlab.marcosfariasdev.tyba.sharedui.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zone_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zone_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zone_previous
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_dismiss
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_show
import org.jetbrains.compose.resources.stringResource

/** Whether the tap-zones overlay is on screen: on its own the first time a reader opens on the device, and when the reader sheet asks (docs/reader.md). */
@Stable
internal class TapZonesHint(first: Boolean, private val markSeen: () -> Unit) {
    var visible by mutableStateOf(first)
        private set
    private var marked = false

    /** The overlay is on screen: this device has seen it. */
    fun shown() {
        if (!marked) {
            marked = true
            markSeen()
        }
    }

    fun show() {
        visible = true
    }

    fun dismiss() {
        visible = false
    }
}

/** The hint of a reader that has just opened: visible if this device has never shown it and the zones are not off. */
@Composable
internal fun rememberTapZonesHint(library: Library, zones: TapZones): TapZonesHint = rememberTapZonesHint(library.prefs, zones)

/** The hint of a reader that has just opened: visible if this device, as [prefs] remembers, has never shown it and the zones are not off. */
@Composable
internal fun rememberTapZonesHint(prefs: PrefStore, zones: TapZones): TapZonesHint {
    val seen = rememberPref(prefs, TapZonesSeenPref)
    return remember { TapZonesHint(!seen.value && zones != TapZones.OFF) { seen.set(true) } }
}

/** Shows what each part of the page does for [zones] and [mode], over the reader; a tap or Back closes it. */
@Composable
internal fun TapZonesOverlay(hint: TapZonesHint, zones: TapZones, mode: ReadingMode) {
    BackHandler(hint.visible) { hint.dismiss() }
    // why: marked when it is on screen, not when the reader opens (a chapter that fails to load never shows it) nor when it is dismissed (leaving with Back must not bring it back)
    SideEffect { if (hint.visible) hint.shown() }
    val reduce = reduceMotion()
    AnimatedVisibility(hint.visible, enter = navEnter(reduce), exit = navExit(reduce)) {
        val close = stringResource(Res.string.reader_tap_zones_dismiss)
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                .clickable(onClickLabel = close, role = Role.Button, interactionSource = null, indication = null, onClick = hint::dismiss)
                .testTag("tap-zones-overlay"),
        ) {
            val regions = tapRegions(zones, mode)
            val menu = regions.single { it.action == TapAction.MENU }
            regions.forEach { r ->
                val base = r.action.container()
                Surface(
                    Modifier.offset(maxWidth * r.left, maxHeight * r.top).size(maxWidth * (r.right - r.left), maxHeight * (r.bottom - r.top)).padding(Spacing.xs),
                    shape = MaterialTheme.shapes.medium,
                    color = base.copy(alpha = ZONE_ALPHA),
                    contentColor = contentColorFor(base),
                ) {
                    Column(Modifier.padding(Spacing.sm), Arrangement.Center, Alignment.CenterHorizontally) {
                        Text(stringResource(r.action.label()), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        if (r === menu) Text(close, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** The reader sheet's "Show tap zones" action: [onShow] runs and the sheet closes. */
@Composable
internal fun ShowTapZonesButton(onShow: () -> Unit) {
    TextButton(onShow, Modifier.testTag("reader-show-zones")) { Text(stringResource(Res.string.reader_tap_zones_show)) }
}

private const val SCRIM_ALPHA = 0.72f
private const val ZONE_ALPHA = 0.92f

// why: previous, next and the bars each get their own container role, and every region also says what it does in words, so colour is not the only cue
@Composable
@ReadOnlyComposable
private fun TapAction.container(): Color = when (this) {
    TapAction.PREVIOUS -> MaterialTheme.colorScheme.secondaryContainer
    TapAction.NEXT -> MaterialTheme.colorScheme.primaryContainer
    TapAction.MENU -> MaterialTheme.colorScheme.surfaceVariant
}

private fun TapAction.label() = when (this) {
    TapAction.PREVIOUS -> Res.string.reader_tap_zone_previous
    TapAction.NEXT -> Res.string.reader_tap_zone_next
    TapAction.MENU -> Res.string.reader_tap_zone_menu
}

/**
 * The tap zones as accessibility actions, for people who cannot tap them: Next page and Previous page ([turn] gets 1 or -1, in reading order,
 * so a right-to-left chapter turns the way its pages run) and Show the bars ([toggleChrome]).
 */
@Composable
internal fun Modifier.tapZoneActions(turn: (Int) -> Unit, toggleChrome: () -> Unit): Modifier {
    val next = stringResource(Res.string.reader_tap_zone_next)
    val previous = stringResource(Res.string.reader_tap_zone_previous)
    val menu = stringResource(Res.string.reader_tap_zone_menu)
    return semantics {
        customActions = listOf(
            CustomAccessibilityAction(next) { turn(1).let { true } },
            CustomAccessibilityAction(previous) { turn(-1).let { true } },
            CustomAccessibilityAction(menu) { toggleChrome().let { true } },
        )
    }
}
