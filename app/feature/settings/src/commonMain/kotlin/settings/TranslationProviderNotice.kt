package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_coming
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_needs
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_ready
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_bad_answer_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_bad_answer_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_connected_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_connected_no_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_connected_no_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_hidden_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_hidden_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_http_desktop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_limit_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_limit_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_no_model_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_refused_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_refused_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_rejected_none_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_rejected_none_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_rejected_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_seconds
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_outside
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_bad_answer
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_hidden
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_no_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_no_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_outside
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_refused
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_rejected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_silent_time
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_silent_yesterday
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_waiting
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_stop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_testing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_testing_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_testing_models
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_waiting_text
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageNameInText
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

internal enum class NoticeTone { PLAIN, GOOD, ERROR }

/** A card that says how something stands: [title], [text] and what the person can do about it. It is read out when it appears; [busy] draws a progress circle in the place of [icon]. */
@Composable
internal fun ProviderNotice(icon: ImageVector, title: String, text: String, tone: NoticeTone = NoticeTone.PLAIN, busy: Boolean = false, actions: (@Composable RowScope.() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val (container, ink) = when (tone) {
        NoticeTone.PLAIN -> scheme.surfaceContainerHigh to scheme.onSurface
        NoticeTone.GOOD -> scheme.secondaryContainer to scheme.onSecondaryContainer
        NoticeTone.ERROR -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, container, ink) {
        Row(Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = if (actions == null) Spacing.lg else Spacing.xs), Arrangement.spacedBy(Spacing.md)) {
            if (busy) CircularProgressIndicator(Modifier.size(NoticeIcon), ink, strokeWidth = 2.dp) else Icon(icon, null, Modifier.size(NoticeIcon))
            Column(Modifier.weight(1f)) {
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Spacing.xs)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                // why: a text button pads its label, so this puts the label under the text
                if (actions != null) Row(Modifier.offset(x = -Spacing.md), content = actions)
            }
        }
    }
}

private val NoticeIcon = 24.dp

/** A button of a [ProviderNotice], in the colour of its text. */
@Composable
internal fun NoticeAction(label: String, enabled: Boolean = true, onClick: () -> Unit) = TextButton(onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text(label) }

/** The line under a saved provider: what keeps it from translating ([wrong]), else where its text goes. */
internal class ProviderStanding(val icon: ImageVector, val text: String, val wrong: Boolean = false)

@Composable
internal fun providerStanding(provider: SavedProvider): ProviderStanding {
    val health = provider.health
    val problem = health?.problem
    provider.device?.let { return deviceStanding(it) }
    return when {
        provider.key?.saved == false -> ProviderStanding(Icons.Default.Warning, stringResource(SettingsRes.string.ai_provider_state_no_key), wrong = true)
        provider.external && provider.allowedAtMillis == null -> ProviderStanding(Icons.Default.Lock, stringResource(SettingsRes.string.ai_provider_state_waiting))
        problem != null -> ProviderStanding(Icons.Default.Warning, problemState(problem, health.sinceMillis), wrong = true)
        provider.external -> ProviderStanding(Icons.Outlined.Cloud, stringResource(SettingsRes.string.ai_provider_state_outside))
        health != null -> ProviderStanding(Icons.Default.Check, stringResource(SettingsRes.string.ai_provider_state_connected))
        else -> ProviderStanding(Icons.Outlined.Dns, stringResource(SettingsRes.string.ai_provider_state_local))
    }
}

@Composable
private fun deviceStanding(device: OnDevice): ProviderStanding = when (device.files) {
    DeviceFiles.READY -> ProviderStanding(Icons.Default.Check, stringResource(SettingsRes.string.ai_device_ready))
    DeviceFiles.COMING -> ProviderStanding(Icons.Default.Download, stringResource(SettingsRes.string.ai_device_coming))
    DeviceFiles.MISSING -> ProviderStanding(Icons.Default.Warning, stringResource(SettingsRes.string.ai_device_needs, languageNameInText(device.target)), wrong = true)
}

@Composable
private fun problemState(problem: ProviderProblem, since: Long): String = when (problem) {
    ProviderProblem.UNREACHABLE -> silentSince(since)
    ProviderProblem.KEY_REJECTED -> stringResource(SettingsRes.string.ai_provider_state_rejected)
    ProviderProblem.MODEL_NOT_FOUND -> stringResource(SettingsRes.string.ai_provider_state_no_model)
    ProviderProblem.REFUSED -> stringResource(SettingsRes.string.ai_provider_state_refused)
    ProviderProblem.BAD_ANSWER -> stringResource(SettingsRes.string.ai_provider_state_bad_answer)
    ProviderProblem.ADDRESS_HIDDEN -> stringResource(SettingsRes.string.ai_provider_state_hidden)
}

