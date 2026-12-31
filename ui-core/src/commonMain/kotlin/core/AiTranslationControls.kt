package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_DEFAULT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_not_here
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_again_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_ai
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_allow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_description_running
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done_change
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_running_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_see_why
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_stopped
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_title_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translation_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.language_unknown
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_pick
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private val MenuWidth = 280.dp

/**
 * The one control of a page's language, beside its name (docs/ui.md): plain while the source's text shows, filled while AI's does, with progress while a text is on
 * its way and in the error colour after a failure. Its menu picks the language of the title and the description together, from AI and from the source ([languages]),
 * and has what AI can do for the page. Draw it only where [AiTexts.offers]. [onTranslate] runs when the person asks for the title, for a page whose list follows it,
 * with the language they named where this device had to ask for it.
 */
@Composable
fun TranslateAction(texts: AiTexts, languages: TitleLanguageUi, modifier: Modifier = Modifier, onTranslate: (from: String?) -> Unit = {}) {
    val translator = LocalMetadataTranslator.current
    var open by remember(languages.key) { mutableStateOf(false) }
    var about by remember(languages.key) { mutableStateOf<TranslationHistory?>(null) }
    var picker by remember(languages.key) { mutableStateOf(false) }
    var lacking by remember(languages.key) { mutableStateOf<List<AiField>>(emptyList()) }
    val notices = LocalNotices.current
    // why: the menu closes at once, and a scope of its own would end with it
    val scope = rememberCoroutineScope()
    Box(modifier) {
        TranslateButton(texts, languages) { open = true }
        if (open) {
            val ai = translator?.let { PageTranslator(texts.fields, it, { lacking = it }, onTranslate) }
            TranslateMenu(
                texts.fields,
                languages,
                ai,
                TranslateMenuEvents(
                    about = { about = it },
                    more = { picker = true },
                    source = { field, value -> scope.launch { if (translator != null) notices.switchSource(field, translator, value) } },
                ),
            ) { open = false }
        }
    }
    about?.let { AboutTranslationDialog(it) { about = null } }
    // why: a dialog closes, which empties the list, before it says that the person agreed
    val asked = lacking
    if (translator != null && asked.isNotEmpty()) {
        DeviceNeeds(asked, translator.languages, { lacking = emptyList() }) { from ->
            PageTranslator(texts.fields, translator, {}, onTranslate).start(asked, from)
            lacking = emptyList()
        }
    }
    if (picker) {
        LanguagePicker(stringResource(CoreRes.string.title_language_more), languages.moreLanguages, languages.current.orEmpty(), { picker = false }) {
            picker = false
            translator?.let { t -> PageTranslator(texts.fields, t, {}, onTranslate).leave() }
            languages.onPick(it)
        }
    }
}

/** The button of [TranslateAction], whose label says the state. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TranslateButton(texts: AiTexts, languages: TitleLanguageUi, onClick: () -> Unit) {
    val fields = texts.fields
    val scheme = MaterialTheme.colorScheme
    val byAi = fields.any { it.shown != null }
    val running = fields.any { it.state.status == FieldStatus.RUNNING }
    val failed = fields.filter { it.state.failure != null }
    val busy = running || languages.loading
    val language = languages.current ?: statedLanguage(fields)?.takeIf { languages.sent == null }
    val label = when {
        running -> stringResource(CoreRes.string.ai_text_running_change)
        failed.isNotEmpty() -> stringResource(CoreRes.string.ai_text_see_why, stringResource(headline(failed, fields)))
        byAi -> stringResource(CoreRes.string.ai_text_done_change)
        language != null -> stringResource(CoreRes.string.title_language_change, languageName(language))
        else -> stringResource(CoreRes.string.title_language_pick)
    }
    val content = when {
        failed.isNotEmpty() && !busy -> scheme.error
        byAi -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val icon = Modifier.size(IconButtonDefaults.extraSmallIconSize)
    Tip(label) {
        // why: the extra small button, so it does not compete with the title beside it; its touch target stays at the minimum
        FilledTonalIconButton(
            onClick,
            IconButtonDefaults.shapes(IconButtonDefaults.extraSmallRoundShape, IconButtonDefaults.extraSmallPressedShape),
            Modifier.testTag("translate-action").semantics { liveRegion = LiveRegionMode.Polite }.minimumInteractiveComponentSize().size(IconButtonDefaults.extraSmallContainerSize()),
            colors = IconButtonDefaults.filledTonalIconButtonColors(if (byAi) scheme.surfaceContainerHigh else Color.Transparent, content),
        ) {
            when {
                busy -> Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp).testTag("translate-progress"), strokeWidth = 2.dp)
                    Icon(Icons.Default.Translate, label, Modifier.size(16.dp))
                }

                failed.isNotEmpty() -> BadgedBox({ Badge(Modifier.clearAndSetSemantics {}) }) { Icon(Icons.Default.Translate, label, icon) }

                else -> Icon(Icons.Default.Translate, label, icon)
            }
        }
    }
}

/** The name of the language a translation was made from, which the source may not have said. */
@Composable
fun sourceLanguageName(tag: String): String = if (tag == UNKNOWN_LANGUAGE) stringResource(CoreRes.string.language_unknown) else languageName(tag)

