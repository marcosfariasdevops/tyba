package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NextSteps
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_library_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_library_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_restore_backup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_search_explore
import org.jetbrains.compose.resources.stringResource

/** The empty Library's page over every work (docs/library.md): a search in Browse, or a backup to restore. */
@Composable
internal fun LibraryFirstRun() {
    val (search, restore) = libraryNextSteps()
    EmptyState(LibrarySection.WORKS.icon, stringResource(Res.string.empty_library_title), stringResource(Res.string.empty_library_body), search, restore)
}

/** [LibraryFirstRun] as a card among the sections of a one-pane window. */
@Composable
internal fun LibraryFirstRunCard(modifier: Modifier = Modifier) {
    val (search, restore) = libraryNextSteps()
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(LibrarySection.WORKS.icon, null, Modifier.size(Sizes.emptyIcon), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(Res.string.empty_library_title), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                stringResource(Res.string.empty_library_body),
                Modifier.padding(top = Spacing.xs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            NextSteps(search, restore, Modifier.padding(top = Spacing.md))
        }
    }
}

@Composable
private fun libraryNextSteps(): Pair<EmptyAction, EmptyAction> {
    val nav = LocalShell.current.nav
    return EmptyAction(stringResource(Res.string.empty_search_explore), Icons.Default.Search, nav::showSearch) to
        EmptyAction(stringResource(Res.string.empty_restore_backup)) { nav.openSettings(SettingsSection.BACKUP) }
}