@Composable
private fun silentSince(millis: Long): String {
    val zone = systemTimeZone()
    val day = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
    val today = Clock.System.now().toLocalDateTime(zone).date
    return when (day.daysUntil(today)) {
        0 -> stringResource(SettingsRes.string.ai_provider_state_silent_time, clockTime(millis))
        1 -> stringResource(SettingsRes.string.ai_provider_state_silent_yesterday)
        else -> stringResource(SettingsRes.string.ai_provider_state_silent_time, localizedDate(day, TextLength.MEDIUM))
    }
}

/** What the test of [form] says; what is wrong with one field shows under that field instead. */
@Composable
internal fun TestNotice(test: ProviderTest, form: ProviderForm, onStop: () -> Unit) {
    val stop: @Composable RowScope.() -> Unit = { NoticeAction(stringResource(SettingsRes.string.ai_provider_stop), onClick = onStop) }
    val running = stringResource(SettingsRes.string.ai_provider_testing)
    when (test) {
        ProviderTest.AskingModels -> ProviderNotice(Icons.Outlined.Dns, running, stringResource(SettingsRes.string.ai_provider_testing_models), busy = true, actions = stop)
        is ProviderTest.AskingModel -> ProviderNotice(Icons.Outlined.Dns, running, stringResource(SettingsRes.string.ai_provider_testing_model, modelLabel(test.model, form)), busy = true, actions = stop)
        is ProviderTest.Connected -> ConnectedNotice(test, form)
        is ProviderTest.Failed -> FailedNotice(test.problem, form)
        ProviderTest.LimitReached -> ProviderNotice(Icons.Default.Warning, stringResource(SettingsRes.string.ai_provider_limit_title), stringResource(SettingsRes.string.ai_provider_limit_text), NoticeTone.ERROR)
        is ProviderTest.Invalid -> Unit
    }
}

private fun modelLabel(id: String, form: ProviderForm): String = form.models.firstOrNull { it.id == id }?.name ?: form.draft.modelName.takeIf { form.draft.model == id } ?: id

@Composable
private fun ConnectedNotice(test: ProviderTest.Connected, form: ProviderForm) {
    val model = test.model
    if (model != null && form.draft.external && !form.allowed) {
        return ProviderNotice(Icons.Default.Lock, stringResource(SettingsRes.string.ai_provider_state_waiting), stringResource(SettingsRes.string.ai_provider_waiting_text))
    }
    val text = when {
        model == null -> stringResource(SettingsRes.string.ai_provider_connected_no_model)
        form.sent().key != null -> stringResource(SettingsRes.string.ai_provider_connected_key, modelLabel(model, form), seconds(test.millis))
        else -> stringResource(SettingsRes.string.ai_provider_connected_no_key, modelLabel(model, form), seconds(test.millis))
    }
    ProviderNotice(Icons.Default.Check, stringResource(SettingsRes.string.ai_provider_connected), text, NoticeTone.GOOD)
}

/** [millis] in seconds with one decimal, never less than a tenth. */
@Composable
private fun seconds(millis: Long): String {
    val tenths = ((millis + 50) / 100).coerceAtLeast(1)
    return stringResource(SettingsRes.string.ai_provider_seconds, tenths / 10, tenths % 10)
}

@Composable
private fun FailedNotice(problem: ProviderProblem, form: ProviderForm) {
    val (title, text) = when (problem) {
        ProviderProblem.UNREACHABLE -> SettingsRes.string.ai_provider_silent_title to when {
            form.draft.external -> SettingsRes.string.ai_provider_silent_outside

            // why: Android and iOS refuse the request, so no check of the server would help
            !LocalDesktop.current && form.draft.baseUrl.trim().startsWith("http://", ignoreCase = true) -> SettingsRes.string.ai_provider_http_desktop

            else -> SettingsRes.string.ai_provider_silent_local
        }

        ProviderProblem.KEY_REJECTED -> if (form.sent().key == null) SettingsRes.string.ai_provider_rejected_none_title to SettingsRes.string.ai_provider_rejected_none_text else SettingsRes.string.ai_provider_state_rejected to SettingsRes.string.ai_provider_rejected_text

        ProviderProblem.MODEL_NOT_FOUND -> SettingsRes.string.ai_provider_state_no_model to SettingsRes.string.ai_provider_no_model_text

        ProviderProblem.REFUSED -> SettingsRes.string.ai_provider_refused_title to SettingsRes.string.ai_provider_refused_text

        ProviderProblem.BAD_ANSWER -> SettingsRes.string.ai_provider_bad_answer_title to SettingsRes.string.ai_provider_bad_answer_text

        ProviderProblem.ADDRESS_HIDDEN -> SettingsRes.string.ai_provider_hidden_title to SettingsRes.string.ai_provider_hidden_text
    }
    ProviderNotice(Icons.Default.Warning, stringResource(title), stringResource(text), NoticeTone.ERROR)
}
