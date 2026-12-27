package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_add
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_remove
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_enter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_exit
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_info
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_previous_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalWindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The width of the window; a reader covers all of it. */
@Composable
@ReadOnlyComposable
internal fun readerWidth(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

/** Whether the bars float over the page as pills; on a compact window they are docked to its edges. */
@Composable
@ReadOnlyComposable
internal fun barsFloat(): Boolean = paneSizeClass(readerWidth()).atLeastMedium

/** Whether a floating top bar has room for every action as a button, with [beside] taken by an open panel; the desktop window's own buttons take some of a medium one. */
@Composable
@ReadOnlyComposable
private fun barHoldsActions(beside: Dp): Boolean = paneSizeClass(readerWidth() - beside).let { it.atLeastExpanded || (it.atLeastMedium && LocalWindowControls.current == null) }

/** What the bottom bar takes from the window's bottom edge, its margin included. */
@Composable
@ReadOnlyComposable
internal fun bottomBarSpace(): Dp = if (barsFloat()) FLOATING_BAR + Spacing.lg else DOCKED_BAR

/** An action of a reader's top bar: a button, or a row of its More options. [menuOnly]: a row even when it is the only one. */
internal class ReaderAction(val label: String, val icon: ImageVector, val onClick: () -> Unit, val tag: String? = null, val menuOnly: Boolean = false)

@Composable
internal fun infoAction(onInfo: () -> Unit) = ReaderAction(stringResource(ReaderRes.string.reader_info), Icons.Outlined.Info, onInfo, "reader-info-open")

@Composable
internal fun watchAction(onWatch: () -> Unit) = ReaderAction(stringResource(CoreRes.string.watch_together), Icons.Default.Group, onWatch, menuOnly = true)

@Composable
internal fun fullscreenAction(fullscreen: Boolean, onFullscreen: () -> Unit, tag: String) = ReaderAction(
    stringResource(if (fullscreen) ReaderRes.string.reader_fullscreen_exit else ReaderRes.string.reader_fullscreen_enter),
    if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
    onFullscreen,
    tag,
)

/**
 * The end of a reader's top bar: [often] as buttons where the bar has room for them, and the [rest] in More options, which takes [often] too on a
 * narrow bar. A menu of a single row is that button instead, unless the row is [ReaderAction.menuOnly]. [beside] is what an open panel takes from the bar.
 */
@Composable
internal fun ReaderActions(often: List<ReaderAction>, rest: List<ReaderAction>, beside: Dp) {
    val roomy = barHoldsActions(beside)
    if (roomy) often.forEach { it.Button() }
    val rows = if (roomy) rest else often + rest
    val only = rows.singleOrNull()?.takeIf { !it.menuOnly }
    when {
        rows.isEmpty() -> Unit

        only != null -> only.Button()

        else -> OverflowAction { close ->
            rows.forEach { row ->
                OverflowItem(row.label, row.icon) {
                    close()
                    row.onClick()
                }
            }
        }
    }
}

@Composable
private fun ReaderAction.Button() = IconAction(icon, label, onClick, if (tag == null) Modifier else Modifier.testTag(tag))

/** The bookmark of the page being read, on or off. */
@Composable
internal fun BookmarkToggle(bookmarked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(if (bookmarked) ReaderRes.string.reader_bookmark_remove else ReaderRes.string.reader_bookmark_add)
    Tip(label, TooltipAnchorPosition.Below) {
        IconToggleButton(bookmarked, { onToggle() }, modifier) { Icon(if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, label) }
    }
}

/**
 * The top bar of both readers (docs/reader.md): Back, the work's [title] over the [subtitle], and [actions]. From a medium window it is a pill over the page,
 * which also holds the desktop window's buttons; on a compact one it is docked to the top edge. It is opaque, so it reads the same over any page.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderTopBar(
    title: String,
    subtitle: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    together: WatchControls = WatchControls.None,
    actions: @Composable RowScope.() -> Unit,
) {
    val back = @Composable { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(ReaderRes.string.reader_close), onClose) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (barsFloat()) {
            val controls = LocalWindowControls.current
            val pill = @Composable {
                HorizontalFloatingToolbar(true, Modifier.fillMaxWidth().keepsPointer(), contentPadding = PaddingValues(horizontal = Spacing.sm), expandedShadowElevation = BAR_SHADOW) {
                    // why: the toolbar puts its content at its top edge, which shows once large text makes the title taller than the buttons
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        back()
                        BarTitle(title, subtitle, Modifier.weight(1f).padding(horizontal = Spacing.sm))
                        actions()
                        controls?.let { WindowButtons(it) }
                    }
                }
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = Spacing.lg).padding(top = Spacing.lg)) {
                if (controls == null) pill() else controls.DragArea(Modifier.fillMaxWidth()) { pill() }
            }
        } else {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = BAR_SHADOW) {
                Column {
                    WindowButtonStrip()
                    TopAppBar(
                        title = { BarTitle(title, subtitle) },
                        navigationIcon = back,
                        actions = actions,
                        expandedHeight = dockedTopBarHeight(),
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                }
            }
        }
        WatchSessionChip(together)
    }
}

/**
 * Keeps taps and the wheel over a floating bar off the page under it, as Material's Surface does for the docked ones: a toolbar takes no pointer input of
 * its own, so what misses its buttons would reach the page. It consumes nothing, so the window's drag area around the bar still gets the drag.
 */
private fun Modifier.keepsPointer(): Modifier = pointerInput(Unit) {}

/** The docked top bar's height: [DOCKED_TOP_BAR], or more when enlarged text needs it. */
// why: Material's bar has a fixed height, which would cut the second line at a large font scale
@Composable
@ReadOnlyComposable
private fun dockedTopBarHeight(): Dp = with(LocalDensity.current) {
    MaterialTheme.typography.titleMedium.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp() + Spacing.sm
}.coerceAtLeast(DOCKED_TOP_BAR)

@Composable
private fun BarTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) = Column(modifier) {
    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    if (subtitle != null) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The way to a reader's settings: its [icon] and [label]. */
internal class ReaderSettingsButton(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The bottom bar of both readers: the [previous] and [next] chapter, [contents] where the reader has them, the [settings], and the [progress] in between; a
 * pill from a medium window, two rows docked to the bottom edge on a compact one. [rtl] swaps the chapter buttons, as the pages turn that way.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderBottomBar(
    rtl: Boolean,
    previous: (() -> Unit)?,
    next: (() -> Unit)?,
    settings: ReaderSettingsButton,
    contents: ReaderAction?,
    modifier: Modifier = Modifier,
    progress: @Composable RowScope.() -> Unit,
) {
    val insets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    // why: right to left, the next chapter lies to the left, as the slider and the tap zones have it
    val left = @Composable { ChapterStep(Icons.Default.SkipPrevious, if (rtl) next else previous, isNext = rtl) }
    val right = @Composable { ChapterStep(Icons.Default.SkipNext, if (rtl) previous else next, isNext = !rtl) }
    if (barsFloat()) {
        Box(modifier.windowInsetsPadding(insets).padding(Spacing.lg)) {
            HorizontalFloatingToolbar(true, Modifier.widthIn(max = FLOATING_BAR_WIDTH).fillMaxWidth().heightIn(min = FLOATING_BAR).keepsPointer(), contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.xl), expandedShadowElevation = BAR_SHADOW) {
                contents?.Button()
                left()
                Row(Modifier.weight(1f).padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically, content = progress)
                right()
                Tip(settings.label) {
                    FilledTonalIconButton(settings.onClick, IconButtonDefaults.shapes(), Modifier.padding(start = Spacing.xl).size(Sizes.touchTarget)) { Icon(settings.icon, settings.label) }
                }
            }
        }
    } else {
        val shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0))
        Surface(modifier.fillMaxWidth(), shape, MaterialTheme.colorScheme.surfaceContainer, shadowElevation = BAR_SHADOW) {
            Column(Modifier.windowInsetsPadding(insets).padding(top = Spacing.sm, bottom = Spacing.md), Arrangement.spacedBy(Spacing.xs)) {
                Row(Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget).padding(horizontal = Spacing.xl), verticalAlignment = Alignment.CenterVertically, content = progress)
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), Arrangement.SpaceBetween) {
                    left()
                    contents?.Button()
                    IconAction(settings.icon, settings.label, settings.onClick)
                    right()
                }
            }
        }
    }
}

