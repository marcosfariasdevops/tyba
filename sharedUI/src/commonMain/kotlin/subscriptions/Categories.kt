package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import org.jetbrains.compose.resources.stringResource

// why: feed sections are named by each extension ("Trending", "Most viewed", "Live now"); the ones that are content categories ("Music", "Gaming") reuse the category icons
private val sectionIcons = listOf(
    Icons.AutoMirrored.Outlined.TrendingUp to setOf("trending"),
    Icons.Outlined.Whatshot to setOf("popular", "hot", "top"),
    Icons.Outlined.Schedule to setOf("recent", "new", "latest"),
    Icons.Outlined.Visibility to setOf("viewed", "views"),
    Icons.Outlined.LiveTv to setOf("live"),
    Icons.Outlined.Place to setOf("local"),
)

internal fun feedSectionIcon(title: String): ImageVector {
    val words = title.lowercase().split(Regex("[^\\p{L}]+")).toSet()
    return sectionIcons.firstOrNull { (_, w) -> w.any { it in words } }?.first ?: categoryIcon(title)
}

@Composable
internal fun CategoryChip(category: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = FilterChip(
    selected,
    onClick,
    { Text(categoryLabelOrSourceName(category)) },
    modifier = modifier,
    leadingIcon = { Icon(categoryIcon(category), null, Modifier.size(18.dp)) },
)

/** Category chips (callers pass them most used first) as the row segment that collapses first. */
internal fun categorySegment(
    categories: List<String>,
    picked: Set<String>,
    title: String,
    onInspect: ((String) -> Unit)? = null,
    onToggle: (String) -> Unit,
) = ChipSegment(
    categories.map { c ->
        RowChip("cat/$c", c in picked) {
            val inspectLabel = stringResource(CoreRes.string.groups_channels)
            val mod = if (onInspect == null) Modifier else Modifier.chipInspectable("cat/$c", inspectLabel) { onInspect(c) }
            CategoryChip(c, c in picked, mod) { onToggle(c) }
        }
    },
    collapseRank = 0,
    title = title,
    divider = true,
)
