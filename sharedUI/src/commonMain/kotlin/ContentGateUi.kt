package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.hiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_age
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_age_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_sfw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_sfw_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_turn_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_turn_on
import org.jetbrains.compose.resources.stringResource

/** The age limit and SFW mode as every drawn item applies them (docs/library.md); [App] provides the live one, the default shows everything. */
internal val LocalContentGate = staticCompositionLocalOf { ContentGate() }

/**
 * The [ContentGate] of [library]: the limit, SFW mode and its style, and the keys of installed adult and mixed sources.
 * why: one gate at the root, so a card reads it without a collector of its own.
 */
@Composable
internal fun rememberContentGate(library: Library): ContentGate {
    val max = rememberPref(library, MaxContentRatingPref).value
    val sfw = rememberPref(library, SfwModePref).value
    val style = rememberPref(library, SfwStylePref).value
    val installed = rememberInstalled(library)
    val sources = remember(installed) {
        installed.orEmpty().flatMap { it.browseSources() }.groupBy({ it.audience }, { it.key })
    }
    return remember(max, sfw, style, sources) {
        ContentGate(max, sfw, style, adultSources = sources[Audience.ADULT].orEmpty().toSet(), mixedSources = sources[Audience.MIXED].orEmpty().toSet())
    }
}

/** What the gate does with [item]: show, blur or hide it. */
@Composable
@ReadOnlyComposable
internal fun rememberVisibility(item: PlayItem): ContentVisibility = LocalContentGate.current.visibility(item.source, item.contentRating)

/** [this] without the items the gate hides; [source] and [rating] read them. */
@Composable
internal fun <T> List<T>.withoutHidden(source: (T) -> String, rating: (T) -> ContentRating?): List<T> {
    val gate = LocalContentGate.current
    return remember(this, gate) { filter { gate.visibility(source(it), rating(it)) != ContentVisibility.HIDE } }
}

/** [this] without the extension results the gate hides, so no lazy grid or list is left an empty cell; [MediaCard] and [MediaRow] drawing nothing for a hidden item stay as a safety net. */
@Composable
internal fun List<SourcedItem>.withoutHiddenSourced(): List<SourcedItem> = withoutHidden({ it.source }, { it.item.contentRating })

/** [this] without the items the gate hides: for lists of [PlayItem]s. */
@Composable
internal fun List<PlayItem>.withoutHiddenPlay(): List<PlayItem> = withoutHidden({ it.source }, { it.contentRating })

/** Whether [this] gate draws an item of [source] rated [rating] at all: for lists a lazy scope builds without a composition. */
internal fun ContentGate.shows(source: String, rating: ContentRating?): Boolean = visibility(source, rating) != ContentVisibility.HIDE

/** [this] blurred while [on]. */
internal fun Modifier.sfwBlur(on: Boolean, radius: Dp = 6.dp): Modifier = if (on) blur(radius) else this

/** A blurred title or line with its letters replaced by dots: the shape stays and the words do not, also where Compose draws no blur (Android before 12). */
internal fun String.masked(): String = map { if (it.isWhitespace()) it else '•' }.joinToString("")

/** The colour over blurred artwork: dense enough to cover it where [Modifier.blur] is not supported. */
@Composable
@ReadOnlyComposable
internal fun sfwScrim() = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)

/** The empty state of a list the gate emptied (docs/ui.md): says which setting hides everything and offers the way out. */
@Composable
internal fun GateEmptyState(library: Library, hiddenBy: HiddenBy, onOpenRating: () -> Unit, modifier: Modifier = Modifier) {
    val sfw = rememberPref(library, SfwModePref)
    val bySfw = hiddenBy == HiddenBy.SFW_MODE
    EmptyState(
        Icons.Default.VisibilityOff,
        stringResource(if (bySfw) Res.string.gate_empty_sfw else Res.string.gate_empty_age),
        modifier.testTag("gate-empty"),
        actionLabel = stringResource(if (bySfw) Res.string.gate_empty_sfw_off else Res.string.gate_empty_age_open),
        onAction = if (bySfw) ({ sfw.set(false) }) else onOpenRating,
    )
}

/** [hiddenBy] says the gate emptied the list: then [GateEmptyState], else the plain [empty] message. */
@Composable
internal fun GateOrEmpty(library: Library, hiddenBy: HiddenBy?, empty: @Composable () -> Unit) {
    val nav = LocalShell.current.nav
    if (hiddenBy == null) empty() else GateEmptyState(library, hiddenBy, { nav.openSettings(SettingsSection.RATING) })
}

/** [GateOrEmpty] for the stored rows of [list]: the gate's verdict on them, live. */
@Composable
internal fun GateOrEmpty(library: Library, list: StoredList, empty: @Composable () -> Unit) {
    val hidden by remember(library, list) { library.hiddenBy(list) }.collectAsState(null)
    GateOrEmpty(library, hidden, empty)
}

/** The quick SFW switch of the top bars (docs/ui.md): shown only while the age limit is above Suggestive. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SfwAction(library: Library) {
    val max = rememberPref(library, MaxContentRatingPref).value
    if (!sfwModeOffered(max)) return
    val mode = rememberPref(library, SfwModePref)
    val label = stringResource(if (mode.value) Res.string.sfw_turn_off else Res.string.sfw_turn_on)
    Tip(label, TooltipAnchorPosition.Below) {
        IconToggleButton(checked = mode.value, onCheckedChange = mode::set, modifier = Modifier.testTag("sfw-toggle"), shapes = IconButtonDefaults.toggleableShapes()) {
            Icon(if (mode.value) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility, label)
        }
    }
}
