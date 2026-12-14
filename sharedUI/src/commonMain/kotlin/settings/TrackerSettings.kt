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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirect
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLoginResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.label
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_connect
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_disconnect
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_disconnect_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_disconnect_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_not_connected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_sign_in_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_signed_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_waiting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: null where a build has no tracker clients, which reads as "not available".
internal val LocalTrackerConfig = staticCompositionLocalOf<TrackerConfig?> { null }

// why: one row per tracker, signing in via the browser (ADR 0005).
@Composable
internal fun TrackerRows(model: SettingsModel) {
    SettingNote(stringResource(Res.string.trackers_privacy))
    TrackerRow(model, TrackerService.ANILIST, Setting.trackersAnilist)
    TrackerRow(model, TrackerService.MAL, Setting.trackersMal)
}

@Composable
private fun TrackerRow(model: SettingsModel, service: TrackerService, setting: Setting) {
    val config = LocalTrackerConfig.current
    val client = config?.of(service)
    val account = rememberPref(model.prefs, trackerAccountPref(service)).value
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf<Job?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val name = stringResource(setting.title)

    val state = when {
        client == null && account == null -> stringResource(Res.string.trackers_unavailable)
        account != null && account.needsLogin -> stringResource(Res.string.trackers_sign_in_again, name)
        account != null -> stringResource(Res.string.trackers_signed_in, account.userName)
        waiting != null -> stringResource(Res.string.trackers_waiting)
        failed -> stringResource(Res.string.trackers_failed)
        else -> stringResource(Res.string.trackers_not_connected)
    }
    SettingRow(setting, state, enabled = client != null || account != null) {
        when {
            account != null && !account.needsLogin -> TextButton({ confirm = true }, Modifier.testTag("tracker-disconnect-${service.scheme}")) { Text(stringResource(Res.string.trackers_disconnect)) }

            waiting != null -> TextButton({
                waiting?.cancel()
                waiting = null
                model.cancelTrackerLogin(service)
            }) { Text(stringResource(Res.string.trackers_cancel)) }

            client != null -> TextButton({
                failed = false
                val url = model.beginTrackerLogin(service, client)
                if (config.loopback) {
                    waiting = scope.launch {
                        val ok = try {
                            // why: the receiver binds before the browser opens, so the redirect cannot arrive early
                            val receiver = LoopbackRedirect()
                            uri.openWeb(url)
                            receiver.await()?.let { model.completeTrackerLogin(it) } is TrackerLoginResult.SignedIn
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            false
                        }
                        failed = !ok
                        waiting = null
                    }
                } else {
                    uri.openWeb(url)
                }
            }, Modifier.testTag("tracker-connect-${service.scheme}")) { Text(stringResource(Res.string.trackers_connect)) }

            account != null -> TextButton({ confirm = true }, Modifier.testTag("tracker-disconnect-${service.scheme}")) { Text(stringResource(Res.string.trackers_disconnect)) }
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = stringResource(Res.string.trackers_disconnect_title, name),
            text = stringResource(Res.string.trackers_disconnect_body),
            confirmLabel = stringResource(Res.string.trackers_disconnect),
            destructive = true,
            onConfirm = { scope.launch { model.prefs.set(trackerAccountPref(service), null) } },
            onDismiss = { confirm = false },
        )
    }
}

/** Library & feed › Tracking: the AniList and MyAnimeList accounts, automatic tracking and the score scale of each type. */
@Composable
internal fun TrackersSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.TRACKERS, shown) {
    TrackerRows(model)
    SwitchRow(Setting.trackingAuto, model.prefs)
    // why: a plain label, not a heading: ScreensSemanticsTest counts one heading per section
    Text(stringResource(Res.string.tracking_scale), Modifier.padding(start = Spacing.gutter, top = Spacing.lg, bottom = Spacing.xs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    val scales = ScoreScale.entries.map { it to stringResource(it.label) }
    ChoiceRow(Setting.trackingScaleVideo, model.prefs, scales)
    ChoiceRow(Setting.trackingScalePodcast, model.prefs, scales)
    ChoiceRow(Setting.trackingScaleMusic, model.prefs, scales)
    ChoiceRow(Setting.trackingScaleComic, model.prefs, scales)
    ChoiceRow(Setting.trackingScaleBook, model.prefs, scales)
}
