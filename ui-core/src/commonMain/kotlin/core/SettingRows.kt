package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The row a picked search result brings into view and flashes (the one written from [target]), or the [section] whose header a link lands on. */
@Stable
class SettingFocus {
    var target by mutableStateOf<Setting?>(null)
    var section by mutableStateOf<SettingsSection?>(null)
}

val LocalSettingFocus = staticCompositionLocalOf { SettingFocus() }

/**
 * The page a category opens inside itself (an extension's page, a list under Extensions). On one pane the app bar shows its [title] and takes its back arrow, so the page leaves its own out; on two panes the page draws both.
 * why: the app bar's Back would otherwise leave the whole category from a page one level down.
 */
@Stable
class InnerPage {
    var title by mutableStateOf<String?>(null)
    var back by mutableStateOf<(() -> Unit)?>(null)
    var inAppBar by mutableStateOf(false)
}

val LocalInnerPage = staticCompositionLocalOf<InnerPage?> { null }

/** [section]'s rows: under a header when the whole category is [shown] (null), alone when it is the one shown. */
@Composable
fun Section(section: SettingsSection, shown: SettingsSection?, content: @Composable () -> Unit) {
    if (shown != null && shown != section) return
    if (shown == null) {
        val focus = LocalSettingFocus.current
        val requester = remember { BringIntoViewRequester() }
        // why: a link that names this section (Navigator.openSettings) lands on its header, scrolled to the top of the page
        if (focus.section == section) {
            LaunchedEffect(section) {
                requester.bringIntoView(Rect(0f, 0f, 1f, LAND_HEIGHT))
                focus.section = null
            }
        }
        Box(Modifier.bringIntoViewRequester(requester)) {
            // why: a category with one section would only repeat the page's title
            if (section.named) SectionHeader(stringResource(section.title), GroupInset + Spacing.gutter, Setting.header(section)?.help?.let { stringResource(it) })
        }
    }
    SettingsGroup { content() }
}

// why: a rectangle taller than any page, so bringing it into view puts its top at the top of the page rather than its bottom at the bottom
private const val LAND_HEIGHT = 100_000f

private val LocalInGroup = staticCompositionLocalOf { false }
private val LocalGroupTiles = staticCompositionLocalOf<GroupTiles?> { null }

/** Where each tile of a [SettingsGroup] sits, so a tile knows whether it is the first, a middle one, the last or the only one. */
private class GroupTiles {
    val tops = mutableStateMapOf<Any, Float>()
}

/** Material's segmented shape: the group's outer corners large, the corners between tiles small; read when drawn, so it follows the tile's place. */
private class TileShape(val tiles: GroupTiles?, val key: Any, val outer: CornerBasedShape, val inner: CornerBasedShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val top = tiles?.tops?.get(key)
        val first = top != null && tiles.tops.values.none { it < top - 0.5f }
        val last = top != null && tiles.tops.values.none { it > top + 0.5f }
        val up = if (first) outer else inner
        val down = if (last) outer else inner
        return inner.copy(topStart = up.topStart, topEnd = up.topEnd, bottomStart = down.bottomStart, bottomEnd = down.bottomEnd).createOutline(size, layoutDirection, density)
    }
}

/** The segmented shape of this tile and the modifier that reports its place; outside a group a tile keeps the small corners and reports nothing. */
@Composable
private fun rememberTileShape(): Pair<Shape, Modifier> {
    val tiles = LocalGroupTiles.current
    val key = remember { Any() }
    val shapes = MaterialTheme.shapes
    val shape = remember(tiles, shapes) { TileShape(tiles, key, shapes.large, shapes.extraSmall) }
    if (tiles == null) return shapes.extraSmall to Modifier
    DisposableEffect(tiles, key) { onDispose { tiles.tops.remove(key) } }
    return shape to Modifier.onGloballyPositioned { tiles.tops[key] = it.positionInRoot().y }
}

// why: Android 16's settings (Material 3 Expressive segmented lists) put a group's rows in one rounded container, each row its own tile split by a 2dp gap
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).clip(MaterialTheme.shapes.large),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
) { CompositionLocalProvider(LocalInGroup provides true, LocalGroupTiles provides remember { GroupTiles() }) { content() } }

// why: the group clips the outer corners, so a tile rounds only its inner ones a little; outside a group a row stays flat
@Composable
fun Modifier.groupTile(): Modifier {
    if (!LocalInGroup.current) return this
    val (shape, place) = rememberTileShape()
    return fillMaxWidth().then(place).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer, shape)
}

val GroupInset = Spacing.lg