/** The language the source gave for the page's text, or null when it said none. */
private fun statedLanguage(fields: List<AiField>): String? = fields.firstOrNull()?.state?.language?.takeIf { it != UNKNOWN_LANGUAGE }

/** Says which of a page's [fields] are not translated: those that [failed]. */
private fun headline(failed: List<AiField>, fields: List<AiField>): StringResource = when {
    failed.all { it.state.entry != null } -> CoreRes.string.ai_text_again_failed
    failed.size == fields.size -> CoreRes.string.ai_text_failed
    failed.first().key.field == TranslatedField.TITLE -> CoreRes.string.ai_text_title_failed
    else -> CoreRes.string.ai_text_description_failed
}

/** What the menu asks of [translator]: a page has one language, so each of these goes for all of its [fields]. [onLacking] gets those that this device has to ask something for. */
private class PageTranslator(private val fields: List<AiField>, val translator: MetadataTranslator, private val onLacking: (List<AiField>) -> Unit, private val onTranslate: (from: String?) -> Unit) {
    /** Translates [which], and shows what is translated already. */
    fun translate(which: List<AiField>) {
        show()
        val (lacking, ready) = which.partition { it.state.need != null }
        if (ready.isNotEmpty()) start(ready, from = null)
        if (lacking.isNotEmpty()) onLacking(lacking)
    }

    /** Translates [which], [from] the language the person named where the source does not. */
    fun start(which: List<AiField>, from: String?) {
        if (which.any { it.key.field == TranslatedField.TITLE }) onTranslate(from)
        which.forEach { translator.translate(it.key, it.title, it.work, from) }
    }

    fun show() = fields.filter { it.state.entry != null }.forEach { translator.showOriginal(it.key, false) }

    /** Back to the text of the source: what is still on its way must not take its place. */
    fun leave() {
        fields.forEach { translator.showOriginal(it.key, true) }
        cancel()
    }

    fun cancel() = fields.filter { it.state.status == FieldStatus.RUNNING }.forEach { translator.cancel(it.key) }
}

private class TranslateMenuEvents(val about: (TranslationHistory) -> Unit, val more: () -> Unit, val source: (AiField, String) -> Unit)

/** A line of the menu, a language being [picked] or not; without [onClick] it only says something, [detail] under it. */
private class TranslateLine(val label: String, val icon: ImageVector?, val picked: Boolean? = null, val error: Boolean = false, val detail: String? = null, val onClick: (() -> Unit)?)

