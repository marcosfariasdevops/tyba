package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_related
import org.jetbrains.compose.resources.stringResource

/** The page's work in another format ([type]), as a card that opens it: its [title] for a screen reader, its [poster] from [source] and a [line] on where the user is in it. */
@Immutable
class DetailRelatedWork(val title: String, val type: ContentType, val poster: String?, val source: String, val line: String?, val onOpen: () -> Unit)

/** The works related to [model]'s under their heading, two beside each other; nothing without any or on a page the content gate blurs. */
@Composable
fun DetailRelatedSection(model: DetailModel, modifier: Modifier = Modifier) {
    if (model.related.isEmpty() || model.identity.visibility() != ContentVisibility.SHOW) return
    Column(modifier.fillMaxWidth().testTag("detail-related"), Arrangement.spacedBy(Spacing.sm)) {
        SectionHeader(stringResource(CoreRes.string.work_related), inset = 0.dp)
        model.related.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                pair.forEach { RelatedCard(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RelatedCard(work: DetailRelatedWork, modifier: Modifier) {
    val type = stringResource(typeLabel(work.type))
    val name = listOfNotNull(type, work.title, work.line).joinToString(", ")
    Surface(work.onOpen, modifier.semantics { contentDescription = name }.testTag("related-${work.source}"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.heightIn(min = 80.dp).padding(Spacing.sm), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            val shape = cardShape(work.type, ItemKind.SERIES)
            Thumbnail(listOfNotNull(work.poster), work.type, Modifier.width(COVER), shape = MaterialTheme.shapes.small, aspect = shape.aspect, itemSource = work.source, decorative = true, blurred = LocalContentGate.current.visibility(work.source, null) != ContentVisibility.SHOW, typeBadge = false)
            Column(Modifier.weight(1f)) {
                Text(type, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                work.line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

private val COVER = 42.dp
