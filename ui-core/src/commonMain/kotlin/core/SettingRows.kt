package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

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

/** [section]'s rows in one [SettingsGroup]: under a header when the whole category is [shown] (null), alone when it is the one shown. */
@Composable
fun Section(section: SettingsSection, shown: SettingsSection?, content: @Composable () -> Unit) {
    if (shown != null && shown != section) return
    SectionStart(section, shown)
    SettingsGroup { content() }
}

/** A [Section] that draws its own groups. */
@Composable
fun OpenSection(section: SettingsSection, shown: SettingsSection?, content: @Composable () -> Unit) {
    if (shown != null && shown != section) return
    SectionStart(section, shown)
    content()
}

/** What stands over the rows of [section], and where a link that names it lands. */
@Composable
private fun SectionStart(section: SettingsSection, shown: SettingsSection?) {
    val headed = shown == null && section.named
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
        val entry = Setting.header(section)
        val scope = Setting.scopeOf(section)
        // why: an entry titled as its section has no row, so a search hit on it lands here
        Box(Modifier.bringIntoViewRequester(requester).then(if (entry == null) Modifier else Modifier.landsOn(entry))) {
            // why: a category with one section would only repeat the page's title
            if (headed) SectionHeader(stringResource(section.title), GroupInset, entry?.help?.let { stringResource(it) }, trailing = if (scope == null) null else ({ ScopeLabel(scope) }))
        }
    }
    if (!headed) SectionScopeLine(section)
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
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberTileShape(): Pair<Shape, Modifier> {
    val tiles = LocalGroupTiles.current
    val key = remember { Any() }
    val shapes = MaterialTheme.shapes
    val shape = remember(tiles, shapes) { TileShape(tiles, key, shapes.largeIncreased, shapes.extraSmall) }
    if (tiles == null) return shapes.extraSmall to Modifier
    DisposableEffect(tiles, key) { onDispose { tiles.tops.remove(key) } }
    return shape to Modifier.onGloballyPositioned { tiles.tops[key] = it.positionInRoot().y }
}

// why: Android 16's settings (Material 3 Expressive segmented lists) put a group's rows in one rounded container, each row its own tile split by a 2dp gap
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).clip(MaterialTheme.shapes.largeIncreased),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
) { CompositionLocalProvider(LocalInGroup provides true) { SegmentedTiles { content() } } }

/** Lets each tile of [content] know its place in the group, for [rememberTileShape]. */
@Composable
internal fun SegmentedTiles(content: @Composable () -> Unit) = CompositionLocalProvider(LocalGroupTiles provides remember { GroupTiles() }, content = content)

// why: the group clips the outer corners, so a tile rounds only its inner ones a little; outside a group a row stays flat
@Composable
fun Modifier.groupTile(): Modifier {
    if (!LocalInGroup.current) return this
    val (shape, place) = rememberTileShape()
    return fillMaxWidth().then(place).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer, shape)
}

/** The shapes of row [index] of the [count] rows of a list in tiles. */
// why: Material gives a list of one its small corners, as if it had neighbours
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun segmentShapes(index: Int, count: Int): ListItemShapes = if (count == 1) ListItemDefaults.shapes(shape = MaterialTheme.shapes.large) else ListItemDefaults.segmentedShapes(index, count)

/** How far a [SettingsGroup] sits from its page's edge, and with it the headers over the groups. */
val GroupInset = Spacing.lg

/** How far a tile's content sits from the edge of its group, whose corners are as round. */
val TileInset = 20.dp

/** The scroll of the [SettingsPage] being drawn, so a page opened in place of its content can start at the top and give the place back; null outside one. */
val LocalPageScroll = staticCompositionLocalOf<ScrollState?> { null }

// why: controls that stretch across a 1400px window are hard to scan, so every settings page is one capped column, centred in the space it has
@Composable
fun SettingsPage(heading: String? = null, scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalPageScroll provides scroll) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        // why: the window's margin (16dp compact, 24dp from medium) is where a group's edge sits; a group already insets itself by GroupInset
        val margin = LocalShell.current.window.windowMargin
        val inset = (margin - GroupInset).coerceAtLeast(0.dp)
        Column(Modifier.widthIn(max = Sizes.formMax + margin * 2).fillMaxWidth().padding(start = inset, end = inset, top = Spacing.sm, bottom = Spacing.xl)) {
            if (heading != null) {
                Text(
                    heading,
                    Modifier.semantics { heading() }.padding(start = GroupInset, end = GroupInset, top = Spacing.md, bottom = Spacing.sm),
                    style = pageTitleStyle(),
                )
            }
            content()
        }
    }
}

