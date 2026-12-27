package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_DEFAULT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_ai
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_allow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description_running
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_history_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_key
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_made
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_model
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_never
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_no_answer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_no_answer_unnamed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_original_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_provider_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_running
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_stopped
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_too_long
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translation_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_translation
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private val ChipMenuWidth = 280.dp

/**
 * What the title of a page is, under it (docs/ui.md): asked for, on its way, translated by AI, the original, or failed. The chip of a translation opens
 * the languages of the title, what is known about the translation and the way to do it again or never for this source. [onTranslate] runs when
 * the person asks for the title, for a page whose list follows it.
 */
@Composable
fun AiTitleChip(field: AiField, modifier: Modifier = Modifier, onTranslate: () -> Unit = {}) {
    val translator = LocalMetadataTranslator.current ?: return
    val state = field.state
    var open by remember(field.key) { mutableStateOf(false) }
    var about by remember(field.key) { mutableStateOf<TranslationHistory?>(null) }
    var picker by remember(field.key) { mutableStateOf(false) }
    val notices = LocalNotices.current
    // why: the menu closes at once, and a scope of its own would end with it
    val scope = rememberCoroutineScope()

    fun translate() {
        onTranslate()
        translator.translate(field.key, field.title)
    }
    Box(modifier) {
        when (state.status) {
            FieldStatus.OFFERED -> ChipSurface(stringResource(CoreRes.string.ai_text_translate), Icons.Default.Translate) { translate() }

            FieldStatus.RUNNING -> {
                val cancel = stringResource(CoreRes.string.ai_text_cancel)
                ChipSurface(stringResource(CoreRes.string.ai_text_running), icon = null, Modifier.semantics { onClick(cancel, null) }, trailing = Icons.Default.Close) { translator.cancel(field.key) }
            }

            FieldStatus.DONE -> {
                val language = field.languages?.current ?: state.language
                val label = if (field.shown != null) stringResource(CoreRes.string.ai_text_done) else stringResource(CoreRes.string.ai_text_original_in, languageName(language))
                ChipSurface(label, Icons.Default.Translate, trailing = Icons.Default.ArrowDropDown) { open = true }
            }

            FieldStatus.FAILED -> ChipSurface(stringResource(CoreRes.string.ai_text_failed), Icons.Default.Warning, trailing = Icons.Default.ArrowDropDown, error = true) { open = true }

            FieldStatus.OFF -> ChipSurface(stringResource(CoreRes.string.ai_text_original_in, languageName(state.language)), Icons.Default.Translate, trailing = Icons.Default.ArrowDropDown) { open = true }
        }
        if (open) {
            ChipMenu(field, translator, ::translate, { about = state.entry }, { picker = true }, { value -> scope.launch { notices.switchSource(field, translator, value) } }) { open = false }
        }
    }
    about?.let { AboutTranslationDialog(it) { about = null } }
    if (picker) {
        LanguagePicker(stringResource(CoreRes.string.title_language_more), field.languages?.moreLanguages.orEmpty(), field.languages?.current ?: state.language, { picker = false }) {
            picker = false
            translator.showPageOriginal(field.key, true)
            field.languages?.onPick?.invoke(it)
        }
    }
}

