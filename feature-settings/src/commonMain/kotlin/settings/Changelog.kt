package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_latest
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_added
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_breaking
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_changed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_deprecated
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_fixed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_performance
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_removed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.changelog_type_security
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The kind of a change, in the order a release lists them. */
enum class ChangeType(val label: StringResource, val icon: ImageVector) {
    BREAKING(SettingsRes.string.changelog_type_breaking, Icons.Default.Warning),
    ADDED(SettingsRes.string.changelog_type_added, Icons.Default.Add),
    CHANGED(SettingsRes.string.changelog_type_changed, Icons.Default.Autorenew),
    PERFORMANCE(SettingsRes.string.changelog_type_performance, Icons.Default.Speed),
    FIXED(SettingsRes.string.changelog_type_fixed, Icons.Default.BugReport),
    REMOVED(SettingsRes.string.changelog_type_removed, Icons.Default.RemoveCircle),
    DEPRECATED(SettingsRes.string.changelog_type_deprecated, Icons.Default.Schedule),
    SECURITY(SettingsRes.string.changelog_type_security, Icons.Default.Security),
    OTHER(SettingsRes.string.changelog_type_other, Icons.Default.Info),
}

/** One line of a release: its [type], the part of the app it touches ([area], the `area:` prefix) and what changed. */
data class ChangeEntry(val type: ChangeType, val area: String?, val text: String)

/** One `## version - date` section of the changelog. */
data class ChangelogRelease(val version: String, val date: String?, val entries: List<ChangeEntry>)

/** The type a `### heading` names: Keep a Changelog's headings and the ones `scripts/release/tag.sh` writes (Features, Fixes, Breaking changes). */
fun changeType(heading: String): ChangeType = when (heading.trim().lowercase()) {
    "breaking changes", "breaking" -> ChangeType.BREAKING
    "added", "features", "feature", "feat" -> ChangeType.ADDED
    "changed", "changes", "refactor" -> ChangeType.CHANGED
    "performance", "perf" -> ChangeType.PERFORMANCE
    "fixed", "fixes", "fix", "bug fixes" -> ChangeType.FIXED
    "removed" -> ChangeType.REMOVED
    "deprecated" -> ChangeType.DEPRECATED
    "security" -> ChangeType.SECURITY
    else -> ChangeType.OTHER
}

private val CONVENTIONAL = Regex("""^(feat|fix|perf|refactor|revert|security)(?:\(([^)]+)\))?!?:\s+(.+)$""")

// why: areas are lower case (ui, extension-api), so a sentence that starts "Note: …" keeps its word
private val AREA = Regex("""^([a-z0-9][a-z0-9._/-]*):\s+(.+)$""")

/** An entry line without its `- `: a Conventional Commits header gives its own type and scope; otherwise the heading's type, and a leading `area:` is the area. */
fun parseEntry(line: String, heading: ChangeType): ChangeEntry {
    val text = line.replace("**", "").trim()
    CONVENTIONAL.matchEntire(text)?.let { m ->
        val (kind, scope, rest) = m.destructured
        return ChangeEntry(changeType(kind), scope.ifEmpty { null }, rest)
    }
    AREA.matchEntire(text)?.let { m -> return ChangeEntry(heading, m.groupValues[1], m.groupValues[2]) }
    return ChangeEntry(heading, null, text)
}

/**
 * Splits the changelog into its releases, newest first as written; text before the first `## ` heading is dropped.
 * why: the changelog is what scripts/release/changelog.sh builds from CHANGELOG.md and the release tag notes, so three line shapes (`## version - date`, `### type`, `- entry`) are all the Markdown it has
 */
fun parseChangelog(text: String): List<ChangelogRelease> {
    val releases = mutableListOf<ChangelogRelease>()
    var title: String? = null
    var type = ChangeType.OTHER
    val entries = mutableListOf<ChangeEntry>()
    fun close() {
        title?.let { t ->
            val version = t.substringBefore(" - ").trim()
            releases += ChangelogRelease(version, t.substringAfter(" - ", "").trim().ifEmpty { null }, entries.toList())
        }
    }
    for (line in text.lineSequence()) {
        when {
            line.startsWith("## ") -> {
                close()
                title = line.removePrefix("## ").trim()
                type = ChangeType.OTHER
                entries.clear()
            }

            title == null -> Unit

            line.startsWith("### ") -> type = changeType(line.removePrefix("### "))

            line.startsWith("- ") -> entries += parseEntry(line.removePrefix("- "), type)
        }
    }
    close()
    return releases
}

/** A run of an entry's text: plain, `code`, or a link to [url]. */
sealed interface Inline {
    val text: String

