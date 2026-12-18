package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_flags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_more_flags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_watched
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
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The item menu's Languages section: one row per translation of [entry], opening the one picked, with a check on those [statuses] (a
 * ViewModel's `ItemStatusUseCase`) has watched or read.
 */
@Composable
fun ColumnScope.EntryLanguagesSection(entry: EntryTranslations, source: String, comic: Boolean, statuses: ItemStatuses, onDismiss: () -> Unit, onOpen: (PlayItem) -> Unit) {
    Text(
        stringResource(CoreRes.string.langrows_languages),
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
                { Icon(Icons.Default.Check, stringResource(if (comic) CoreRes.string.langrows_read else CoreRes.string.langrows_watched)) }
            } else {
                null
            },
            enabled = t.unavailable == null,
        )
    }
}