/** The scroll of the [SettingsPage] being drawn, so a page opened in place of its content can start at the top and give the place back; null outside one. */
val LocalPageScroll = staticCompositionLocalOf<ScrollState?> { null }

// why: controls that stretch across a 1400px window are hard to scan, so every settings page is one capped column, centred in the space it has
@Composable
fun SettingsPage(heading: String? = null, scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalPageScroll provides scroll) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        // why: the window's margin (16dp compact, 24dp from medium) is where a group's edge sits; a group already insets itself by GroupInset
        val inset = (LocalShell.current.window.windowMargin - GroupInset).coerceAtLeast(0.dp)
        Column(Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(start = inset, end = inset, top = Spacing.sm, bottom = Spacing.xl)) {
            if (heading != null) {
                Text(
                    heading,
                    Modifier.semantics { heading() }.padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.xs),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            content()
        }
    }
}

/** A row for something that is not a setting of its own (an item of a list, a status); a setting's row is written from its [Setting]. */
// why: the hint follows the title positionally at most of the 60 calls, which a modifier before it would break
@Suppress("ModifierParameter")
@Composable
fun SettingRow(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, null, modifier, onClick, enabled, leading, trailing, supportingContent = supporting)

/** The row of [setting], titled and hinted from it; [hint] replaces its hint, and [title] its title, where the row shows a value instead. */
// why: the hint follows the setting positionally at many calls, which a modifier before it would break
@Suppress("ModifierParameter")
@Composable
fun SettingRow(
    setting: Setting,
    hint: String? = settingHint(setting),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    title: String = stringResource(setting.title),
    supporting: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, setting, modifier, onClick, enabled, leading, trailing, supportingContent = supporting)

private class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit)

@Composable
fun settingHint(setting: Setting): String? = setting.hint?.let { stringResource(it) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowTile(
    title: String,
    hint: String?,
    setting: Setting?,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    enabled: Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: @Composable RowScope.() -> Unit,
    toggle: Toggle? = null,
    supportingContent: (@Composable () -> Unit)? = null,
) {
    val focus = LocalSettingFocus.current
    val target = focus.target
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val flashColor = MaterialTheme.colorScheme.primary
    // why: a picked search result lands on its row: scrolled into view, then a tint that fades
    if (target != null && target.id == setting?.id) {
        LaunchedEffect(target) {
            requester.bringIntoView()
            flash.snapTo(1f)
            delay(600)
            flash.animateTo(0f, tween(1_200))
            if (focus.target === target) focus.target = null
        }
    }
    val inGroup = LocalInGroup.current
    val (tileShape, place) = rememberTileShape()
    val base = if (inGroup) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
    val colors = ListItemDefaults.colors(containerColor = flashColor.copy(alpha = 0.28f * flash.value).compositeOver(base))
    // why: Material draws disabled content at 38% of its colour; a row with no click of its own has no enabled state to do it, and a switch row is static to Material
    val dim = if (enabled || onClick != null) Modifier else Modifier.alpha(0.38f)
    val headline: @Composable () -> Unit = {
        val help = setting?.help
        if (help == null) {
            Text(title)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false))
                HelpButton(title, stringResource(help), Modifier.padding(start = Spacing.xs))
            }
        }
    }
    val supporting: (@Composable () -> Unit)? = when {
        hint != null && supportingContent != null -> {
            val hintText = hint
            val extra = supportingContent
            {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(hintText)
                    extra()
                }
            }
        }

        supportingContent != null -> supportingContent

        hint != null -> {
            val hintText = hint
            { Text(hintText) }
        }

        else -> null
    }
    val trail: (@Composable () -> Unit)? = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) }
    val lead = leading
    val row = modifier.bringIntoViewRequester(requester).then(place).fillMaxWidth().then(dim)
    val padding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md)
    val segmented = ListItemDefaults.segmentedColors(containerColor = colors.containerColor)
    val shapes = ListItemDefaults.shapes(shape = tileShape)
    when {
        // why: Material's checked list item announces a checkbox, a settings switch row is a switch
        toggle != null -> ListItem(
            headline,
            row.then(if (inGroup) Modifier.clip(tileShape) else Modifier)
                .toggleable(toggle.checked, enabled, role = Role.Switch, onValueChange = toggle.onChange),
            supportingContent = supporting,
            leadingContent = lead,
            trailingContent = trail,
            colors = colors,
        )

        onClick != null && inGroup -> SegmentedListItem(onClick, shapes, row, enabled, colors = segmented, leadingContent = lead, trailingContent = trail, supportingContent = supporting, contentPadding = padding, content = headline)

        onClick != null -> ListItem(onClick, row, enabled, shapes = shapes, leadingContent = lead, trailingContent = trail, supportingContent = supporting, colors = colors, contentPadding = padding, content = headline)

        else -> ListItem(headline, row.then(if (inGroup) Modifier.clip(tileShape) else Modifier), supportingContent = supporting, leadingContent = lead, trailingContent = trail, colors = colors)
    }
}

