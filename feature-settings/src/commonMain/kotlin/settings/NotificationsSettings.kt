package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Library & feed › Notifications. */
@Composable
fun NotificationsSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.NOTIFICATIONS, shown) {
    NotificationRows(model)
}

@Composable
private fun NotificationRows(model: SettingsModel) {
    val on = rememberPref(model.prefs, NewUploadsPref)
    val minimizes = rememberPref(model.prefs, CloseMinimizesPref)
    val notifyFor = rememberPref(model.prefs, NotifyForPref)
    val frequent by remember { model.hasFrequentChannels() }.collectAsStateWithLifecycle(true)
    SwitchRow(Setting.notifyUploads, model.prefs)
    if (on.value) {
        ChoiceRow(Setting.notifyFor, model.prefs, NotifyFor.entries.map { it to notifyForLabel(it) })
        if (notifyFor.value == NotifyFor.OFTEN && !frequent) SettingNote(stringResource(SettingsRes.string.notify_often_empty))
    }
    SwitchRow(Setting.notifyBackgroundRefresh, model.prefs)
    ChoiceRow(Setting.notifyEvery, model.prefs, BackgroundCheck.entries.map { it to checkLabel(it) })
    if (LocalDesktop.current && !minimizes.value) SettingNote(stringResource(SettingsRes.string.notify_close_quits))
}

@Composable
private fun notifyForLabel(f: NotifyFor): String = stringResource(
    when (f) {
        NotifyFor.ALL -> SettingsRes.string.notify_for_all
        NotifyFor.OFTEN -> SettingsRes.string.notify_for_often
        NotifyFor.CHOSEN -> SettingsRes.string.notify_for_chosen
    },
)

@Composable
private fun checkLabel(c: BackgroundCheck): String = if (c.minutes < 60) {
    pluralStringResource(SettingsRes.plurals.notify_every_minutes, c.minutes.toInt(), c.minutes.toInt())
} else {
    pluralStringResource(SettingsRes.plurals.notify_every_hours, (c.minutes / 60).toInt(), (c.minutes / 60).toInt())
}