/** The languages, then what AI can do for the page, then what it may do for the source. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TranslateMenu(fields: List<AiField>, languages: TitleLanguageUi, ai: PageTranslator?, events: TranslateMenuEvents, onDismiss: () -> Unit) {
    val source = fields.firstOrNull()?.takeIf { ai != null }?.let { field ->
        if (field.state.status == FieldStatus.OFF) {
            TranslateLine(stringResource(CoreRes.string.ai_text_allow, field.sourceName), Icons.Default.Translate) { events.source(field, AI_FOR_SOURCE_DEFAULT) }
        } else {
            TranslateLine(stringResource(CoreRes.string.ai_text_never, field.sourceName), Icons.Default.VisibilityOff) { events.source(field, AI_FOR_SOURCE_NEVER) }
        }
    }
    val groups = listOf(languageLines(fields, languages, ai, events.more), ai?.let { aiLines(fields, it, events.about) }.orEmpty(), listOfNotNull(source)).filter { it.isNotEmpty() }
    // why: a menu is a window of its own, whose input mode does not say how it was opened
    val opener = LocalInputModeManager.current
    DropdownMenuPopup(true, onDismiss) {
        MenuColumn(opener, onDismiss, Modifier.width(MenuWidth).testTag("translate-menu")) {
            groups.forEachIndexed { i, lines ->
                MenuGroup(i, groups.size) {
                    lines.forEachIndexed { n, line -> TranslateMenuLine(line, MenuDefaults.itemShape(n, lines.size).shape, onDismiss) }
                }
            }
        }
    }
}

// why: the ColumnScope receiver keeps a menu line from being placed outside the menu's column
@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.TranslateMenuLine(line: TranslateLine, shape: Shape, onDismiss: () -> Unit) {
    val run = line.onClick
    if (run == null) {
        val scheme = MaterialTheme.colorScheme
        val tone = if (line.error) scheme.error else scheme.onSurface
        Row(Modifier.fillMaxWidth().padding(MenuDefaults.DropdownMenuItemContentPadding).padding(start = Spacing.xs, top = Spacing.md, bottom = Spacing.md).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            line.icon?.let { Icon(it, null, Modifier.size(MenuDefaults.LeadingIconSize), tint = tone) }
            Column {
                Text(line.label, color = tone, style = MaterialTheme.typography.labelLarge)
                line.detail?.let { Text(it, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
        }
        return
    }
    MenuItem(line.label, line.icon, shape, if (line.picked == null) Modifier else Modifier.semantics { selected = line.picked }, detail = line.detail, trailing = if (line.picked == true) ({ Icon(Icons.Default.Check, null, Modifier.size(MenuDefaults.TrailingIconSize)) }) else null) {
        onDismiss()
        run()
    }
}

/** The translation by AI, then what the source has, then the way to translate what is not yet. */
@Composable
private fun languageLines(fields: List<AiField>, languages: TitleLanguageUi, ai: PageTranslator?, onMore: () -> Unit): List<TranslateLine> {
    val byAi = fields.any { it.shown != null }
    val given = statedLanguage(fields)
    val original = languages.original ?: given
    val listed = languages.listed.ifEmpty { listOfNotNull(given) }
    val shown = languages.shown ?: given.takeIf { languages.current == null && languages.sent == null }?.let(listed::find)
    val offered = fields.filter { it.state.status == FieldStatus.OFFERED }
    return buildList {
        fields.firstNotNullOfOrNull { it.state.entry }?.let { entry ->
            add(TranslateLine(languageName(entry.targetLanguage), null, byAi, detail = stringResource(CoreRes.string.ai_text_ai)) { ai?.show() })
        }
        languages.sent?.let { back ->
            add(
                TranslateLine(stringResource(CoreRes.string.ai_text_source), null, !byAi && languages.current == null) {
                    ai?.leave()
                    back()
                },
            )
        }
        // why: a source that names no language has none to list, and the way back from the translation is still wanted
        if (languages.sent == null && listed.isEmpty() && fields.any { it.state.entry != null }) {
            add(TranslateLine(stringResource(CoreRes.string.ai_text_original), null, !byAi) { ai?.leave() })
        }
        listed.forEach { tag ->
            val origin = if (sameLanguage(tag, original)) CoreRes.string.ai_text_original else CoreRes.string.ai_text_source
            add(
                TranslateLine(languageName(tag), null, !byAi && tag == shown, detail = stringResource(origin)) {
                    ai?.leave()
                    if (tag != shown) languages.onPick(tag)
                },
            )
        }
        if (languages.long) add(TranslateLine(stringResource(CoreRes.string.title_language_more), Icons.Default.Language, onClick = onMore))
        if (ai != null && offered.isNotEmpty()) {
            val label = if (offered.any { it.key.field == TranslatedField.TITLE }) CoreRes.string.ai_text_translate else CoreRes.string.ai_text_description
            add(TranslateLine(stringResource(label), Icons.Default.Translate) { ai.translate(offered) })
        }
    }
}

