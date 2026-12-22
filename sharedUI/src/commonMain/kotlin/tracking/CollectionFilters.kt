package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.CollectionFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.MediaChip
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_filter_status
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_filter_tag
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import org.jetbrains.compose.resources.stringResource

/** What the chips over a list offer: only what has something to choose, or what is picked already. */
@Immutable
internal class FilterOffers(val statuses: List<TrackStatus>, val tags: List<String>, val families: List<FeedKind>) {
    val any: Boolean get() = statuses.isNotEmpty() || tags.isNotEmpty() || families.isNotEmpty()
}

/** The [FilterOffers] of [list], which holds [works], while [filter] narrows it; a list of one status or one tag does not offer that part. */
internal fun filterOffers(list: CollectionList, works: List<TrackedWork>, filter: CollectionFilter): FilterOffers {
    val statuses = TrackStatus.entries.filter { s -> s == filter.status || works.any { it.status == s } }
    val families = FeedKind.entries.filter { k -> works.any { it.family == k } }
    return FilterOffers(
        statuses = statuses.takeIf { list.status == null && (it.size >= 2 || filter.status != null) }.orEmpty(),
        tags = if (list.tag == null) (trackTags(works) + listOfNotNull(filter.tag)).distinct() else emptyList(),
        families = families.takeIf { it.size >= 2 }.orEmpty(),
    )
}

/** The collection's chips (docs/ui.md): the status and the tag as menus, then the media families the list holds. [type] words the statuses. */
@Composable
internal fun CollectionFilters(
    offers: FilterOffers,
    filter: CollectionFilter,
    type: ContentType?,
    onStatus: (TrackStatus?) -> Unit,
    onTag: (String?) -> Unit,
    onFamily: (FeedKind?) -> Unit,
) {
    val row = rememberScrollState()
    HorizontalScrollFrame(row) {
        Row(Modifier.horizontalScroll(row).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (offers.statuses.isNotEmpty()) {
                MenuChip(stringResource(Res.string.tracking_filter_status), filter.status, offers.statuses, "collection-status", { it.name }, { trackStatusLabel(it, type) }, { it.icon }, onStatus)
            }
            if (offers.tags.isNotEmpty()) {
                MenuChip(stringResource(Res.string.tracking_filter_tag), filter.tag, offers.tags, "collection-tag", { it }, { it }, { Icons.AutoMirrored.Outlined.Label }, onTag)
            }
            if (offers.families.isNotEmpty()) {
                MediaChip(stringResource(CoreRes.string.common_all), filter.family == null, "collection-media-all") { onFamily(null) }
                offers.families.forEach { k -> MediaChip(stringResource(k.label), k == filter.family, "collection-media-${k.name}") { onFamily(k) } }
            }
        }
    }
}

/** A filter with a value to pick from a menu: the chip reads [name] until one is [picked], then the value's own name. */
@Composable
private fun <T : Any> MenuChip(name: String, picked: T?, values: List<T>, tag: String, key: (T) -> String, label: @Composable (T) -> String, icon: (T) -> ImageVector, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun choice(text: String, value: T?, choiceTag: String) = DropdownMenuItem(
        { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        {
            open = false
            onPick(value)
        },
        Modifier.testTag(choiceTag),
        leadingIcon = if (value == null) {
            null
        } else {
            { Icon(icon(value), null) }
        },
        trailingIcon = if (value == picked) {
            { Icon(Icons.Default.Check, null) }
        } else {
            null
        },
    )
    Box {
        FilterChip(
            picked != null,
            { open = true },
            { Text(picked?.let { label(it) } ?: name, Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            Modifier.testTag(tag),
            leadingIcon = if (picked == null) {
                null
            } else {
                { Icon(icon(picked), null, Modifier.size(FilterChipDefaults.IconSize)) }
            },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(open, { open = false }) {
            choice(stringResource(CoreRes.string.common_all), null, "$tag-all")
            values.forEach { v -> choice(label(v), v, "$tag-${key(v)}") }
        }
    }
}
