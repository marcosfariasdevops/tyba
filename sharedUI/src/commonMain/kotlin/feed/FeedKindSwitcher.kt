package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LeadingIconTab
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_all_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_automatic_as
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_automatic_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_label
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_automatic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's most prominent control (docs/ui.md): Material 3 primary tabs above the chips, one tab per kind. Up to four kinds from medium width use a
 * fixed row while every label fits its equal share on one line; five kinds, a compact width or a label that does not fit use a scrollable row that
 * keeps the selected tab in view (M3: "When a set of tabs cannot fit on screen, use scrollable tabs").
 * Every tab shows the kind's icon beside its label. The Automatic tab names what it resolved to ("Automatic · Comics", [resolved]) in its label,
 * and plain "Automatic" while that is All. The caller hides it while [kinds] is empty.
 */
@Composable
internal fun FeedKindSwitcher(kinds: List<FeedKind>, kind: FeedKind, resolved: FeedKind, compact: Boolean, onPick: (FeedKind) -> Unit) {
    val groupLabel = stringResource(Res.string.feed_kind_label)
    val selected = kinds.indexOf(kind).coerceAtLeast(0)
    val rowModifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs).selectableGroup().semantics { contentDescription = groupLabel }
    val labels = kinds.map { k -> if (k == FeedKind.AUTOMATIC && resolved.types.isNotEmpty()) stringResource(Res.string.feed_kind_automatic_as, stringResource(resolved.label)) else stringResource(k.label) }
    val tab: @Composable (Int, FeedKind) -> Unit = { i, k ->
        val label = labels[i]
        val description = when (k) {
            FeedKind.AUTOMATIC -> stringResource(Res.string.feed_kind_automatic_description)
            FeedKind.DYNAMIC -> stringResource(Res.string.feed_kind_all_description)
            else -> null
        }
        LeadingIconTab(
            selected = k == kind,
            onClick = { onPick(k) },
            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) },
            icon = { Icon(k.icon, null) },
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = label
                if (description != null) stateDescription = description
            },
            selectedContentColor = MaterialTheme.colorScheme.primary,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val margin = LocalGridMargin.current
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.titleSmall
        val density = LocalDensity.current
        val share = (maxWidth - margin * 2) / kinds.size.coerceAtLeast(1)
        val fits = remember(labels, style, share, compact, density, measurer) {
            kinds.size <= 4 && !compact && labels.all { label ->
                with(density) { measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toDp() } + LeadingIconTabChrome + FitSlack <= share
            }
        }
        if (fits) {
            PrimaryTabRow(selected, rowModifier.padding(horizontal = margin)) {
                kinds.forEachIndexed { i, k -> tab(i, k) }
            }
        } else {
            PrimaryScrollableTabRow(
                selected,
                rowModifier,
                minTabWidth = 0.dp,
                edgePadding = (margin - Spacing.md).coerceAtLeast(0.dp),
            ) {
                kinds.forEachIndexed { i, k -> tab(i, k) }
            }
        }
    }
}

// why: LeadingIconTab pads its content 16 dp on each side and puts 8 dp between the 24 dp icon and the label (Material 3 Tab.kt)
private val LeadingIconTabChrome = 16.dp + 24.dp + 8.dp + 16.dp

// why: the measured label and the row's integer share can round apart by a pixel, which would ellipsize a label that just fits
private val FitSlack = 1.dp

private val FeedKind.icon: ImageVector
    get() = when (this) {
        FeedKind.AUTOMATIC -> Icons.Outlined.Autorenew
        FeedKind.DYNAMIC -> Icons.Outlined.GridView
        FeedKind.VIDEOS -> Icons.Outlined.VideoLibrary
        FeedKind.COMICS -> Icons.AutoMirrored.Outlined.MenuBook
        FeedKind.MUSIC -> Icons.Outlined.LibraryMusic
    }

private val FeedKind.label: StringResource
    get() = when (this) {
        FeedKind.AUTOMATIC -> CoreRes.string.feed_kind_automatic
        FeedKind.DYNAMIC -> CoreRes.string.feed_kind_all
        FeedKind.VIDEOS -> CoreRes.string.feed_kind_videos
        FeedKind.COMICS -> CoreRes.string.feed_kind_comics
        FeedKind.MUSIC -> CoreRes.string.feed_kind_music
    }
