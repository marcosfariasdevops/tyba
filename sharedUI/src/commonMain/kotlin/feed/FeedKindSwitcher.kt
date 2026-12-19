package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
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
 * The Feed's most prominent control (docs/ui.md): one connected button group above the chips, its buttons a radio group. On a compact width only
 * the selected button keeps its label, each icon still carrying its kind's name as its description; from medium every button shows icon and label.
 * The Automatic button names what it resolved to ("Automatic · Comics", [resolved]) in its label, description and tooltip, and plain "Automatic"
 * while that is All. The caller hides it while [kinds] is empty.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedKindSwitcher(kinds: List<FeedKind>, kind: FeedKind, resolved: FeedKind, compact: Boolean, onPick: (FeedKind) -> Unit) {
    val groupLabel = stringResource(Res.string.feed_kind_label)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs).selectableGroup()
            .semantics { contentDescription = groupLabel },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        kinds.forEachIndexed { i, k ->
            val on = k == kind
            val label = if (k == FeedKind.AUTOMATIC && resolved.types.isNotEmpty()) stringResource(Res.string.feed_kind_automatic_as, stringResource(resolved.label)) else stringResource(k.label)
            val description = when (k) {
                FeedKind.AUTOMATIC -> stringResource(Res.string.feed_kind_automatic_description)
                FeedKind.DYNAMIC -> stringResource(Res.string.feed_kind_all_description)
                else -> null
            }
            // why: on a compact width the labelled button takes the width its label needs and the icon-only ones share the rest, so the label
            // is never cut; from medium every button shares the width alike
            val width = if (compact && on) Modifier else Modifier.weight(1f)
            val fill = if (compact && on) Modifier else Modifier.fillMaxWidth()
            // why: one radio button per kind, so the group reads as a single choice and each icon-only button still says its name
            // why: a compact icon-only button names itself in a tooltip, as the media buttons do; the weight sits on a Box around it, since
            // TooltipBox does not pass a Row's weight on to its anchor
            Box(width) {
                Tip(label, show = compact && !on) {
                    ToggleButton(
                        on,
                        { onPick(k) },
                        fill.clearAndSetSemantics {
                            role = Role.RadioButton
                            selected = on
                            contentDescription = label
                            if (description != null) stateDescription = description
                            onClick {
                                onPick(k)
                                true
                            }
                        },
                        shapes = when {
                            kinds.size == 1 -> ToggleButtonDefaults.shapes()
                            i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            i == kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                    ) {
                        Icon(k.icon, null, Modifier.size(ButtonDefaults.IconSize))
                        if (!compact || on) {
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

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