/** The title of a settings page on two panes, and of a page opened inside it. */
@Composable
@ReadOnlyComposable
internal fun pageTitleStyle(): TextStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold)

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
    titleColor: Color = Color.Unspecified,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, null, modifier, onClick, enabled, leading, trailing, supportingContent = supporting, titleColor = titleColor)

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
    titleColor: Color = Color.Unspecified,
) {
    val landing = rememberLanding(setting)
    val flashColor = MaterialTheme.colorScheme.primary
    val inGroup = LocalInGroup.current
    val (tileShape, place) = rememberTileShape()
    val base = if (inGroup) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
    val colors = ListItemDefaults.colors(containerColor = flashColor.copy(alpha = landing.tint).compositeOver(base))
    // why: Material draws disabled content at 38% of its colour; a row with no click of its own has no enabled state to do it, and a switch row is static to Material
    // why: always the same layer, since a tile whose alpha layer goes away when its row is turned on is drawn without its background
    val dim = Modifier.graphicsLayer { alpha = if (enabled || onClick != null) 1f else 0.38f }
    val headline: @Composable () -> Unit = {
        val help = setting?.help
        if (help == null) {
            Text(title, color = titleColor, fontWeight = FontWeight.Medium)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Medium)
                HelpButton(title, stringResource(help), Modifier.padding(start = Spacing.xs))
            }
        }
    }
    val lines = buildList<@Composable () -> Unit> {
        if (hint != null) add { Text(hint, style = MaterialTheme.typography.bodySmall) }
        if (supportingContent != null) add(supportingContent)
        // why: the section's header says its settings sync, so only a row that does not says so
        if (setting?.staysHere == true) add { ScopeLabel(PrefScope.DEVICE) }
    }
    val supporting: (@Composable () -> Unit)? = when (lines.size) {
        0 -> null
        1 -> lines.single()
        else -> ({ Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) { lines.forEach { it() } } })
    }
    val trail: (@Composable () -> Unit)? = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) }
    val lead = leading
    val row = modifier.then(landing.modifier).then(place).fillMaxWidth()
    val padding = PaddingValues(horizontal = if (inGroup) TileInset else Spacing.gutter, vertical = if (inGroup) Spacing.lg else Spacing.md)
    // why: Material gives a disabled tile the surface's own colour, on which it is no tile
    val segmented = ListItemDefaults.segmentedColors(containerColor = colors.containerColor, disabledContainerColor = colors.containerColor)
    val shapes = ListItemDefaults.shapes(shape = tileShape)
    // why: Material's list item with no click of its own insets its content by a fixed 16dp, so the tile is drawn around it and adds the rest
    val tile = if (inGroup) Modifier.clip(tileShape).background(colors.containerColor) else Modifier
    val rest = if (inGroup) Modifier.padding(horizontal = TileInset - Spacing.lg) else Modifier
    val still = if (inGroup) ListItemDefaults.colors(containerColor = Color.Transparent) else colors
    when {
        // why: Material's checked list item announces a checkbox, a settings switch row is a switch
        toggle != null -> ListItem(
            headline,
            row.then(tile).then(dim).toggleable(toggle.checked, enabled, role = Role.Switch, onValueChange = toggle.onChange).then(rest),
            supportingContent = supporting,
            leadingContent = lead,
            trailingContent = trail,
            colors = still,
        )

        onClick != null && inGroup -> SegmentedListItem(onClick, shapes, row, enabled, colors = segmented, leadingContent = lead, trailingContent = trail, supportingContent = supporting, contentPadding = padding, content = headline)

        onClick != null -> ListItem(onClick, row, enabled, shapes = shapes, leadingContent = lead, trailingContent = trail, supportingContent = supporting, colors = colors, contentPadding = padding, content = headline)

        else -> ListItem(headline, row.then(tile).then(dim).then(rest), supportingContent = supporting, leadingContent = lead, trailingContent = trail, colors = still)
    }
}

/** The chevron at the end of a row that opens a page or a dialog. */
// why: the whole row opens it; the chevron only says so
@Composable
fun OpensIcon() = Icon(Icons.Default.ChevronRight, null)

// why: an icon button pads its glyph by 12dp, so it shifts out to put the glyph on the gutter, where a text button's edge sits
val TrailingIcon = Modifier.offset(x = Spacing.md)

@Composable
fun SettingNote(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, modifier.groupTile().padding(horizontal = if (LocalInGroup.current) TileInset else GroupInset, vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = color)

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

/** The choice of a [setting] that carries a [Setting.pref] of type [T], among [options]; the row says the one picked, or [status] of it where that says more. */
@Composable
fun <T> ChoiceRow(setting: Setting, prefs: PrefStore, options: List<Pair<T, String>>, enabled: Boolean = true, hint: String? = settingHint(setting), status: (@Composable (T) -> String?)? = null) {
    val pref = rememberPref(prefs, setting.prefOf<T>())
    ChoiceRow(setting, options, pref.value, enabled, hint, status = status?.invoke(pref.value), onPick = pref::set)
}

// why: Android's single-choice setting shows the current value as the row's status and offers the choices as radio buttons in a dialog; [hint] explains them there
@Composable
fun <T> ChoiceRow(setting: Setting, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, hint: String? = settingHint(setting), leading: (@Composable (T) -> Unit)? = null, status: String? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, status ?: options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled) { OpensIcon() }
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
    SettingRow(title, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled) { OpensIcon() }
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
