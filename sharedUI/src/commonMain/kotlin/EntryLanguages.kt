package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.langrows_flags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.langrows_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.langrows_more_flags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.langrows_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.langrows_watched
import org.jetbrains.compose.resources.stringResource

/** The flags of an entry's languages, the first [max] and then "+N". */
@Composable
internal fun LanguageFlags(tags: List<String>, modifier: Modifier = Modifier, max: Int = 3) {
    val description = stringResource(Res.string.langrows_flags, tags.joinToString(", ") { languageName(it) })
    Row(
        modifier.semantics { contentDescription = description }.testTag("entry-flags"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tags.take(max).forEach { LanguageFlag(it) }
        if (tags.size > max) {
            Text(
                stringResource(Res.string.langrows_more_flags, tags.size - max),
                Modifier.testTag("entry-flags-more"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** [EntryLanguagesSection] that reads each translation's status itself; a screen on a ViewModel takes the form with the [ItemStatuses]. */
@Composable
internal fun ColumnScope.EntryLanguagesSection(entry: EntryTranslations, source: String, comic: Boolean, onDismiss: () -> Unit, onOpen: (PlayItem) -> Unit) {
    val library = LocalPlayerUi.current.library
    val statuses = entry.translations.associate { t ->
        t.id to remember(library, source, t.id) { library.history.status(source, t.id) }.collectAsState(library.history.statusNow(source, t.id)).value
    }
    EntryLanguagesSection(entry, source, comic, ItemStatuses(statuses.mapKeys { (id, _) -> "$source/$id" }), onDismiss, onOpen)
}

/**
 * The item menu's Languages section: one row per translation of [entry], opening the one picked, with a check on those [statuses] (a
 * ViewModel's `ItemStatusUseCase`) has watched or read.
 */
@Composable
internal fun ColumnScope.EntryLanguagesSection(entry: EntryTranslations, source: String, comic: Boolean, statuses: ItemStatuses, onDismiss: () -> Unit, onOpen: (PlayItem) -> Unit) {
    Text(
        stringResource(Res.string.langrows_languages),
        Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    entry.translations.forEach { t ->
        val status = remember(statuses, source, t.id) { statuses.of(t.toPlayItem(source)).status }
        val label = listOfNotNull(t.language?.let(::languageName), t.group).joinToString(" · ").ifEmpty { t.title }
        DropdownMenuItem(
            text = { Text(label) },
            onClick = {
                onDismiss()
                onOpen(t.toPlayItem(source))
            },
            modifier = Modifier.testTag("entry-language-${t.id}").semantics { selected = t.id == entry.shown.id },
            leadingIcon = { LanguageFlag(t.language, height = 16.dp) },
            trailingIcon = if (status.watched) {
                { Icon(Icons.Default.Check, stringResource(if (comic) Res.string.langrows_read else Res.string.langrows_watched)) }
            } else {
                null
            },
            enabled = t.unavailable == null,
        )
    }
}