/** The chip itself; without an [icon] the work is running. */
@Composable
private fun ChipSurface(label: String, icon: ImageVector?, modifier: Modifier = Modifier, trailing: ImageVector? = null, error: Boolean = false, onClick: () -> Unit) {
    val tone = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    AssistChip(
        onClick,
        { Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
        modifier.testTag("ai-title-chip"),
        leadingIcon = { if (icon == null) CircularProgressIndicator(Modifier.size(AssistChipDefaults.IconSize), strokeWidth = 2.dp) else Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
        trailingIcon = trailing?.let { { Icon(it, null, Modifier.size(AssistChipDefaults.IconSize)) } },
        colors = AssistChipDefaults.assistChipColors(labelColor = tone, leadingIconContentColor = tone, trailingIconContentColor = tone),
        border = BorderStroke(1.dp, if (error) tone else MaterialTheme.colorScheme.outlineVariant),
    )
}

private class ChipLine(val label: String, val icon: ImageVector?, val picked: Boolean = false, val error: Boolean = false, val detail: String? = null, val onClick: (() -> Unit)?)

/** The menu of [AiTitleChip]: the languages of the title, or why it is not translated, then what to do about it and the source. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChipMenu(field: AiField, translator: MetadataTranslator, onTranslate: () -> Unit, onAbout: () -> Unit, onMore: () -> Unit, onSource: (String) -> Unit, onDismiss: () -> Unit) {
    val state = field.state
    val nav = LocalShell.current.nav
    val provider = ChipLine(stringResource(CoreRes.string.ai_text_provider_open), Icons.Outlined.Dns) { nav.openTranslation(TranslationFocus.Provider) }
    val never = ChipLine(stringResource(CoreRes.string.ai_text_never, field.sourceName), Icons.Default.VisibilityOff) { onSource(AI_FOR_SOURCE_NEVER) }
    val failure = state.failure?.let { ChipLine(failureText(it, translator), Icons.Default.Warning, error = true, onClick = null) }
    val groups = when (state.status) {
        FieldStatus.OFF -> listOf(listOf(ChipLine(stringResource(CoreRes.string.ai_text_allow, field.sourceName), Icons.Default.Translate) { onSource(AI_FOR_SOURCE_DEFAULT) }))

        FieldStatus.FAILED -> listOf(listOfNotNull(failure, ChipLine(stringResource(CoreRes.string.error_try_again), Icons.Default.Refresh, onClick = onTranslate), provider), listOf(never))

        else -> listOf(
            languageLines(field, translator, onMore),
            listOfNotNull(
                failure,
                ChipLine(stringResource(CoreRes.string.ai_text_about), Icons.Outlined.Info, onClick = onAbout),
                ChipLine(stringResource(CoreRes.string.ai_text_again), Icons.Default.Refresh, onClick = onTranslate),
                provider.takeIf { failure != null },
            ),
            listOf(never),
        )
    }
    // why: a menu is a window of its own, whose input mode does not say how it was opened
    val opener = LocalInputModeManager.current
    DropdownMenuPopup(true, onDismiss) {
        MenuColumn(opener, onDismiss, Modifier.width(ChipMenuWidth).testTag("ai-title-menu")) {
            groups.forEachIndexed { i, lines ->
                MenuGroup(i, groups.size) {
                    lines.forEachIndexed { n, line -> ChipMenuLine(line, MenuDefaults.itemShape(n, lines.size).shape, onDismiss) }
                }
            }
        }
    }
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.ChipMenuLine(line: ChipLine, shape: Shape, onDismiss: () -> Unit) {
    val run = line.onClick
    if (run == null) {
        val tone = if (line.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        Row(Modifier.fillMaxWidth().padding(MenuDefaults.DropdownMenuItemContentPadding).padding(vertical = Spacing.md), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
            line.icon?.let { Icon(it, null, Modifier.size(MenuDefaults.LeadingIconSize), tint = tone) }
            Text(line.label, color = tone, style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    MenuItem(line.label, line.icon, shape, if (line.picked) Modifier.semantics { selected = true } else Modifier, detail = line.detail, trailing = if (line.picked) ({ Icon(Icons.Default.Check, null, Modifier.size(MenuDefaults.TrailingIconSize)) }) else null) {
        onDismiss()
        run()
    }
}

/** The translation by AI, then what the source has: each language it can show, or the original alone. */
@Composable
private fun languageLines(field: AiField, translator: MetadataTranslator, onMore: () -> Unit): List<ChipLine> {
    val state = field.state
    val byAi = field.shown != null
    val languages = field.languages
    val own = languages?.choices.orEmpty().ifEmpty { listOf(state.language) }
    val original = stringResource(CoreRes.string.ai_text_original)
    return buildList {
        add(ChipLine(languageName(state.target), null, byAi, detail = stringResource(CoreRes.string.ai_text_ai)) { translator.showPageOriginal(field.key, false) })
        own.forEach { tag ->
            val picked = !byAi && (own.size == 1 || sameLanguage(tag, languages?.current))
            add(
                ChipLine(languageName(tag), null, picked, detail = original.takeIf { sameLanguage(tag, state.language) }) {
                    translator.showPageOriginal(field.key, true)
                    if (own.size > 1) languages?.onPick?.invoke(tag)
                },
            )
        }
        if (languages?.moreLanguages.orEmpty().isNotEmpty()) add(ChipLine(stringResource(CoreRes.string.title_language_more), Icons.Default.Translate, onClick = onMore))
    }
}

/** A page's language is that of its title and its description, so both go back together. */
private fun MetadataTranslator.showPageOriginal(title: FieldKey, original: Boolean) = TranslatedField.entries.forEach { showOriginal(title.copy(field = it), original) }

/** Sets what AI does with the source of [field]; turning it off can be undone. */
private suspend fun Notices.switchSource(field: AiField, translator: MetadataTranslator, value: String) {
    val before = translator.setSource(field.key.source, value)
    if (value == AI_FOR_SOURCE_NEVER) showSuspending(getString(CoreRes.string.ai_text_stopped, field.sourceName), getString(CoreRes.string.player_undo)) { translator.setSource(field.key.source, before) }
}

/** Why a text was not translated, in words. */
@Composable
private fun failureText(failure: TranslationFailure, translator: MetadataTranslator): String {
    var provider by remember { mutableStateOf("") }
    LaunchedEffect(translator) { provider = translator.providerName() }
    return when (failure) {
        TranslationFailure.LIMIT -> stringResource(CoreRes.string.ai_text_limit)
        TranslationFailure.TOO_LONG -> stringResource(CoreRes.string.ai_text_too_long)
        TranslationFailure.NO_ANSWER -> if (provider.isEmpty()) stringResource(CoreRes.string.ai_text_no_answer_unnamed) else stringResource(CoreRes.string.ai_text_no_answer, provider)
    }
}

/** Under a description: the way to translate it, that it is on its way, or what it is and the way back (docs/ui.md). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiDescriptionLine(field: AiField, modifier: Modifier = Modifier) {
    val translator = LocalMetadataTranslator.current ?: return
    val state = field.state
    if (state.status == FieldStatus.OFF) return
    val translate = { translator.translate(field.key, field.title) }
    val tone = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(modifier.testTag("ai-description"), Arrangement.spacedBy(Spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        when (state.status) {
            FieldStatus.OFFERED -> TextButton(translate) {
                Icon(Icons.Default.Translate, null, Modifier.padding(end = Spacing.sm).size(18.dp))
                Text(stringResource(CoreRes.string.ai_text_description))
            }

            FieldStatus.RUNNING -> {
                LineLabel(stringResource(CoreRes.string.ai_text_description_running)) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) }
                val cancel = stringResource(CoreRes.string.ai_text_cancel)
                IconAction(Icons.Default.Close, cancel, { translator.cancel(field.key) }, tint = tone)
            }

            FieldStatus.DONE -> {
                val shown = field.shown != null
                LineLabel(if (shown) stringResource(CoreRes.string.ai_text_done) else stringResource(CoreRes.string.ai_text_original_in, languageName(state.language))) {
                    Icon(Icons.Default.Translate, null, Modifier.size(16.dp), tint = tone)
                }
                TextButton({ translator.showOriginal(field.key, shown) }) {
                    Text(stringResource(if (shown) CoreRes.string.title_language_show_original else CoreRes.string.title_language_show_translation))
                }
            }

            FieldStatus.FAILED -> {
                LineLabel(if (state.failure == TranslationFailure.NO_ANSWER) stringResource(CoreRes.string.ai_text_description_failed) else failureText(state.failure ?: TranslationFailure.NO_ANSWER, translator)) {
                    Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                }
                TextButton(translate) { Text(stringResource(CoreRes.string.error_try_again)) }
            }

            FieldStatus.OFF -> Unit
        }
    }
}

@Composable
private fun LineLabel(text: String, icon: @Composable () -> Unit) = Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
    icon()
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Both texts of [entry], who made the translation and when, and the way to it in the history (docs/ui.md). */
@Composable
fun AboutTranslationDialog(entry: TranslationHistory, onDismiss: () -> Unit) {
    val nav = LocalShell.current.nav
    AdaptiveDialog(
        title = stringResource(CoreRes.string.ai_text_about),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
        dismissButton = {
            FilledTonalButton({
                onDismiss()
                nav.openTranslation(TranslationFocus.Entry(entry.id))
            }) { Text(stringResource(CoreRes.string.ai_text_history_open)) }
        },
        tag = "about-translation",
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
            Compared(entry.sourceText, stringResource(CoreRes.string.ai_text_original_in, languageName(entry.sourceLanguage)), translated = false)
            Compared(entry.result, stringResource(CoreRes.string.ai_text_translation_in, languageName(entry.targetLanguage)), translated = true)
            Column(Modifier.padding(top = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
                Fact(stringResource(CoreRes.string.ai_text_made), localizedDateTime(Instant.fromEpochMilliseconds(entry.createdAtMillis), TimeZone.currentSystemDefault(), TextLength.MEDIUM, TextLength.SHORT))
                Fact(stringResource(CoreRes.string.ai_provider), entry.provider)
                Fact(stringResource(CoreRes.string.ai_text_model), entry.model)
                listOfNotNull(entry.credentialAlias, entry.credentialVersion).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Fact(stringResource(CoreRes.string.ai_text_key), it) }
            }
        }
    }
}

@Composable
private fun Compared(text: String, what: String, translated: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, if (translated) scheme.secondaryContainer else scheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), Arrangement.spacedBy(Spacing.xs)) {
            Text(text, style = MaterialTheme.typography.titleSmall)
            Text(what, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Spacing.sm)) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(2f), style = MaterialTheme.typography.labelLarge)
}
