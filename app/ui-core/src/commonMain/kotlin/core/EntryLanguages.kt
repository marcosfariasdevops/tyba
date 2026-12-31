package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_listen_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_read_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_versions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_watch_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_flags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_more_flags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_watched
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The flags of an entry's languages, the first [max] and then "+N". */
@Composable
fun LanguageFlags(tags: List<String>, modifier: Modifier = Modifier, max: Int = 3) {
    val description = stringResource(CoreRes.string.langrows_flags, tags.joinToString(", ") { languageName(it) })
    Row(
        modifier.semantics { contentDescription = description }.testTag("entry-flags"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tags.take(max).forEach { LanguageFlag(it) }
        if (tags.size > max) {
            Text(
                stringResource(CoreRes.string.langrows_more_flags, tags.size - max),
                Modifier.testTag("entry-flags-more"),
                style = MaterialTheme.typography.labelMedium,
                color = quietTone(),
            )
        }
    }
}

/**
 * The item menu's "Read in", or "Watch in" and "Listen in" by type: the releases of [entry] behind a submenu, each by its language and group, opening the one
 * picked. A check marks the one a tap on the entry opens, and the words say which ones [statuses] (a ViewModel's `ItemStatusUseCase`) has as read or watched.
 */
@Composable
fun ColumnScope.EntryLanguagesSection(entry: EntryTranslations, source: String, comic: Boolean, statuses: ItemStatuses, onDismiss: () -> Unit, onOpen: (PlayItem) -> Unit) {
    val label = when {
        comic -> CoreRes.string.item_menu_read_in
        entry.shown.type.squareArt -> CoreRes.string.item_menu_listen_in
        else -> CoreRes.string.item_menu_watch_in
    }
    val finished = stringResource(if (comic) CoreRes.string.langrows_read else CoreRes.string.langrows_watched)
    val count = entry.translations.size
    Submenu(stringResource(label), Icons.Default.Language, MenuDefaults.leadingItemShape, Modifier.testTag("entry-languages"), pluralStringResource(CoreRes.plurals.item_menu_versions, count, count)) {
        entry.translations.forEachIndexed { i, t ->
            val done = remember(statuses, source, t.id) { statuses.status(source, t.id).watched }
            val language = t.language?.takeIf(String::isNotBlank)?.let { languageName(it) }
            val shown = t.id == entry.shown.id
            MenuItem(
                language ?: t.group ?: t.title,
                icon = null,
                MenuDefaults.itemShape(i, count).shape,
                Modifier.testTag("entry-language-${t.id}").semantics { selected = shown },
                enabled = t.unavailable == null,
                detail = listOfNotNull(t.group.takeIf { language != null }, finished.takeIf { done }).joinToString(" · ").ifEmpty { null },
                trailing = if (shown) ({ Icon(Icons.Default.Check, null, Modifier.size(MenuDefaults.TrailingIconSize)) }) else null,
            ) {
                onDismiss()
                onOpen(t.toPlayItem(source))
            }
        }
    }
}
