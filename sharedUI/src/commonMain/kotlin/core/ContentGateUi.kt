package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_age
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_age_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_sfw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gate_empty_sfw_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_turn_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_turn_on
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import org.jetbrains.compose.resources.stringResource

/** The age limit and SFW mode as every drawn item applies them (docs/library.md); [App] provides the live one, the default shows everything. */
internal val LocalContentGate = staticCompositionLocalOf { ContentGate() }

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

/** The empty state of a list the gate emptied (docs/ui.md): says which setting hides everything and offers the way out, [onSfwOff] or [onOpenRating]. */
@Composable
internal fun GateEmptyState(hiddenBy: HiddenBy, onSfwOff: () -> Unit, onOpenRating: () -> Unit, modifier: Modifier = Modifier) {
    val bySfw = hiddenBy == HiddenBy.SFW_MODE
    EmptyState(
        Icons.Default.VisibilityOff,
        stringResource(if (bySfw) Res.string.gate_empty_sfw else Res.string.gate_empty_age),
        modifier.testTag("gate-empty"),
        actionLabel = stringResource(if (bySfw) Res.string.gate_empty_sfw_off else Res.string.gate_empty_age_open),
        onAction = if (bySfw) onSfwOff else onOpenRating,
    )
}

/**
 * [hiddenBy] says the gate emptied the list: then [GateEmptyState], whose way out is [onSfwOff] (SFW mode hides everything) or the age limit's
 * setting, else the plain [empty] message. A ViewModel reads [hiddenBy] of a stored list from `ContentGateUseCase.hiddenBy`.
 */
@Composable
internal fun GateOrEmpty(hiddenBy: HiddenBy?, onSfwOff: () -> Unit, empty: @Composable () -> Unit) {
    val nav = LocalShell.current.nav
    if (hiddenBy == null) empty() else GateEmptyState(hiddenBy, onSfwOff, { nav.openSettings(SettingsSection.RATING) })
}

/** The quick SFW switch of the top bars (docs/ui.md): shown only while [toggle] is offered (the age limit is above Suggestive); [onToggle] turns SFW mode on or off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SfwAction(toggle: SfwToggle, onToggle: (Boolean) -> Unit) {
    if (!toggle.offered) return
    val label = stringResource(if (toggle.on) Res.string.sfw_turn_off else Res.string.sfw_turn_on)
    Tip(label, TooltipAnchorPosition.Below) {
        IconToggleButton(checked = toggle.on, onCheckedChange = onToggle, modifier = Modifier.testTag("sfw-toggle"), shapes = IconButtonDefaults.toggleableShapes()) {
            Icon(if (toggle.on) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility, label)
        }
    }
}
