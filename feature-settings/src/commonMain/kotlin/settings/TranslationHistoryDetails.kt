package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_both
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_description_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key_removed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key_version
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_no_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_open_work
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_saved_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_stop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_title_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_translating
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_translating_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_translation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLanguageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_not_here
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_again_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_no_answer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_no_answer_unnamed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_original_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translation_in
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Which of the two texts of a description shows. */
private enum class Compared { BOTH, ORIGINAL, TRANSLATION }

/** All that is known of [entry]: its work, both texts, what made it, and what can be done with it. */
@Composable
// why: another entry starts at its top with both texts
internal fun HistoryDetails(entry: TranslationHistory, state: TranslationHistoryState, events: TranslationHistoryEvents, links: HistoryLinks) = key(entry.id) {
    val blurred = LocalContentGate.current.visibilityOf(entry) != ContentVisibility.SHOW
    val again = state.again?.takeIf { it.id == entry.id }
    val translator = TranslatedField.entries.firstOrNull { it.id == entry.field }?.let { state.providers?.translatorOf(it) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = LocalGridMargin.current.coerceAtMost(Spacing.lg), top = Spacing.sm, end = Spacing.lg, bottom = Spacing.xl).testTag("history-details"),
        Arrangement.spacedBy(Spacing.lg),
    ) {
        Heading(entry, blurred)
        Texts(entry, blurred)
        when {
            again == null -> Unit
            again.failure == null -> Translating(events::stopTranslating)
            else -> NotTranslated(again.failure, translator?.let { translatorName(it.id, it.name) })
        }
        Facts(entry, state)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(Icons.Outlined.Save, null, Modifier.size(ButtonDefaults.IconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(SettingsRes.string.ai_history_saved_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val open = openerOf(entry, links)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Spacing.sm)) {
            val button = Modifier.weight(1f).fillMaxHeight().heightIn(min = Sizes.touchTarget)
            FilledTonalButton({ open?.invoke() }, button, enabled = open != null, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))
                Text(stringResource(SettingsRes.string.ai_history_open_work), textAlign = TextAlign.Center)
            }
            val running = state.again != null && state.again.failure == null
            // why: what the gate blurs is not sent, also when asked for, and neither is a kind of text that nobody translates
            FilledTonalButton({ events.translateAgain(entry.id) }, button, enabled = !running && !blurred && translator != null, contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) { Text(stringResource(CoreRes.string.ai_text_again), textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun Heading(entry: TranslationHistory, blurred: Boolean) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
    HistoryArt(entry, DETAIL_ART, blurred)
    Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.xs)) {
        Text(if (blurred) entry.shownTitle.masked() else entry.shownTitle, Modifier.sfwBlur(blurred).semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(if (entry.isTitle) SettingsRes.string.ai_history_title_translation else SettingsRes.string.ai_history_description_translation), style = MaterialTheme.typography.bodyMedium, color = muted)
        Text(localizedDateTime(Instant.fromEpochMilliseconds(entry.createdAtMillis), systemTimeZone(), TextLength.MEDIUM, TextLength.SHORT), style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

/** The original over its translation. A description is long, so one of the two can have the room alone. */
@Composable
private fun Texts(entry: TranslationHistory, blurred: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(TEXT_GAP)) {
    var shown by rememberSaveable { mutableStateOf(Compared.BOTH) }
    if (!entry.isTitle) ComparedPicker(shown) { shown = it }
    val round = MaterialTheme.shapes.large
    val small = MaterialTheme.shapes.extraSmall
    val both = shown == Compared.BOTH
    if (shown != Compared.TRANSLATION) {
        TextCard(
            stringResource(CoreRes.string.ai_text_original_in, sourceLanguageName(entry.sourceLanguage)),
            entry.sourceText,
            entry.isTitle,
            blurred,
            translated = false,
            if (both) round.copy(bottomStart = small.bottomStart, bottomEnd = small.bottomEnd) else round,
        )
    }
    if (shown != Compared.ORIGINAL) {
        TextCard(
            stringResource(CoreRes.string.ai_text_translation_in, languageName(entry.targetLanguage)),
            entry.result,
            entry.isTitle,
            blurred,
            translated = true,
            if (both) round.copy(topStart = small.topStart, topEnd = small.topEnd) else round,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComparedPicker(shown: Compared, onShow: (Compared) -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = Spacing.md).height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    Compared.entries.forEach { choice ->
        val (label, shapes) = when (choice) {
            Compared.BOTH -> SettingsRes.string.ai_history_both to ButtonGroupDefaults.connectedLeadingButtonShapes()
            Compared.ORIGINAL -> SettingsRes.string.ai_history_original to ButtonGroupDefaults.connectedMiddleButtonShapes()
            Compared.TRANSLATION -> SettingsRes.string.ai_history_translation to ButtonGroupDefaults.connectedTrailingButtonShapes()
        }
        ToggleButton(
            choice == shown,
            { onShow(choice) },
            Modifier.weight(1f).fillMaxHeight().heightIn(min = Sizes.touchTarget).semantics { role = Role.RadioButton },
            shapes = shapes,
            contentPadding = PaddingValues(horizontal = Spacing.sm),
        ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun TextCard(label: String, text: String, title: Boolean, blurred: Boolean, translated: Boolean, shape: Shape) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape, if (translated) scheme.secondaryContainer else scheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), Arrangement.spacedBy(Spacing.sm)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (translated) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
            Text(if (blurred) text.masked() else text, Modifier.sfwBlur(blurred), style = if (title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Translating(onStop: () -> Unit) = Notice(onStop, { CircularProgressIndicator(Modifier.size(24.dp)) }, stringResource(SettingsRes.string.ai_history_translating), stringResource(SettingsRes.string.ai_history_translating_body))

/** Why the text was not translated again; [provider] is the name of the one in use. */
@Composable
private fun NotTranslated(failure: TranslationFailure, provider: String?) = Notice(
    null,
    { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
    stringResource(CoreRes.string.ai_text_again_failed),
    when {
        failure == TranslationFailure.LIMIT -> stringResource(CoreRes.string.ai_text_limit)
        failure == TranslationFailure.DEVICE -> stringResource(CoreRes.string.ai_device_failed)
        failure == TranslationFailure.NOT_DOWNLOADED -> stringResource(CoreRes.string.ai_device_not_here)
        provider == null -> stringResource(CoreRes.string.ai_text_no_answer_unnamed)
        else -> stringResource(CoreRes.string.ai_text_no_answer, provider)
    },
)

@Composable
private fun Notice(onStop: (() -> Unit)?, icon: @Composable () -> Unit, title: String, text: String) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHigh) {
    Row(Modifier.padding(Spacing.lg), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
        icon()
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onStop != null) TextButton(onStop) { Text(stringResource(SettingsRes.string.ai_history_stop)) }
    }
}

@Composable
private fun Facts(entry: TranslationHistory, state: TranslationHistoryState) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val alias = entry.credentialAlias
    Fact(stringResource(SettingsRes.string.ai_history_source), sourceLabel(entry.source, state.extensions))
    Fact(stringResource(SettingsRes.string.ai_history_provider), translatorName(entry.providerId, entry.provider))
    Fact(stringResource(SettingsRes.string.ai_history_model), entry.model)
    Fact(
        stringResource(SettingsRes.string.ai_history_key),
        when {
            alias == null -> stringResource(SettingsRes.string.ai_history_no_key)
            state.providers?.keyGone(entry) == true -> stringResource(SettingsRes.string.ai_history_key_removed, alias)
            else -> alias
        },
    )
    entry.credentialVersion?.let { Fact(stringResource(SettingsRes.string.ai_history_key_version), "v$it") }
}

/** Whether the provider that made [entry] is gone, or holds no key now. A key that took the place of the entry's shows by its version. */
private fun List<SavedProvider>.keyGone(entry: TranslationHistory): Boolean = firstOrNull { it.id == entry.providerId }?.key?.saved != true

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Spacing.sm)) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(2f), style = MaterialTheme.typography.labelLarge)
}

private val DETAIL_ART = 72.dp
private val TEXT_GAP = 2.dp
