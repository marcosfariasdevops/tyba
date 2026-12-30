package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AppRegistration
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonImportScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonNotImportedDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_apps
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_apps_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_mihon
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_mihon_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_pair_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_podcasts_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_restore_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_restored
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_trackers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_trackers_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_done
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.FileImportDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ForeignImportScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ImportKind
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TrackerImportScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TrackerImportViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TrackerKeyScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.rememberFileImports
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Asks the user for a file and hands its name and bytes to [onPicked]; returns what starts the asking. */
internal typealias FilePick = @Composable (onPicked: (name: String, read: suspend () -> ByteArray) -> Unit) -> () -> Unit

private val SystemFilePick: FilePick = { onPicked ->
    val picker = rememberFilePickerLauncher(type = FileKitType.File()) { file -> if (file != null) onPicked(file.name) { file.readBytes() } }
    ({ picker.launch() })
}

private val Shortcut.icon: ImageVector get() = when (this) {
    Shortcut.PAIR -> Icons.Outlined.Devices
    Shortcut.RESTORE -> Icons.Outlined.Restore
    Shortcut.MIHON -> Icons.Outlined.Dashboard
    Shortcut.TRACKERS -> Icons.Outlined.Checklist
    Shortcut.APPS -> Icons.Outlined.AppRegistration
    Shortcut.PODCASTS -> Icons.Outlined.Mic
}

private val Shortcut.title: StringResource get() = when (this) {
    Shortcut.PAIR -> Res.string.onboarding_bring_pair
    Shortcut.RESTORE -> Res.string.onboarding_bring_restore
    Shortcut.MIHON -> Res.string.onboarding_bring_mihon
    Shortcut.TRACKERS -> Res.string.onboarding_bring_trackers
    Shortcut.APPS -> Res.string.onboarding_bring_apps
    Shortcut.PODCASTS -> Res.string.onboarding_bring_podcasts
}

private val Shortcut.hint: StringResource get() = when (this) {
    Shortcut.PAIR -> Res.string.onboarding_bring_pair_hint
    Shortcut.RESTORE -> Res.string.onboarding_bring_restore_hint
    Shortcut.MIHON -> Res.string.onboarding_bring_mihon_hint
    Shortcut.TRACKERS -> Res.string.onboarding_bring_trackers_hint
    Shortcut.APPS -> Res.string.onboarding_bring_apps_hint
    Shortcut.PODCASTS -> Res.string.onboarding_bring_podcasts_hint
}

private val ImportKind.shortcut: Shortcut get() = when (this) {
    ImportKind.SUBSCRIPTIONS -> Shortcut.PODCASTS
    ImportKind.APP -> Shortcut.APPS
    ImportKind.LISTS -> Shortcut.TRACKERS
    ImportKind.BACKUP -> Shortcut.RESTORE
    ImportKind.MIHON -> Shortcut.MIHON
}

/**
 * The introduction's step for what the user already has (docs/ui.md): pairing with another device, and a Tyba backup, a Mihon backup,
 * the lists of a tracking service, another app's file or an OPML file, each in the dialogs Settings has for it. The files open alike, so the row marked is the one of what the file turned out to be.
 */
@Composable
internal fun BringScreen(page: FirstRunPage, modifier: Modifier = Modifier, pick: FilePick = SystemFilePick) {
    val intro = koinViewModel<FirstRunViewModel>()
    val model = koinViewModel<SettingsViewModel>().model
    val pairingUi = koinViewModel<PairingViewModel>()
    val notices = LocalNotices.current
    val imports = rememberFileImports(model) { report ->
        // why: an import goes on after the introduction is left, and then only the app's notices can tell how it ended
        if (intro.open.value) intro.told(report.brought?.shortcut, report.words, page.onImported) else notices.show(report.words)
    }
    val brought by intro.brought.collectAsStateWithLifecycle()
    val choose = pick(imports::open)
    val lists = koinViewModel<TrackerImportViewModel>()
    // why: the introduction covers the app's own pages, so the page of the Client ID shows in its place; saved, since its sign-in is in the browser
    var clientIdOf by rememberSaveable { mutableStateOf<String?>(null) }
    var pairing by rememberSaveable { mutableStateOf(false) }
    val pairingState by pairingUi.uiState.collectAsStateWithLifecycle()
    // why: watched here and not in the dialog, since a scanned code is answered by the app's own pairing dialog over this step
    val peer = (pairingState.pair.pairing as? PairingState.Paired)?.peerName
    val paired = peer?.let { stringResource(Res.string.pair_done, it) }
    DisposableEffect(paired) {
        if (paired != null) intro.told(Shortcut.PAIR, paired, page.onImported)
        onDispose {}
    }
    TrackerService.entries.firstOrNull { it.scheme == clientIdOf }?.let { service ->
        BackHandler { clientIdOf = null }
        Box(modifier) { TrackerKeyScreen(service, { clientIdOf = null }) }
        return
    }
    StepPage(page, Res.string.onboarding_bring_title, Res.string.onboarding_bring_hint, modifier) {
        if (imports.busy) Busy()
        Shortcuts(brought.done, !imports.busy) {
            when (it) {
                Shortcut.PAIR -> pairing = true
                Shortcut.TRACKERS -> lists.open()
                else -> choose()
            }
        }
        ForeignImportScreen(imports)
        TrackerImportScreen(imports, lists, choose) { clientIdOf = it.scheme }
        brought.message?.let { Text(it, Modifier.testTag("bring-message"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        Text(
            stringResource(if (Shortcut.RESTORE in brought.done) Res.string.onboarding_bring_restored else Res.string.onboarding_bring_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    FileImportDialogs(
        imports,
        model,
        mihonImport = { preview, onDismiss, onDone -> MihonImportScreen(preview, onDismiss, onDone) },
        mihonNotImported = { result, onDismiss -> MihonNotImportedDialog(result, onDismiss) },
    )
    if (pairing) PairDialog(pairingState, pairingUi.events) { pairing = false }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Busy() = LinearWavyProgressIndicator(Modifier.fillMaxWidth())

/** The ways in, as one segmented list; a [done] one is checked and says what came of it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Shortcuts(done: Map<Shortcut, String>, enabled: Boolean, onOpen: (Shortcut) -> Unit) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.largeIncreased),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
) {
    Shortcut.entries.forEach { s ->
        val words = done[s]
        val c = MaterialTheme.colorScheme
        ListItem(
            headlineContent = { Text(stringResource(s.title)) },
            modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(enabled, role = Role.Button) { onOpen(s) },
            supportingContent = {
                if (words == null) Text(stringResource(s.hint)) else Text(words, Modifier.testTag("bring-done-${s.name}"), color = c.primary)
            },
            leadingContent = {
                Box(Modifier.size(40.dp).background(if (words == null) c.primaryContainer else c.primary, CircleShape), Alignment.Center) {
                    Icon(if (words == null) s.icon else Icons.Default.Check, null, tint = if (words == null) c.onPrimaryContainer else c.onPrimary)
                }
            },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            colors = ListItemDefaults.colors(containerColor = c.surfaceContainer),
        )
    }
}
