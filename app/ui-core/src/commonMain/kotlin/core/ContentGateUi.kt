package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_age
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_age_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_sfw
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_sfw_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_filter_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_turn_off
import org.jetbrains.compose.resources.stringResource

/** The age limit and SFW mode as every drawn item applies them (docs/library.md); `App` provides the live one, the default shows everything. */
val LocalContentGate = staticCompositionLocalOf { ContentGate() }

/** What the gate does with [item]: show, blur or hide it. */
@Composable
@ReadOnlyComposable
fun rememberVisibility(item: PlayItem): ContentVisibility = LocalContentGate.current.visibility(item)

/** [this] without the items the gate hides; [source], [rating] and [creatorId] read them. */
@Composable
fun <T> List<T>.withoutHidden(source: (T) -> String, rating: (T) -> ContentRating?, creatorId: (T) -> String? = { null }): List<T> {
    val gate = LocalContentGate.current
    return remember(this, gate) { filter { gate.visibility(source(it), rating(it), creatorId(it)) != ContentVisibility.HIDE } }
}

/** [this] without the extension results the gate hides, so no lazy grid or list is left an empty cell; [MediaCard] and [MediaRow] drawing nothing for a hidden item stay as a safety net. */
@Composable
fun List<SourcedItem>.withoutHiddenSourced(): List<SourcedItem> = withoutHidden({ it.source }, { it.item.contentRating }, { it.item.creator?.id })

/** [this] without the items the gate hides: for lists of [PlayItem]s. */
@Composable
fun List<PlayItem>.withoutHiddenPlay(): List<PlayItem> = withoutHidden({ it.source }, { it.contentRating }, { it.creatorId })

/** Whether [this] gate draws an item of [source] rated [rating], by [creatorId] where that is known, at all: for lists a lazy scope builds without a composition. */
fun ContentGate.shows(source: String, rating: ContentRating?, creatorId: String? = null): Boolean = visibility(source, rating, creatorId) != ContentVisibility.HIDE

/** [this] blurred while [on]. */
fun Modifier.sfwBlur(on: Boolean, radius: Dp = 6.dp): Modifier = if (on) blur(radius) else this

/** A blurred title or line with its letters replaced by dots: the shape stays and the words do not, also where Compose draws no blur (Android before 12). */
fun String.masked(): String = map { if (it.isWhitespace()) it else '•' }.joinToString("")

/** A title that reads as dots while it is [blurred]. */
@Composable
fun GatedTitle(title: String, blurred: Boolean, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val label = stringResource(CoreRes.string.sfw_blurred)
    Text(
        if (blurred) title.masked() else title,
        modifier.sfwBlur(blurred).then(if (blurred) Modifier.semantics { contentDescription = label } else Modifier),
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A line of a row that is not a card; [blurred], it is masked and blurred, and a screen reader hears only that. */
@Composable
fun MaskedText(
    text: String,
    blurred: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
) {
    val label = stringResource(CoreRes.string.sfw_blurred)
    val mask = if (blurred) Modifier.clearAndSetSemantics { contentDescription = label }.sfwBlur(true) else Modifier
    Text(if (blurred) text.masked() else text, modifier.then(mask), style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** The colour over blurred artwork: dense enough to cover it where [Modifier.blur] is not supported. */
@Composable
@ReadOnlyComposable
fun sfwScrim() = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)

/** The empty state of a list the gate emptied (docs/ui.md): says which setting hides everything and offers the way out, [onSfwOff] or [onOpenRating]. */
@Composable
fun GateEmptyState(hiddenBy: HiddenBy, onSfwOff: () -> Unit, onOpenRating: () -> Unit, modifier: Modifier = Modifier) {
    val bySfw = hiddenBy == HiddenBy.SFW_MODE
    EmptyState(
        Icons.Default.VisibilityOff,
        stringResource(if (bySfw) CoreRes.string.gate_empty_sfw else CoreRes.string.gate_empty_age),
        modifier.testTag("gate-empty"),
        actionLabel = stringResource(if (bySfw) CoreRes.string.gate_empty_sfw_off else CoreRes.string.gate_empty_age_open),
        onAction = if (bySfw) onSfwOff else onOpenRating,
    )
}

/**
 * [hiddenBy] says the gate emptied the list: then [GateEmptyState], whose way out is [onSfwOff] (SFW mode hides everything) or the age limit's
 * setting, else the plain [empty] message. A ViewModel reads [hiddenBy] of a stored list from `ContentGateUseCase.hiddenBy`.
 */
@Composable
fun GateOrEmpty(hiddenBy: HiddenBy?, onSfwOff: () -> Unit, empty: @Composable () -> Unit) {
    val nav = LocalShell.current.nav
    if (hiddenBy == null) empty() else GateEmptyState(hiddenBy, onSfwOff, { nav.openSettings(SettingsSection.RATING) })
}

/** The eye of the top bars (docs/ui.md), there only while SFW mode is on ([toggle]) to turn it off through [onToggle]; [SfwItem] turns it on. */
@Composable
fun SfwAction(toggle: SfwToggle, onToggle: (Boolean) -> Unit) {
    if (!toggle.offered || !toggle.on) return
    IconAction(Icons.Outlined.VisibilityOff, stringResource(CoreRes.string.sfw_turn_off), { onToggle(false) }, Modifier.testTag("sfw-toggle"), tint = MaterialTheme.colorScheme.primary)
}

/** SFW mode as an entry of a bar's overflow menu (docs/ui.md), shown only while [toggle] is offered (the age limit is above Suggestive); [onToggle] turns it on or off and closes the menu. */
@Composable
fun SfwItem(toggle: SfwToggle, onToggle: (Boolean) -> Unit) {
    if (toggle.offered) OverflowToggle(stringResource(CoreRes.string.sfw_mode), Icons.Outlined.VisibilityOff, toggle.on, Modifier.testTag("sfw-item"), onToggle)
}

/** The quick SFW switch as the filters draw it: its [toggle] and [set], which stores the mode at once. `App` provides the live one; the default offers none. */
@Immutable
class SfwSwitch(val toggle: SfwToggle = SfwToggle(), val set: (Boolean) -> Unit = {})

val LocalSfwSwitch = compositionLocalOf { SfwSwitch() }

/** SFW mode at the top of a filter editor (docs/ui.md), only while it is offered. It is the app's mode, not a filter of the list: it takes hold at once, without Apply. */
@Composable
fun SfwSwitchRow(modifier: Modifier = Modifier) {
    val sfw = LocalSfwSwitch.current
    if (!sfw.toggle.offered) return
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            Modifier.toggleable(sfw.toggle.on, role = Role.Switch, onValueChange = sfw.set).testTag("sfw-filter-switch").heightIn(min = 56.dp).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(Icons.Outlined.VisibilityOff, null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(CoreRes.string.sfw_mode), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(CoreRes.string.sfw_filter_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(sfw.toggle.on, null)
        }
    }
}
