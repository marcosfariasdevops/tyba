package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection

/**
 * The pages, sections and rows of other features that Settings draws. The app shell builds them (`rememberSettingsSlots` in `shell/`), so
 * the settings package imports no other feature; each takes Settings' own types and plain values.
 */
@Stable
class SettingsSlots(
    val readAbout: suspend (String) -> String,
    /** About & diagnostics › First steps: shows the introduction again, over the app (the onboarding feature's). */
    val onShowIntroduction: () -> Unit,
    /** Reading: the reader defaults, every section under its header when `shown` is null, or `shown` alone (the reader's). */
    val readerDefaults: @Composable (model: SettingsModel, shown: SettingsSection?) -> Unit,
    /** Sources: the extensions page, opened on `section` (one of the Sources category's sections) or on its first for null (the extension feature's). */
    val sources: @Composable (section: SettingsSection?) -> Unit,
    /**
     * Devices, sync & backup: the devices' sections, with their pairing and connection-check dialogs, then `pages`, the tiles of the category's other pages; a device's own
     * page takes the place of all of it (the devices feature's, over its own ViewModels).
     */
    val devices: @Composable (pages: @Composable () -> Unit) -> Unit,
    /** Privacy & security › App lock: the switch, the timeout, changing the secret and locking now, over App's app lock (the lock feature's). */
    val lockRows: @Composable (model: SettingsModel) -> Unit,
    /** The Mihon backup import dialog for `preview`; `onDone` gets the result and how many of the backup's repositories were added (the mihon feature's). */
    val mihonImport: @Composable (preview: MihonPreview, onDismiss: () -> Unit, onDone: (result: MihonImportResult, reposAdded: Int) -> Unit) -> Unit,
    /** The works a Mihon import left out, with why (the mihon feature's). */
    val mihonNotImported: @Composable (result: MihonImportResult, onDismiss: () -> Unit) -> Unit,
    /** The name the user's list of comics with a status has, for a category of the same name in Mihon (the tracking feature's). */
    val comicListName: suspend (TrackStatus) -> String,
    /** Feed & library › History: how long history is kept and the Per source tile, which calls `onOpenSources` (the history feature's). */
    val historyRows: @Composable (model: SettingsModel, onOpenSources: () -> Unit) -> Unit,
    /**
     * History › Per source, a page in place of the category's: the installed sources, or the page of the source `openId` names; `onOpen` opens
     * a source's page (null returns to the list) and `onBack` closes the page (the history feature's).
     */
    val historySourcesPage: @Composable (model: SettingsModel, openId: String?, onOpen: (String?) -> Unit, onBack: () -> Unit) -> Unit,
    /** Notifications & refresh › Notifications, under its header when `shown` is null or alone when it is `shown` (the updates feature's). */
    val notifications: @Composable (model: SettingsModel, shown: SettingsSection?) -> Unit,
    /** Notifications & refresh › Refresh, under its header when `shown` is null or alone when it is `shown` (the updates feature's). */
    val smartUpdates: @Composable (model: SettingsModel, shown: SettingsSection?) -> Unit,
    /** Notifications & refresh › Autoload, under its header when `shown` is null or alone when it is `shown` (the updates feature's). */
    val autoload: @Composable (model: SettingsModel, shown: SettingsSection?) -> Unit,
)
