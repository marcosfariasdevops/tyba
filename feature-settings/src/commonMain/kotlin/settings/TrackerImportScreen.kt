package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_account
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_again
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_connect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_connect_again
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_connect_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_connect_id
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_connect_sends
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_file
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_file_anilist
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_file_free
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_file_mal
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_next
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_reading
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_signed_out
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_lists_use_file
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_works
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_connect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_signed_in
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_waiting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.hasListFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** What the person can do from each step of the dialog of [TrackerImportScreen]. */
private class ListsActions(val fromAccount: (TrackerService) -> Unit, val connect: (TrackerService) -> Unit, val useFile: () -> Unit)

/**
 * The dialog that imports the lists of a tracking service (docs/backup.md), from [FileImports.askLists] to what was read, which goes to [imports] as an opened
 * file does. [onFile] asks for a file, and [onClientId] leads to where the person's own Client ID of a service is entered (ADR 0005).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackerImportScreen(imports: FileImports, onFile: () -> Unit, onClientId: (TrackerService) -> Unit, viewModel: TrackerImportViewModel = koinViewModel()) {
    val asked = imports.lists
    SideEffect(asked) {
        if (asked != null) {
            if (asked.service == null) viewModel.open() else viewModel.fromAccount(asked.service)
            imports.lists = null
        }
    }
    DisposableEffect(viewModel) {
        viewModel.shown(true)
        onDispose { viewModel.shown(false) }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    SideEffect(state.ready) {
        state.ready?.let {
            imports.foreign = it
            viewModel.taken()
        }
    }
    val step = state.step ?: return
    val actions = ListsActions(
        fromAccount = viewModel::fromAccount,
        connect = { service -> viewModel.connect(service, { browser.openWeb(it) }) { onClientId(service) } },
        useFile = {
            viewModel.close()
            onFile()
        },
    )
    AdaptiveDialog(viewModel::close, fullSheet = true, tag = "lists-import-dialog") {
        val waits = step is ListsStep.Reading || (step is ListsStep.Connect && state.signingIn == step.service)
        ImportBar(step.service?.let { stringResource(SettingsRes.string.import_title, it.title) } ?: stringResource(SettingsRes.string.import_lists_title), viewModel::close) {
            if (step is ListsStep.Reading) TextButton(viewModel::close, Modifier.testTag("lists-import-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
        }
        if (waits) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Spacing.lg)) {
            when (step) {
                ListsStep.Choose -> Choose(state.users, actions)
                is ListsStep.Connect -> Connect(step, state, actions)
                is ListsStep.Reading -> Reading(step)
                is ListsStep.Failed -> Stopped(stringResource(SettingsRes.string.import_lists_failed, step.service.title, step.reason), step.service, SettingsRes.string.import_lists_again, actions) { actions.fromAccount(step.service) }
                is ListsStep.Empty -> Note(stringResource(SettingsRes.string.import_lists_empty, step.service.title))
            }
        }
    }
}

private val ListsStep.service: TrackerService? get() = when (this) {
    ListsStep.Choose -> null
    is ListsStep.Connect -> service
    is ListsStep.Reading -> service
    is ListsStep.Failed -> service
    is ListsStep.Empty -> service
}

/** Where a file of each service comes from. */
private val TrackerService.fileHint: StringResource get() = when (this) {
    TrackerService.ANILIST -> SettingsRes.string.import_lists_file_anilist
    TrackerService.MAL -> SettingsRes.string.import_lists_file_mal
}

/** Each service with its account and, where the app knows one, its file. */
@Composable
private fun Choose(users: Map<TrackerService, String>, actions: ListsActions) {
    Note(stringResource(SettingsRes.string.import_lists_note))
    TrackerService.entries.forEach { service ->
        SectionHeader(service.title)
        Tiles {
            val user = users[service]
            Tile(
                stringResource(SettingsRes.string.import_lists_account),
                Modifier.clickable(role = Role.Button) { actions.fromAccount(service) }.testTag("lists-account-${service.scheme}"),
                if (user == null) stringResource(SettingsRes.string.import_lists_connect_first) else stringResource(SettingsRes.string.trackers_signed_in, user),
                leading = { Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.primary) },
                trailing = { OpensIcon() },
            )
            if (service.hasListFile) {
                Tile(
                    stringResource(SettingsRes.string.import_lists_file),
                    Modifier.clickable(role = Role.Button, onClick = actions.useFile).testTag("lists-file-${service.scheme}"),
                    stringResource(service.fileHint),
                    leading = { Icon(Icons.AutoMirrored.Outlined.Article, null, tint = MaterialTheme.colorScheme.primary) },
                    trailing = { OpensIcon() },
                )
            }
        }
    }
}

/** Nobody is signed in: what a sign-in takes and starts, or that the service ended the one there was. */
@Composable
private fun Connect(step: ListsStep.Connect, state: TrackerImportUiState, actions: ListsActions) {
    val name = step.service.title
    val waiting = state.signingIn == step.service
    val body = @Composable {
        if (waiting) Note(stringResource(SettingsRes.string.trackers_waiting))
        if (state.signInFailed == step.service) Note(stringResource(SettingsRes.string.trackers_failed), error = true)
    }
    if (step.refused) {
        body()
        Stopped(stringResource(SettingsRes.string.import_lists_signed_out, name), step.service, SettingsRes.string.import_lists_connect_again, actions, enabled = !waiting) { actions.connect(step.service) }
        return
    }
    Text(stringResource(SettingsRes.string.import_lists_connect, name), Modifier.padding(horizontal = Spacing.lg).padding(bottom = Spacing.sm), style = MaterialTheme.typography.titleMedium)
    Note(stringResource(SettingsRes.string.import_lists_connect_id))
    Note(stringResource(SettingsRes.string.import_lists_connect_sends))
    if (step.service.hasListFile) Note(stringResource(SettingsRes.string.import_lists_file_free))
    body()
    Ways(step.service, stringResource(SettingsRes.string.trackers_connect), actions, enabled = !waiting) { actions.connect(step.service) }
}

/** How much of the account was read; nothing is written meanwhile. */
@Composable
private fun Reading(step: ListsStep.Reading) {
    Note(stringResource(SettingsRes.string.import_lists_reading, step.user))
    Tiles {
        listOf(ForeignKind.SERIES, ForeignKind.COMICS).forEach { kind ->
            val works = step.read[kind]
            Tile(
                stringResource(kind.title),
                below = if (works == null) stringResource(SettingsRes.string.import_lists_next) else pluralStringResource(SettingsRes.plurals.import_works, works, works),
                leading = { Icon(kind.icon, null, tint = MaterialTheme.colorScheme.primary) },
            )
        }
    }
}

/** [words] on why nothing was read, with the ways on. */
@Composable
private fun Stopped(words: String, service: TrackerService, action: StringResource, actions: ListsActions, enabled: Boolean = true, onAction: () -> Unit) {
    Note(words, error = true)
    Ways(service, stringResource(action), actions, enabled, onAction)
}

/** A file instead, where the app knows one of [service], and [action]. */
@Composable
private fun Ways(service: TrackerService, action: String, actions: ListsActions, enabled: Boolean, onAction: () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
) {
    if (service.hasListFile) OutlinedButton(actions.useFile, Modifier.testTag("lists-use-file")) { Text(stringResource(SettingsRes.string.import_lists_use_file)) }
    Button(onAction, Modifier.testTag("lists-go"), enabled) { Text(action) }
}
