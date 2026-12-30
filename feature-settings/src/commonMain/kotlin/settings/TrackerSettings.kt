package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.writeString
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_export_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_cancel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_connect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_id_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_needs_id
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_sign_in_again
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_signed_in
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_waiting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_10
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_100
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_10d
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_3
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_5
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpenSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.settingHint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// why: one row per tracker, signing in via the browser (ADR 0005).
@Composable
private fun TrackerRows(model: SettingsModel, onImport: (TrackerService) -> Unit) {
    val secrets = rememberSecretState(model.prefs)
    SettingNote(stringResource(SettingsRes.string.trackers_privacy))
    TrackerService.entries.forEach { TrackerRow(model, it, Setting.tracker(it), secrets) { onImport(it) } }
}

@Composable
private fun TrackerRow(model: SettingsModel, service: TrackerService, setting: Setting, secrets: SecretState, onImport: () -> Unit) {
    val accountPref = trackerAccountPref(service)
    val account = rememberPref(model.prefs, accountPref).value
    val clientId = rememberPref(model.prefs, trackerClientIdPref(service)).value
    val signIn = model.trackerSignIns.current.collectAsStateWithLifecycle().value?.takeIf { it.service == service }
    val warning = savedSignInWarning(secrets, accountPref.key)
    val uri = LocalUriHandler.current
    val nav = LocalShell.current.nav
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val name = stringResource(setting.title)
    val waiting = signIn?.failed == false

    val state = when {
        waiting -> stringResource(SettingsRes.string.trackers_waiting)
        account != null && !account.needsLogin -> stringResource(SettingsRes.string.trackers_signed_in, account.userName)
        signIn != null -> stringResource(SettingsRes.string.trackers_failed)
        account != null -> stringResource(SettingsRes.string.trackers_sign_in_again, name)
        clientId == null -> stringResource(SettingsRes.string.trackers_needs_id)
        else -> settingHint(setting)
    }
    SettingRow(setting, state, supporting = warning) {
        when {
            waiting -> TextButton(model.trackerSignIns::forget) { Text(stringResource(SettingsRes.string.trackers_cancel)) }

            account != null && !account.needsLogin -> TextButton({ confirm = true }, Modifier.testTag("tracker-disconnect-${service.scheme}")) { Text(stringResource(SettingsRes.string.trackers_disconnect)) }

            else -> TextButton(
                { if (clientId == null) nav.openTrackerKey(service) else model.trackerSignIns.start(service, clientId) { uri.openWeb(it) } },
                Modifier.testTag("tracker-connect-${service.scheme}"),
            ) { Text(stringResource(SettingsRes.string.trackers_connect)) }
        }
    }
    if (account != null && !account.needsLogin) ActionRow(Setting.trackerImport(service), stringResource(SettingsRes.string.import_action), onClick = onImport)
    if (clientId != null) {
        SettingRow(
            Setting.trackerId(service),
            stringResource(SettingsRes.string.trackers_id_hint, clientId),
            Modifier.testTag("tracker-id-${service.scheme}"),
            onClick = { nav.openTrackerKey(service) },
        ) { OpensIcon() }
    }

    if (confirm) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.trackers_disconnect_title, name),
            text = stringResource(SettingsRes.string.trackers_disconnect_body),
            confirmLabel = stringResource(SettingsRes.string.trackers_disconnect),
            destructive = true,
            onConfirm = { scope.launch { model.prefs.set(accountPref, null) } },
            onDismiss = { confirm = false },
        )
    }
}

/** Integrations & trackers › Trackers: the account of each service, and the import of its lists. */
@Composable
fun TrackersSection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) {
    val notices = LocalNotices.current
    val nav = LocalShell.current.nav
    val lists = koinViewModel<TrackerImportViewModel>()
    val imports = rememberFileImports(model) { if (!it.read) notices.show(it.words) }
    val picker = rememberFilePickerLauncher(type = FileKitType.File()) { file -> if (file != null) imports.open(file.name) { file.readBytes() } }
    // why: a file asked for here can turn out to be of any kind
    FileImportDialogs(imports, model, slots.mihonImport, slots.mihonNotImported)
    if (imports.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    ForeignImportScreen(imports, Modifier.padding(horizontal = GroupInset, vertical = Spacing.xs), onFindExtensions = { nav.openSettings(SettingsSection.AVAILABLE) }, onOpenToLink = { nav.openLibrary(LibrarySection.TO_LINK) })
    TrackerImportScreen(imports, lists, { picker.launch() }, nav::openTrackerKey)
    Section(SettingsSection.TRACKERS, shown) { TrackerRows(model, lists::fromAccount) }
}

/** Feed & library › Tracking: automatic tracking and the score scale of each type, which hold with or without a tracker. */
@Composable
fun TrackingDefaultsSection(model: SettingsModel, shown: SettingsSection?) = OpenSection(SettingsSection.TRACKING, shown) {
    SettingsGroup { SwitchRow(Setting.trackingAuto, model.prefs) }
    // why: a plain label, not a heading: ScreensSemanticsTest counts one heading per section
    Text(stringResource(SettingsRes.string.tracking_scale), Modifier.padding(start = GroupInset, top = Spacing.lg, bottom = Spacing.xs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    val scales = ScoreScale.entries.map { it to stringResource(it.label) }
    SettingsGroup {
        ChoiceRow(Setting.trackingScaleVideo, model.prefs, scales)
        ChoiceRow(Setting.trackingScalePodcast, model.prefs, scales)
        ChoiceRow(Setting.trackingScaleMusic, model.prefs, scales)
        ChoiceRow(Setting.trackingScaleComic, model.prefs, scales)
        ChoiceRow(Setting.trackingScaleBook, model.prefs, scales)
    }
    MalExportRows(model)
}

/** The anime and manga lists as MyAnimeList XML files, which other trackers import; no account is needed. */
@Composable
private fun MalExportRows(model: SettingsModel) {
    val notices = LocalNotices.current
    val files = rememberFileImports(model) { notices.show(it.words) }
    var notExported by remember { mutableStateOf(emptyList<NotExported>()) }

    fun save(file: PlatformFile?, comics: Boolean) {
        if (file == null) return
        files.run {
            val export = model.exportMal(comics)
            file.writeString(export.text)
            notExported = export.notExported
            ImportReport(export.words())
        }
    }
    val animeSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { save(it, comics = false) }
    val mangaSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { save(it, comics = true) }

    if (notExported.isNotEmpty()) MalNotExportedDialog(notExported) { notExported = emptyList() }
    if (files.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    SettingsGroup {
        ActionRow(Setting.trackingExportAnime, stringResource(SettingsRes.string.data_export_action), !files.busy) { animeSaver.launch("tyba-animelist", defaultExtension = "xml") }
        ActionRow(Setting.trackingExportManga, stringResource(SettingsRes.string.data_export_action), !files.busy) { mangaSaver.launch("tyba-mangalist", defaultExtension = "xml") }
    }
}

private val ScoreScale.label: StringResource get() = when (this) {
    ScoreScale.POINT_10 -> SettingsRes.string.tracking_scale_10
    ScoreScale.POINT_10_DECIMAL -> SettingsRes.string.tracking_scale_10d
    ScoreScale.POINT_100 -> SettingsRes.string.tracking_scale_100
    ScoreScale.STARS_5 -> SettingsRes.string.tracking_scale_5
    ScoreScale.FACES_3 -> SettingsRes.string.tracking_scale_3
}
