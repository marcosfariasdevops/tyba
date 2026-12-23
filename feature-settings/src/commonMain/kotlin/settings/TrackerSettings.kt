package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.padding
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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_cancel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_connect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_disconnect_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_not_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_sign_in_again
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_signed_in
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_unavailable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_waiting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_10
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_100
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_10d
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_3
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tracking_scale_5
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLoginResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpenSection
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: one row per tracker, signing in via the browser (ADR 0005).
@Composable
fun TrackerRows(model: SettingsModel) {
    val unreadable = rememberSecretState(model.prefs).unreadable
    SettingNote(stringResource(SettingsRes.string.trackers_privacy))
    TrackerRow(model, TrackerService.ANILIST, Setting.trackersAnilist, unreadable)
    TrackerRow(model, TrackerService.MAL, Setting.trackersMal, unreadable)
}

@Composable
private fun TrackerRow(model: SettingsModel, service: TrackerService, setting: Setting, unreadable: Set<String>) {
    val config = model.trackers
    val client = config.of(service)
    val accountPref = trackerAccountPref(service)
    val account = rememberPref(model.prefs, accountPref).value
    val signInLost = accountPref.key in unreadable
    val warning: (@Composable () -> Unit)? = if (signInLost) {
        { SavedSignInWarning() }
    } else {
        null
    }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf<Job?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val name = stringResource(setting.title)

    val state = when {
        client == null && account == null -> stringResource(SettingsRes.string.trackers_unavailable)
        account != null && account.needsLogin -> stringResource(SettingsRes.string.trackers_sign_in_again, name)
        account != null -> stringResource(SettingsRes.string.trackers_signed_in, account.userName)
        waiting != null -> stringResource(SettingsRes.string.trackers_waiting)
        failed -> stringResource(SettingsRes.string.trackers_failed)
        else -> stringResource(SettingsRes.string.trackers_not_connected)
    }
    SettingRow(setting, state, enabled = client != null || account != null, supporting = warning) {
        when {
            account != null && !account.needsLogin -> TextButton({ confirm = true }, Modifier.testTag("tracker-disconnect-${service.scheme}")) { Text(stringResource(SettingsRes.string.trackers_disconnect)) }

            waiting != null -> TextButton({
                waiting?.cancel()
                waiting = null
                model.cancelTrackerLogin(service)
            }) { Text(stringResource(SettingsRes.string.trackers_cancel)) }

            client != null -> TextButton({
                failed = false
                val url = model.beginTrackerLogin(service, client)
                if (config.loopback) {
                    waiting = scope.launch {
                        // why: user-triggered (a tap); a sign-in that fails, whatever the browser, the receiver or the tracker throws, shows as failed
                        val ok = runCatchingExceptions {
                            // why: the receiver binds before the browser opens, so the redirect cannot arrive early
                            val receiver = model.openTrackerRedirect()
                            uri.openWeb(url)
                            receiver.await()?.let { model.completeTrackerLogin(it) } is TrackerLoginResult.SignedIn
                        }.getOrDefault(false)
                        failed = !ok
                        waiting = null
                    }
                } else {
                    uri.openWeb(url)
                }
            }, Modifier.testTag("tracker-connect-${service.scheme}")) { Text(stringResource(SettingsRes.string.trackers_connect)) }

            account != null -> TextButton({ confirm = true }, Modifier.testTag("tracker-disconnect-${service.scheme}")) { Text(stringResource(SettingsRes.string.trackers_disconnect)) }
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.trackers_disconnect_title, name),
            text = stringResource(SettingsRes.string.trackers_disconnect_body),
            confirmLabel = stringResource(SettingsRes.string.trackers_disconnect),
            destructive = true,
            onConfirm = { scope.launch { model.prefs.set(trackerAccountPref(service), null) } },
            onDismiss = { confirm = false },
        )
    }
}

/** Integrations & trackers › Trackers: the AniList and MyAnimeList accounts. */
@Composable
fun TrackersSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.TRACKERS, shown) { TrackerRows(model) }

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
}

private val ScoreScale.label: StringResource get() = when (this) {
    ScoreScale.POINT_10 -> SettingsRes.string.tracking_scale_10
    ScoreScale.POINT_10_DECIMAL -> SettingsRes.string.tracking_scale_10d
    ScoreScale.POINT_100 -> SettingsRes.string.tracking_scale_100
    ScoreScale.STARS_5 -> SettingsRes.string.tracking_scale_5
    ScoreScale.FACES_3 -> SettingsRes.string.tracking_scale_3
}