/** A chapter button, disabled where there is no such chapter ([onClick] null). */
@Composable
private fun ChapterStep(icon: ImageVector, onClick: (() -> Unit)?, isNext: Boolean) = IconAction(icon, stringResource(if (isNext) ReaderRes.string.reader_next_chapter else ReaderRes.string.reader_previous_chapter), { onClick?.invoke() }, enabled = onClick != null)

/** The way to a list of the chapters. */
internal fun contentsAction(label: String, onClick: () -> Unit) = ReaderAction(label, Icons.AutoMirrored.Filled.List, onClick)

/**
 * The slider of both readers, over 0 to [max], with no gap around its thumb and no marks on its track. Letting go calls [onSeek] with the whole value nearest
 * to where it stopped; until then [before] and [after], the text around it, get that value. [tag] names the slider in tests. [rtl] runs it all from the right.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RowScope.ReaderSlider(
    value: Int,
    max: Int,
    steps: Int,
    rtl: Boolean,
    onSeek: (Int) -> Unit,
    label: @Composable (Int) -> String,
    tag: String,
    before: @Composable (Int) -> Unit = {},
    after: @Composable (Int) -> Unit = {},
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val interactions = remember { MutableInteractionSource() }
    val enabled = max > 0
    val shown = dragging?.roundToInt() ?: value
    val description = label(shown)
    // why: the inactive track keeps clear of secondaryContainer, which is the primary colour itself in high contrast and would hide the progress
    val colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    // why: right to left, the start of the chapter is on the right, so the slider and its numbers run that way too
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            before(shown)
            Slider(
                value = dragging ?: value.toFloat(),
                onValueChange = { dragging = it },
                modifier = Modifier.testTag(tag).weight(1f).semantics { contentDescription = description },
                enabled = enabled,
                onValueChangeFinished = {
                    dragging?.let { onSeek(it.roundToInt()) }
                    dragging = null
                },
                colors = colors,
                interactionSource = interactions,
                steps = steps,
                thumb = { SliderDefaults.Thumb(interactions, colors = colors, enabled = enabled, thumbSize = ThumbSize) },
                track = {
                    SliderDefaults.Track(
                        it,
                        Modifier.height(TRACK_HEIGHT),
                        enabled,
                        colors,
                        drawStopIndicator = null,
                        drawTick = { _, _ -> },
                        thumbTrackGapSize = 0.dp,
                        trackInsideCornerSize = 0.dp,
                    )
                },
                valueRange = 0f..max.coerceAtLeast(1).toFloat(),
            )
            after(shown)
        }
    }
}

/** The lift of the bars over the page, which gives them an edge over a page of their own colour. */
internal val BAR_SHADOW = 3.dp

private val FLOATING_BAR = 80.dp
private val FLOATING_BAR_WIDTH = 800.dp
private val DOCKED_BAR = 120.dp
private val DOCKED_TOP_BAR = 72.dp
private val TRACK_HEIGHT = 8.dp
private val ThumbSize = DpSize(4.dp, 32.dp)
