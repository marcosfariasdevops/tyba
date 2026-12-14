package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_current
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_min
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_query
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_unlink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal fun trackerName(service: TrackerService): String = if (service == TrackerService.ANILIST) "AniList" else "MyAnimeList"

private const val MAL_MIN_QUERY = 3

/** What the tracker link dialog does, handed down from a ViewModel: `TrackingRepository`'s `searchTracker`, `link` and `unlink`. */
@Stable
internal class TrackerLinkEvents(
    val search: suspend (service: TrackerService, query: String, comic: Boolean) -> List<TrackerMatch>,
    val link: suspend (work: TrackedWork, service: TrackerService, id: String) -> Unit,
    val unlink: suspend (work: TrackedWork, service: TrackerService) -> Unit,
)

/** [TrackerLinkDialog] over [library]'s trackers; a screen on a ViewModel takes the form with [TrackerLinkEvents]. */
@Composable
internal fun TrackerLinkDialog(library: Library, work: TrackedWork, service: TrackerService, wide: Boolean = dialogFits(), onDismiss: () -> Unit) {
    val linked = remember(library, work) { library.tracking.links(work.source, work.seriesId) }.collectAsState(emptyMap()).value[service]
    val events = remember(library) { library.tracking.let { TrackerLinkEvents(it::searchTracker, it::link, it::unlink) } }
    TrackerLinkDialog(work, service, linked, events, wide, onDismiss)
}

/** Links [work] to an entry on [service], or unlinks the one it has ([linked], the entry's id there, null for none). */
// why: ADR 0006 and docs/library.md: nothing is sent until the user taps Search with the title they confirmed, and a link needs a picked result.
@Composable
internal fun TrackerLinkDialog(work: TrackedWork, service: TrackerService, linked: String?, events: TrackerLinkEvents, wide: Boolean = dialogFits(), onDismiss: () -> Unit) {
    AdaptiveDialog(onDismiss, wide, tag = "tracker-link-dialog") { padding -> LinkBody(work, service, linked, events, onDismiss, padding) }
}

@Composable
private fun LinkBody(work: TrackedWork, service: TrackerService, current: String?, events: TrackerLinkEvents, onDismiss: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val name = trackerName(service)
    var query by remember { mutableStateOf(work.title) }
    var results by remember { mutableStateOf<List<TrackerMatch>?>(null) }
    var selected by remember { mutableStateOf<TrackerMatch?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val tooShort = service == TrackerService.MAL && query.trim().length < MAL_MIN_QUERY
    Column(modifier) {
        Text(stringResource(Res.string.tracker_link_title, name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (current != null) {
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.tracker_link_current, current), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton({ scope.launch { events.unlink(work, service) } }, Modifier.testTag("tracker-unlink")) { Text(stringResource(Res.string.tracker_unlink)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.weight(1f).testTag("tracker-query"),
                label = { Text(stringResource(Res.string.tracker_link_query)) },
                supportingText = { Text(stringResource(if (tooShort) Res.string.tracker_link_min else Res.string.tracker_link_privacy)) },
                singleLine = true,
            )
            OutlinedButton(
                {
                    searching = true
                    failed = false
                    selected = null
                    scope.launch {
                        try {
                            results = events.search(service, query.trim(), work.type == ContentType.COMIC)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            searching = false
                        }
                    }
                },
                Modifier.testTag("tracker-search"),
                enabled = !searching && query.isNotBlank() && !tooShort,
            ) { Text(stringResource(Res.string.tracker_link_search)) }
        }
        when {
            searching -> Box(Modifier.fillMaxWidth().padding(Spacing.md), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(32.dp)) }

            failed -> Note(stringResource(Res.string.tracker_link_failed))

            results?.isEmpty() == true -> Note(stringResource(Res.string.tracker_link_none))

            else -> results?.let { found ->
                LazyColumn(Modifier.weight(1f, fill = false).padding(top = Spacing.sm)) {
                    items(found, key = { it.id }) { m -> MatchRow(m, m.id == selected?.id) { selected = m } }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.md), horizontalArrangement = Arrangement.End) {
            TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            Button(
                {
                    val m = selected ?: return@Button
                    scope.launch {
                        events.link(work, service, m.id)
                        onDismiss()
                    }
                },
                Modifier.testTag("tracker-link-confirm"),
                enabled = selected != null,
            ) { Text(stringResource(Res.string.tracker_link_confirm)) }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun MatchRow(m: TrackerMatch, on: Boolean, onClick: () -> Unit) {
    val detail = listOfNotNull(m.year?.toString(), m.format, m.total?.toString()).joinToString(" · ")
    ListItem(
        { Text(m.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        Modifier.testTag("tracker-result").clip(MaterialTheme.shapes.medium).selectable(selected = on, role = Role.RadioButton, onClick = onClick),
        supportingContent = { Text(listOfNotNull(m.alternative, detail.ifEmpty { null }).joinToString("\n"), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            // why: the cover goes through Coil and the data saver may block it, so the box stays as the placeholder
            Box(Modifier.size(width = 40.dp, height = 56.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                m.cover?.let { AsyncImage(it, null, Modifier.size(width = 40.dp, height = 56.dp), contentScale = ContentScale.Crop) }
            }
        },
        colors = ListItemDefaults.colors(containerColor = if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent),
    )
}
