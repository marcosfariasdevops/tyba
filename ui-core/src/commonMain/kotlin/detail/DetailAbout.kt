package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_show_less
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_show_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_about_work
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_library_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_my_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_details
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import org.jetbrains.compose.resources.stringResource

/**
 * The About of a detail page (docs/ui.md): the synopsis with its links, each joined object's own, the facts with the source's genres or tags, the user's
 * library entry and own tags, and the way to the source. A part with nothing in it has no heading, and what is known only by name is plain text: only what
 * opens something looks like a control. With [titled] the synopsis has the About heading and the facts follow it, for where no tab names it; one about the
 * object's work names that work instead. [DetailPage] draws it; the player's details can draw it alone.
 * With [related] the works like the object's in other formats follow the synopsis, for where they have no section of their own.
 *
 * With [cards] (a page's supporting pane) the descriptions are one card, collapsed until asked, and the facts with what follows them another.
 *
 * It reads the content gate itself and draws nothing for a hidden or blurred object, whose synopsis, tags and facts would tell what it is.
 */
@Composable
fun DetailAboutContent(model: DetailModel, titled: Boolean, modifier: Modifier = Modifier, maxWidth: Dp = Sizes.textMax, cards: Boolean = false, related: Boolean = true) {
    val about = model.about ?: return
    if (model.identity.visibility() != ContentVisibility.SHOW) return
    val synopsis = about.synopsis?.takeIf { it.text.isNotBlank() }
    val parts = about.parts.filter { it.synopsis.text.isNotBlank() }
    val style = if (titled) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
    val facts = factsOf(model.identity, about)
    val described = synopsis != null || parts.isNotEmpty()
    val listed = facts.isNotEmpty() || about.libraryEntry != null || about.myTags.isNotEmpty() || about.onOpenSource != null
    // why: a line of text past about 60 characters is hard to follow, so a wide page keeps a column; a pane the user resizes passes its own
    Column(modifier.widthIn(max = maxWidth).padding(bottom = Spacing.lg).testTag("detail-about"), verticalArrangement = Arrangement.spacedBy(if (cards) Spacing.sm else 0.dp)) {
        if (described) {
            AboutBlock(cards, "detail-about-card") {
                synopsis?.let { s ->
                    if (s.work != null) {
                        SectionHeader(stringResource(CoreRes.string.detail_about_work, s.work), inset = 0.dp)
                    } else if (titled) {
                        SectionHeader(stringResource(CoreRes.string.about_title), inset = 0.dp)
                    }
                    Synopsis(s, style, "detail-synopsis", cards)
                }
                parts.forEach { p ->
                    SectionHeader(p.title, inset = 0.dp)
                    Synopsis(p.synopsis, style, "detail-part", cards)
                }
            }
        }
        val works = related && model.related.isNotEmpty()
        if (works) DetailRelatedSection(model)
        if (listed) {
            AboutBlock(cards, "detail-facts-card") {
                if (facts.isNotEmpty()) {
                    // why: right under the object's own words the facts are part of its About; after another's they would read as facts of that one
                    if (titled && synopsis != null && synopsis.work == null && parts.isEmpty() && !works) {
                        Spacer(Modifier.height(Spacing.md))
                    } else {
                        SectionHeader(stringResource(CoreRes.string.error_details), inset = 0.dp)
                    }
                    facts.forEach {
                        if (cards && it.kind == about.tagKind && it.values.all { tag -> tag.onOpen != null }) {
                            TagChips(it)
                        } else if (it.kind == DetailFactKind.SOURCE && about.onOpenSource != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { FactRow(it) }
                                // why: the button is as tall as a target and the row stays as tall as its neighbours, so the facts keep one spacing
                                Box(Modifier.height(RowHeight).wrapContentHeight(unbounded = true)) {
                                    IconAction(Icons.AutoMirrored.Filled.OpenInNew, stringResource(CoreRes.string.feed_open_in_browser), about.onOpenSource)
                                }
                            }
                        } else {
                            FactRow(it)
                        }
                    }
                }
                about.libraryEntry?.let { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SectionHeader(stringResource(CoreRes.string.detail_library_entry), inset = 0.dp) }
                        about.editEntry?.let { IconAction(it.icon, it.label, it.onClick) }
                    }
                    entry()
                }
                if (about.myTags.isNotEmpty()) {
                    SectionHeader(stringResource(CoreRes.string.detail_my_tags), inset = 0.dp)
                    Text(about.myTags.joinToString(", "), Modifier.padding(vertical = Spacing.xs), style = MaterialTheme.typography.bodyMedium)
                }
                about.onOpenSource?.takeIf { facts.none { it.kind == DetailFactKind.SOURCE } }?.let { open ->
                    Row(Modifier.padding(top = Spacing.lg)) { HeaderButton(Icons.AutoMirrored.Filled.OpenInNew, stringResource(CoreRes.string.feed_open_in_browser), open) }
                }
            }
        }
    }
}

