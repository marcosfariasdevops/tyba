package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.DevicesSettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionSettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryKeepRow
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistorySourcesPage
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistorySourcesRow
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockSettingsRows
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockUi
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonImportScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonNotImportedDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderDefaultsSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.label
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.AutoloadSection
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.NotificationsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SmartUpdatesSection
import org.jetbrains.compose.resources.getString

/**
 * The other features' pages and rows that Settings draws ([SettingsSlots]), built by the app frame so the settings package imports no other
 * feature. [lock] is App's app lock, null where the platform has none; [onJoinWatch] opens Watch together's link entry and
 * [onShowIntroduction] the introduction.
 */
@Composable
internal fun rememberSettingsSlots(lock: LockUi?, onShowIntroduction: () -> Unit = {}, onJoinWatch: () -> Unit): SettingsSlots {
    val joinWatch = rememberUpdatedState(onJoinWatch)
    val showIntroduction = rememberUpdatedState(onShowIntroduction)
    return remember(lock) {
        // why: one callback for the slots' lifetime, so a new lambda from App does not rebuild them or the Devices events
        val join = { joinWatch.value() }
        SettingsSlots(
            readAbout = { Res.readBytes("files/about/$it").decodeToString() },
            onShowIntroduction = { showIntroduction.value() },
            readerDefaults = { model, shown -> ReaderDefaultsSettings(model, shown) },
            sources = { section -> ExtensionSettingsScreen(section) },
            devices = { pages -> DevicesSettingsScreen(join, pages = pages) },
            lockRows = { model -> LockSettingsRows(model, lock) },
            mihonImport = { preview, onDismiss, onDone -> MihonImportScreen(preview, onDismiss, onDone) },
            mihonNotImported = { result, onDismiss ->
                val nav = LocalShell.current.nav
                MihonNotImportedDialog(result, onDismiss) {
                    onDismiss()
                    nav.openLibrary(LibrarySection.TO_LINK)
                }
            },
            comicListName = { getString(it.label(ContentType.COMIC)) },
            historyRows = { model, onOpenSources ->
                HistoryKeepRow(model)
                HistorySourcesRow(model, onOpenSources)
            },
            historySourcesPage = { model, openId, onOpen, onBack -> HistorySourcesPage(model, openId, onOpen, onBack) },
            notifications = { model, shown -> NotificationsSection(model, shown) },
            smartUpdates = { model, shown -> SmartUpdatesSection(model, shown) },
            autoload = { model, shown -> AutoloadSection(model, shown) },
        )
    }
}