// why: an icon button pads its glyph by 12dp, so it shifts out to put the glyph on the gutter, where a text button's edge sits
val TrailingIcon = Modifier.offset(x = Spacing.md)

@Composable
fun SettingNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = color)

/** A switch that is not a setting of its own (a field of a dialog or an editor). */
@Composable
fun SwitchRow(title: String, hint: String? = null, checked: Boolean, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null, supporting: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) = RowTile(title, hint, null, Modifier, null, enabled, leading, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange), supportingContent = supporting)

@Composable
fun SwitchRow(setting: Setting, checked: Boolean, enabled: Boolean = true, hint: String? = settingHint(setting), supporting: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) = RowTile(stringResource(setting.title), hint, setting, Modifier, null, enabled, null, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange), supportingContent = supporting)

/** The switch of a [setting] that carries a boolean [Setting.pref]: it shows the stored value from the first frame and writes it on a toggle. */
@Composable
fun SwitchRow(setting: Setting, prefs: PrefStore, enabled: Boolean = true, hint: String? = settingHint(setting), supporting: (@Composable () -> Unit)? = null) {
    val pref = rememberPref(prefs, setting.prefOf<Boolean>())
    SwitchRow(setting, pref.value, enabled, hint, supporting, onChange = pref::set)
}

/** The choice of a [setting] that carries a [Setting.pref] of type [T], among [options]. */
@Composable
fun <T> ChoiceRow(setting: Setting, prefs: PrefStore, options: List<Pair<T, String>>, enabled: Boolean = true, hint: String? = settingHint(setting)) {
    val pref = rememberPref(prefs, setting.prefOf<T>())
    ChoiceRow(setting, options, pref.value, enabled, hint, onPick = pref::set)
}

// why: Android's single-choice setting shows the current value as the row's status and offers the choices as radio buttons in a dialog; [hint] explains them there
@Composable
fun <T> ChoiceRow(setting: Setting, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, hint: String? = settingHint(setting), leading: (@Composable (T) -> Unit)? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) {
        ChoiceDialog(stringResource(setting.title), hint, options, selected, { open = false }, leading) {
            open = false
            onPick(it)
        }
    }
}

/** A choice that is not a setting of its own, one of a list of rows whose titles are computed. */
@Composable
fun <T> ChoiceRow(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, leading: (@Composable (T) -> Unit)? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) {
        ChoiceDialog(title, hint, options, selected, { open = false }, leading) {
            open = false
            onPick(it)
        }
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, onDismiss: () -> Unit, leading: (@Composable (T) -> Unit)?, onPick: (T) -> Unit) {
    // why: a long list opened at its top hides the current pick; two rows above it stay visible for context
    val list = rememberLazyListState((options.indexOfFirst { it.first == selected } - 2).coerceAtLeast(0))
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "choice-dialog",
        header = { if (hint != null) Text(hint, Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium) },
    ) {
        LazyColumn(Modifier.testTag("choice-list").selectableGroup(), list) {
            items(options) { (value, label) ->
                ListItem(
                    headlineContent = {
                        if (leading == null) {
                            Text(label)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                leading(value)
                                Text(label)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).selectable(value == selected, role = Role.RadioButton) { onPick(value) },
                    leadingContent = { RadioButton(value == selected, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

/** An action that is not a setting of its own, on an item of a list. */
@Composable
fun ActionRow(
    title: String,
    hint: String? = null,
    action: String,
    enabled: Boolean = true,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    onClick: () -> Unit,
) = SettingRow(title, hint) {
    if (secondary != null) TextButton(onSecondary, enabled = enabled) { Text(secondary) }
    OutlinedButton(onClick, enabled = enabled) { Text(action) }
}

@Composable
fun ActionRow(
    setting: Setting,
    action: String,
    enabled: Boolean = true,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    hint: String? = settingHint(setting),
    onClick: () -> Unit,
) = SettingRow(setting, hint) {
    if (secondary != null) TextButton(onSecondary, enabled = enabled) { Text(secondary) }
    OutlinedButton(onClick, enabled = enabled) { Text(action) }
}