/** [content] as it is in a column, or with [cards] on a card of its own, tagged [tag]. */
@Composable
private fun AboutBlock(cards: Boolean, tag: String, content: @Composable ColumnScope.() -> Unit) {
    if (!cards) return Column(content = content)
    Surface(Modifier.fillMaxWidth().testTag(tag), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), content = content)
    }
}

/** The source's genres or tags as chips, each opening its own, under no label: what they are is plain from their words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChips(line: FactLine) {
    val label = stringResource(line.kind.label)
    FlowRow(Modifier.fillMaxWidth().semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        line.values.forEach { SuggestionChip(it.onOpen ?: {}, { Text(it.name) }) }
    }
}

/** The description's lines in a card before Show more. */
private const val COLLAPSED_LINES = 4

@Composable
private fun Synopsis(s: DetailSynopsis, style: TextStyle, tag: String, collapses: Boolean) {
    var expanded by rememberSaveable(s.text) { mutableStateOf(false) }
    var long by remember(s.text) { mutableStateOf(false) }
    LinkedText(
        s.text, s.context, s.links, s.menu, s.onPlay, Modifier.padding(top = Spacing.xs).testTag(tag),
        style = style, current = s.current, onSeek = s.onSeek,
        maxLines = if (collapses && !expanded) COLLAPSED_LINES else Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (collapses) long = if (expanded) it.lineCount > COLLAPSED_LINES else it.hasVisualOverflow },
    )
    if (long) TextButton({ expanded = !expanded }) { Text(stringResource(if (expanded) CoreRes.string.channel_show_less else CoreRes.string.channel_show_more)) }
}

/** One row of the facts: what of [values] opens something is a control of its own, and what does not between two of those is one text. */
private class FactLine(val kind: DetailFactKind, val values: List<DetailTag>) {
    constructor(kind: DetailFactKind, value: String?) : this(kind, listOf(DetailTag(value.orEmpty())))

    constructor(fact: DetailFact) : this(fact.kind, fact.values)
}

/** What [identity] states about itself and [about]'s own facts, which win over it, in the order of [DetailFactKind]. */
@Composable
private fun factsOf(identity: DetailIdentity, about: DetailAbout): List<FactLine> {
    val own = listOf(
        FactLine(DetailFactKind.ORIGINAL_TITLE, identity.originalTitle?.takeIf { it != identity.title }),
        FactLine(DetailFactKind.CREATOR, identity.creators.map { DetailTag(it.name, it.onOpen) }),
        FactLine(DetailFactKind.TYPE, identity.type?.let { stringResource(typeLabel(it)) }),
        FactLine(DetailFactKind.YEAR, identity.year?.toString()),
        FactLine(DetailFactKind.STATUS, identity.status?.let { stringResource(it.label) }),
        FactLine(DetailFactKind.RATING, identity.rating?.let { stringResource(it.label) }),
        FactLine(DetailFactKind.SOURCE, identity.sourceName),
        FactLine(about.tagKind, about.tags),
    )
    val given = about.facts.map { it.kind }
    return (about.facts.map(::FactLine) + own.filter { it.kind !in given })
        .map { line -> FactLine(line.kind, line.values.filter { it.name.isNotBlank() }) }
        .filter { it.values.isNotEmpty() }
        .sortedBy { it.kind }
}

/** The labels' column, which grows with the text up to what leaves a phone room for the values. */
private val LabelWidth = 104.sp
private val LabelMax = 136.dp
private val RowHeight = 28.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactRow(line: FactLine) {
    val parts = line.values.fold(emptyList<List<DetailTag>>()) { parts, v ->
        val before = parts.lastOrNull()
        if (v.onOpen == null && before != null && before.last().onOpen == null) parts.dropLast(1) + listOf(before + v) else parts + listOf(listOf(v))
    }
    val plain = line.values.all { it.onOpen == null }
    val height = if (plain) RowHeight else Sizes.touchTarget
    val label = with(LocalDensity.current) { LabelWidth.toDp() }.coerceAtMost(LabelMax)
    val text = MaterialTheme.typography.bodyMedium
    val value = text.copy(fontWeight = FontWeight.Medium)
    val cell = Modifier.heightIn(min = height).wrapContentHeight()
    // why: label and value are one stop for a screen reader; what opens something stays a button of its own beside its label
    Row(Modifier.fillMaxWidth().then(if (plain) Modifier.semantics(mergeDescendants = true) {} else Modifier)) {
        Text(stringResource(line.kind.label), cell.width(label).padding(end = Spacing.sm), style = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.weight(1f)) {
            parts.forEachIndexed { i, part ->
                val onOpen = part.first().onOpen
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        part.joinToString(", ") { it.name },
                        // why: a long text beside its comma wraps instead of pushing it out
                        Modifier.weight(1f, fill = false).then(if (onOpen == null) cell else Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onOpen).then(cell).widthIn(min = Sizes.touchTarget)),
                        style = value,
                        color = if (onOpen == null) Color.Unspecified else MaterialTheme.colorScheme.primary,
                    )
                    if (i < parts.lastIndex) Text(", ", Modifier.clearAndSetSemantics {}, style = value)
                }
            }
        }
    }
}
