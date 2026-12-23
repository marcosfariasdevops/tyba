package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.nativeLanguageName
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_needs_setup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The type's [sources] as a scrolling row of cards above the shelves, each opening the source's page ([onOpen]). */
@Composable
internal fun SourceCards(sources: List<CatalogSource>, env: ShelfEnv, onOpen: (String) -> Unit) {
    val margin = LocalGridMargin.current
    val texts = LocalExtensionTexts.current
    val gap = shelfGap()
    val width = sourceCardWidth(sources.size, env.width - margin * 2, gap, shelfGrowth())
    val label = stringResource(Res.string.browse_sources)
    val rowState = rememberLazyListState()
    HorizontalScrollFrame(rowState) {
        // why: the space over the cards is theirs and not the type chips', so the loading bar between the two runs through it and not over the cards
        val padding = PaddingValues(start = margin, top = Spacing.sm, end = margin, bottom = Spacing.xs)
        // why: the cards say what they are to the eye; a screen reader hears the row's name before the first one
        LazyRow(Modifier.semantics { contentDescription = label }, rowState, padding, horizontalArrangement = Arrangement.spacedBy(gap)) {
            items(sources, key = { it.key }) { s ->
                SourceCard(s, env.names[s.key] ?: texts.of(parseSourceKey(s.key).first, s.key), env.icons[s.key], env.languages[s.key].orEmpty(), Modifier.width(width)) { onOpen(s.key) }
            }
        }
    }
}

@Composable
private fun SourceCard(source: CatalogSource, name: String, icon: ByteArray?, languages: List<String>, modifier: Modifier, onClick: () -> Unit) = Surface(
    onClick,
    modifier.testTag("source-card-${source.key}").contrastOutline(MaterialTheme.shapes.large).semantics { role = Role.Button },
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Row(Modifier.heightIn(min = 72.dp).padding(Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        ExtensionIcon(name, icon, 48.dp)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sourceLine(source, languages)?.let { (line, color) -> Text(line, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** What a source's card says under its name: why it shows nothing, else the languages it publishes in, else how many sections it has; null while that is not known. */
@Composable
private fun sourceLine(source: CatalogSource, languages: List<String>): Pair<String, Color>? {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = remember(languages) { sourceLanguages(languages) }
    val sections = source.sections
    return when {
        source.needsSetup -> stringResource(Res.string.browse_source_needs_setup) to MaterialTheme.colorScheme.primary
        source.error != null -> stringResource(Res.string.browse_source_unavailable) to MaterialTheme.colorScheme.error
        spoken.size > NAMED_LANGUAGES -> pluralStringResource(Res.plurals.browse_languages, spoken.size, spoken.size) to quiet
        spoken.isNotEmpty() -> spoken.joinToString(", ") to quiet
        sections != null -> pluralStringResource(Res.plurals.browse_sections, sections.size, sections.size) to quiet
        else -> null
    }
}

/** The languages of [tags] by the name each has for itself, a language once however many of its regions are listed; a tag that names none is left out. */
internal fun sourceLanguages(tags: List<String>): List<String> = tags.map { it.substringBefore('-').substringBefore('_').lowercase() }.mapNotNull(::nativeLanguageName).distinct()

/** How many languages a source's card has room to name. */
private const val NAMED_LANGUAGES = 2

private val SOURCE_CARD = 220.dp

/** The width of [count] source cards in [room]: as wide as the columns of 220dp or more that fill the line while they all fit in it ([growth] for a larger font), else each keeps that width and the row scrolls. */
internal fun sourceCardWidth(count: Int, room: Dp, gap: Dp, growth: Float = 1f): Dp {
    val least = SOURCE_CARD * growth
    val filling = fitWidth(room, least, gap) ?: return least.coerceAtMost(room.coerceAtLeast(0.dp))
    val fits = filling * count + gap * (count - 1) <= room + 0.5.dp
    return if (fits) filling else least
}