    data class Plain(override val text: String) : Inline

    data class Code(override val text: String) : Inline

    data class Link(override val text: String, val url: String) : Inline
}

private val INLINE = Regex("""`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)|(https?://[^\s)]*[^\s).,;:!?])""")

/** [text] split into plain runs, inline code and links (`[label](url)` or a bare URL). */
fun inlineRuns(text: String): List<Inline> {
    val runs = mutableListOf<Inline>()
    var at = 0
    INLINE.findAll(text).forEach { m ->
        if (m.range.first > at) runs += Inline.Plain(text.substring(at, m.range.first))
        val (code, label, url, bare) = m.destructured
        runs += when {
            code.isNotEmpty() -> Inline.Code(code)
            label.isNotEmpty() -> Inline.Link(label, url)
            else -> Inline.Link(bare, bare)
        }
        at = m.range.last + 1
    }
    if (at < text.length) runs += Inline.Plain(text.substring(at))
    return runs
}

/** The badge colours of each type: the container and the content on it. */
private fun ChangeType.colors(scheme: ColorScheme): Pair<Color, Color> = when (this) {
    ChangeType.BREAKING, ChangeType.SECURITY -> scheme.error to scheme.onError
    ChangeType.REMOVED -> scheme.errorContainer to scheme.onErrorContainer
    ChangeType.ADDED -> scheme.primaryContainer to scheme.onPrimaryContainer
    ChangeType.CHANGED -> scheme.secondaryContainer to scheme.onSecondaryContainer
    ChangeType.FIXED -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    ChangeType.PERFORMANCE -> scheme.surfaceContainerHighest to scheme.primary
    ChangeType.DEPRECATED, ChangeType.OTHER -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
}

/** Settings › About & diagnostics › What's new (docs/ui.md): a filter chip per type, then a card per release, the newest open. */
@Composable
fun ChangelogView(text: String) {
    val releases = remember(text) { parseChangelog(text) }
    val types = remember(releases) { ChangeType.entries.filter { t -> releases.any { r -> r.entries.any { it.type == t } } } }
    var picked by remember { mutableStateOf(emptySet<ChangeType>()) }
    // why: the chips read as one filter, a set of types; none picked shows every type
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.sm).testTag("changelog-filters"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        types.forEach { t ->
            val on = t in picked
            FilterChip(
                on,
                { picked = if (on) picked - t else picked + t },
                { Text(stringResource(t.label)) },
                Modifier.testTag("changelog-filter-${t.name}"),
                leadingIcon = { Icon(t.icon, null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    }
    releases.forEachIndexed { index, release ->
        val entries = release.entries.filter { picked.isEmpty() || it.type in picked }
        if (entries.isNotEmpty() || picked.isEmpty()) ReleaseCard(release, entries, newest = index == 0)
    }
}

@Composable
private fun ReleaseCard(release: ChangelogRelease, entries: List<ChangeEntry>, newest: Boolean) {
    var open by rememberSaveable(release.version) { mutableStateOf(newest) }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).testTag("changelog-${release.version}"),
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = release.version, role = Role.Button) { open = !open }.padding(horizontal = TileInset, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(Modifier.weight(1f)) {
                Text(release.version, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                release.date?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (newest) Pill(stringResource(SettingsRes.string.changelog_latest), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = TileInset, end = TileInset, bottom = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ChangeType.entries.forEach { type ->
                    val ofType = entries.filter { it.type == type }
                    if (ofType.isNotEmpty()) {
                        val (container, content) = type.colors(MaterialTheme.colorScheme)
                        Pill("${stringResource(type.label)} · ${ofType.size}", container, content, Modifier.padding(top = Spacing.xs), type.icon)
                        ofType.forEach { EntryRow(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String, container: Color, content: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) = Surface(modifier, shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
    Row(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EntryRow(entry: ChangeEntry) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
    entry.area?.let { area ->
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
            Text(area, Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
    Text(entryText(entry.text), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun entryText(text: String): AnnotatedString {
    val uri = LocalUriHandler.current
    val code = SpanStyle(fontFamily = FontFamily.Monospace, background = MaterialTheme.colorScheme.surfaceContainerHighest)
    val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    return remember(text, code, link, uri) {
        buildAnnotatedString {
            inlineRuns(text).forEach { run ->
                when (run) {
                    is Inline.Plain -> append(run.text)
                    is Inline.Code -> withStyle(code) { append(run.text) }
                    is Inline.Link -> withLink(LinkAnnotation.Clickable(run.url, link) { uri.openWeb(run.url) }) { append(run.text) }
                }
            }
        }
    }
}
