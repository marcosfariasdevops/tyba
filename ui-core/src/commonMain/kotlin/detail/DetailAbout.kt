package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_about_work
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_library_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_my_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_details
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import org.jetbrains.compose.resources.stringResource

/**
 * The About of a detail page (docs/ui.md): the synopsis with its links, each joined object's own, the facts, the source's tags, the user's library entry and own tags, and
 * the way to the source. A part with nothing in it has no heading, and what is known only by name is plain text: only what opens something looks
 * like a control. With [titled] the synopsis has the About heading, for where no tab names it; one about the object's work names that work instead. [DetailPage] draws it; the player's details can draw it alone.
 *
 * It reads the content gate itself and draws nothing for a hidden or blurred object, whose synopsis, tags and facts would tell what it is.
 */
@Composable
fun DetailAboutContent(model: DetailModel, titled: Boolean, modifier: Modifier = Modifier) {
    val about = model.about ?: return
    if (model.identity.visibility() != ContentVisibility.SHOW) return
    // why: a line of text past about 60 characters is hard to follow, so a wide page keeps a column
    Column(modifier.widthIn(max = Sizes.textMax).padding(bottom = Spacing.lg).testTag("detail-about")) {
        about.synopsis?.takeIf { it.text.isNotBlank() }?.let { s ->
            if (s.work != null) {
                SectionHeader(stringResource(CoreRes.string.detail_about_work, s.work), inset = 0.dp)
            } else if (titled) {
                SectionHeader(stringResource(CoreRes.string.about_title), inset = 0.dp)
            }
            Synopsis(s, "detail-synopsis")
        }
        about.parts.filter { it.synopsis.text.isNotBlank() }.forEach { p ->
            SectionHeader(p.title, inset = 0.dp)
            Synopsis(p.synopsis, "detail-part")
        }
        val facts = factsOf(model.identity, about)
        if (facts.isNotEmpty()) {
            SectionHeader(stringResource(CoreRes.string.error_details), inset = 0.dp)
            facts.forEach { FactRow(it) }
        }
        if (about.tags.isNotEmpty()) {
            SectionHeader(stringResource(CoreRes.string.detail_tags), inset = 0.dp)
            SourceTags(about.tags)
        }
        about.libraryEntry?.let { entry ->
            SectionHeader(stringResource(CoreRes.string.detail_library_entry), inset = 0.dp)
            entry()
        }
        if (about.myTags.isNotEmpty()) {
            SectionHeader(stringResource(CoreRes.string.detail_my_tags), inset = 0.dp)
            Names(about.myTags)
        }
        about.onOpenSource?.let { open ->
            Row(Modifier.padding(top = Spacing.lg)) { HeaderButton(Icons.AutoMirrored.Filled.OpenInNew, stringResource(CoreRes.string.feed_open_in_browser), open) }
        }
    }
}

@Composable
private fun Synopsis(s: DetailSynopsis, tag: String) = LinkedText(
    s.text, s.context, s.links, s.menu, s.onPlay, Modifier.padding(top = Spacing.sm).testTag(tag),
    style = MaterialTheme.typography.bodyLarge, current = s.current, onSeek = s.onSeek,
)

/** What [identity] states about itself and [about]'s own facts, which win over it, in the order of [DetailFactKind]. */
@Composable
private fun factsOf(identity: DetailIdentity, about: DetailAbout): List<DetailFact> {
    val own = listOf(
        DetailFactKind.ORIGINAL_TITLE to identity.originalTitle?.takeIf { it != identity.title },
        DetailFactKind.CREATOR to identity.creators.joinToString(", ") { it.name },
        DetailFactKind.TYPE to identity.type?.let { stringResource(typeLabel(it)) },
        DetailFactKind.YEAR to identity.year?.toString(),
        DetailFactKind.STATUS to identity.status?.let { stringResource(it.label) },
        DetailFactKind.RATING to identity.rating?.let { stringResource(it.label) },
        DetailFactKind.SOURCE to identity.sourceName,
    )
    val given = about.facts.map { it.kind }
    return (about.facts + own.filter { it.first !in given }.map { (kind, value) -> DetailFact(kind, value.orEmpty()) })
        .filter { it.value.isNotBlank() }
        .sortedBy { it.kind }
}

@Composable
private fun FactRow(fact: DetailFact) {
    val open = fact.onOpen
    // why: label and value are one stop for a screen reader; a row that opens something merges them as a button
    val row = if (open == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(role = Role.Button, onClick = open).minimumInteractiveComponentSize()
    Row(
        Modifier.fillMaxWidth().then(row).padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(fact.kind.label), Modifier.weight(2f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(fact.value, Modifier.weight(3f), style = MaterialTheme.typography.bodyMedium, color = if (open == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceTags(tags: List<DetailTag>) {
    val (open, named) = tags.partition { it.onOpen != null }
    if (open.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { open.forEach { t -> t.onOpen?.let { AssistChip(it, { Text(t.name) }) } } }
    }
    if (named.isNotEmpty()) Names(named.map { it.name })
}

@Composable
private fun Names(names: List<String>) = Text(names.joinToString(", "), Modifier.padding(vertical = Spacing.xs), style = MaterialTheme.typography.bodyMedium)
