package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.film_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_title
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** What the editor of a film does: stores the edited row, asks before the film is taken out or takes that back, takes it out, and closes. */
internal class FilmEditEvents(val save: (TrackedWork) -> Unit, val askToRemove: (Boolean) -> Unit, val remove: (TrackedWork) -> Unit, val close: () -> Unit)

/**
 * The library editor of a film and the question before it is taken out (docs/ui.md), which a series has on its page. [state] is what [gate] leaves of the collection, so
 * the editor of a film it hides closes, and one it blurs is not named. [lists] are the user's.
 */
@Composable
internal fun FilmDialogs(state: TrackingUiState, lists: List<WorkList>, gate: ContentGate, events: FilmEditEvents) {
    val editing = state.editing ?: return
    val film = state.rows?.firstOrNull { SubKey(it.source, it.seriesId) == editing.film } ?: return
    val blurred = state.visibility(gate, film) == ContentVisibility.BLUR
    val today = remember { Clock.System.todayIn(systemTimeZone()).toString() }
    LibraryDialog(
        film,
        scale = state.scaleOf(film.type),
        today = today,
        tags = lists.filter { it.kind == WorkListKind.HAND }.map { it.name },
        onSave = events.save,
        onRemove = { events.askToRemove(true) },
        onDismiss = events.close,
        masked = blurred,
    )
    if (editing.removing) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_remove_title, if (blurred) film.title.masked() else film.title),
            text = stringResource(Res.string.film_remove_body),
            confirmLabel = stringResource(Res.string.tracking_remove),
            destructive = true,
            onConfirm = { events.remove(film) },
            onDismiss = { events.askToRemove(false) },
        )
    }
}