/** What went wrong and the way to try again, what is on its way, and what is known about the translation there is. */
@Composable
private fun aiLines(fields: List<AiField>, ai: PageTranslator, onAbout: (TranslationHistory) -> Unit): List<TranslateLine> {
    val nav = LocalShell.current.nav
    val failed = fields.filter { it.state.failure != null }
    val running = fields.filter { it.state.status == FieldStatus.RUNNING }
    val done = fields.filter { it.state.status == FieldStatus.DONE && it.state.failure == null }
    return buildList {
        failed.groupBy { it.state.failure }.forEach { (reason, of) ->
            if (reason != null) add(TranslateLine(stringResource(headline(of, fields)), Icons.Default.Warning, error = true, detail = failureText(reason, of.map { it.key.field }, ai.translator), onClick = null))
        }
        if (failed.isNotEmpty()) {
            add(TranslateLine(stringResource(CoreRes.string.error_try_again), Icons.Default.Refresh) { ai.translate(failed) })
            add(TranslateLine(stringResource(CoreRes.string.ai_text_provider_open), Icons.Outlined.Dns) { nav.openTranslation(TranslationFocus.Provider) })
        }
        if (running.isNotEmpty()) {
            val label = if (running.any { it.key.field == TranslatedField.TITLE }) CoreRes.string.ai_text_running else CoreRes.string.ai_text_description_running
            add(TranslateLine(stringResource(label), Icons.Default.Translate, onClick = null))
            add(TranslateLine(stringResource(CoreRes.string.ai_text_cancel), Icons.Default.Close, onClick = ai::cancel))
        }
        fields.firstNotNullOfOrNull { it.state.entry }?.let { entry -> add(TranslateLine(stringResource(CoreRes.string.ai_text_about), Icons.Outlined.Info) { onAbout(entry) }) }
        if (done.isNotEmpty()) add(TranslateLine(stringResource(CoreRes.string.ai_text_again), Icons.Default.Refresh) { ai.translate(done) })
    }
}

/** Sets what AI does with the source of [field]; turning it off can be undone. */
private suspend fun Notices.switchSource(field: AiField, translator: MetadataTranslator, value: String) {
    val before = translator.setSource(field.key.source, value)
    if (value == AI_FOR_SOURCE_NEVER) showSuspending(getString(CoreRes.string.ai_text_stopped, field.sourceName), getString(CoreRes.string.player_undo)) { translator.setSource(field.key.source, before) }
}

/** Why texts of the kinds in [fields] were not translated, in words. */
@Composable
fun failureText(failure: TranslationFailure, fields: List<TranslatedField>, translator: MetadataTranslator): String {
    var providers by remember { mutableStateOf<List<Pair<String?, String>>>(emptyList()) }
    LaunchedEffect(translator, fields) { providers = fields.map { translator.providerId(it) to translator.providerName(it) }.filter { (_, name) -> name.isNotEmpty() }.distinct() }
    val names = providers.map { (id, name) -> translatorName(id, name) }.joinToString()
    return when (failure) {
        TranslationFailure.LIMIT -> stringResource(CoreRes.string.ai_text_limit)
        TranslationFailure.DEVICE -> stringResource(CoreRes.string.ai_device_failed)
        TranslationFailure.NOT_DOWNLOADED -> stringResource(CoreRes.string.ai_device_not_here)
        TranslationFailure.NO_ANSWER -> if (names.isEmpty()) stringResource(CoreRes.string.ai_text_no_answer_unnamed) else stringResource(CoreRes.string.ai_text_no_answer, names)
    }
}

/**
 * A page's [title] in [style] with [action] ([TranslateAction]) after it, level with its first line and adding no height to it. On a phone's header ([edge]) the
 * button is at the end of the line, under the bar's own buttons, and its target reaches over the page's margin as theirs do.
 */
@Composable
fun TitleWithAction(style: TextStyle, action: (@Composable () -> Unit)?, modifier: Modifier = Modifier, edge: Boolean = false, title: @Composable (Modifier) -> Unit) {
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(modifier, Arrangement.spacedBy(Spacing.xs)) {
        title(Modifier.weight(1f, fill = edge && action != null))
        action?.let {
            Box(
                Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                    val height = line.roundToPx()
                    layout(placeable.width - if (edge) BAR_OVERHANG.roundToPx() else 0, height) { placeable.placeRelative(0, (height - placeable.height) / 2) }
                },
            ) { it() }
        }
    }
}

/** How much nearer the window's edge the last button of a bar is than the page's text. */
private val BAR_OVERHANG = 12.dp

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
                nav.openTranslationHistory(entry.id)
            }) { Text(stringResource(CoreRes.string.ai_text_history_open)) }
        },
        tag = "about-translation",
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
            Compared(entry.sourceText, stringResource(CoreRes.string.ai_text_original_in, sourceLanguageName(entry.sourceLanguage)), translated = false)
            Compared(entry.result, stringResource(CoreRes.string.ai_text_translation_in, languageName(entry.targetLanguage)), translated = true)
            Column(Modifier.padding(top = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
                Fact(stringResource(CoreRes.string.ai_text_made), localizedDateTime(Instant.fromEpochMilliseconds(entry.createdAtMillis), systemTimeZone(), TextLength.MEDIUM, TextLength.SHORT))
                Fact(stringResource(CoreRes.string.ai_provider), translatorName(entry.providerId, entry.provider))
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
