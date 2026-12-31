package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldTranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/** What translates titles, descriptions and comments (docs/library.md); null while AI is off or has no provider, and then nothing here does any work. */
val LocalMetadataTranslator = staticCompositionLocalOf<MetadataTranslator?> { null }

/** What the page of a work says of the titles in its list: all [original], or [asked] for by the person who translated the work's own, [from] the language they named where the source does not. */
@Immutable
data class PageTitles(val original: Boolean = false, val asked: Boolean = false, val from: String? = null)

/** The [PageTitles] of the page that a list is on. */
val LocalPageTitles = compositionLocalOf { PageTitles() }

/** A card's title, and whether AI [translated] it. */
@Immutable
data class CardText(val title: String, val translated: Boolean = false)

/** One title, description or comment of a page as its controls need it: how its translation stands, the [title] and [sourceName] its work goes by, and the [work] as history keeps it. */
@Immutable
class AiField(val key: FieldKey, val state: FieldTranslation, val title: String, val sourceName: String, val work: WorkInfo? = null) {
    val shown: String? get() = state.shown
}

/** The field of [item]'s [title][TranslatedField.TITLE] on a card, which may stand for a series. */
internal fun titleKey(item: PlayItem): FieldKey = FieldKey(item.source, item.itemId, if (item.kind == ItemKind.SERIES) TextVariantKind.SERIES else TextVariantKind.ITEM, TranslatedField.TITLE)

/** How the translation of [key] stands while [read] gives its text; null while there is none to make, or nothing to read. */
@Composable
private fun rememberTranslation(key: FieldKey?, text: Any?, asked: Boolean, from: String? = null, read: suspend (MetadataTranslator) -> FieldText?): FieldTranslation? {
    val translator = LocalMetadataTranslator.current
    if (translator == null || key == null) return null
    val state by remember(translator, key) { translator.state(key) }.collectAsStateWithLifecycle(remember(translator, key) { translator.stateNow(key) })
    val current by rememberUpdatedState(read)
    LaunchedEffect(translator, key, text, asked, from) { translator.watch(key, asked, from) { current(translator) } }
    return state
}

/** The [text] of a page's field, whose language the page knows; null while nothing can be translated. */
@Composable
fun rememberAiField(key: FieldKey?, text: FieldText?, sourceName: String): AiField? {
    val state = rememberTranslation(key.takeIf { text != null }, text, asked = false) { text }
    return if (key == null || text == null || state == null) null else AiField(key, state, text.title, sourceName, text.work)
}

/** The title and the description of one page, each null while it cannot be translated. */
@Immutable
class AiTexts(val title: AiField? = null, val description: AiField? = null) {
    val fields: List<AiField> = listOfNotNull(title, description)

    /** Whether [TranslateAction] has anything to choose or do: AI applies to a text of the page, or its source has more [languages]. */
    fun offers(languages: TitleLanguageUi): Boolean = fields.isNotEmpty() || languages.visible

    /** What the page shows of its texts: what AI translated over [text], the source's text in the language picked for it; [sent] is the title without either. */
    fun over(text: LocalizedText?, sent: String): LocalizedText? {
        val title = title?.shown
        val description = description?.shown
        return if (title == null && description == null) text else LocalizedText(title ?: text?.title ?: sent, description ?: text?.description)
    }
}

/**
 * The texts [input] of the page of [id] as AI may translate them (docs/library.md), beside the [languages] of its source; [work] is what history keeps of the page's
 * work. [visible] is whether the content gate shows the page.
 */
@Composable
fun rememberAiTexts(source: String, id: String, kind: TextVariantKind, input: TitleLanguageInput?, languages: TitleLanguageUi, sourceName: String, work: WorkInfo?, visible: Boolean = true): AiTexts {
    val available = remember(input, languages.choices) { input?.textLanguages.orEmpty() + languages.choices }

    fun text(sent: String?, original: String?) = if (input == null || sent.isNullOrBlank()) null else FieldText(sent, input.textLanguage, original, input.originalLanguage, available, input.title, work)
    val key = remember(source, id, kind) { FieldKey(source, id, kind, TranslatedField.TITLE) }
    val title = remember(input, available, work) { text(input?.title, input?.originalTitle) }
    val description = remember(input, available, work) { text(input?.description, input?.originalDescription) }
    return AiTexts(
        rememberAiField(key.takeIf { visible }, title, sourceName),
        rememberAiField(key.copy(field = TranslatedField.DESCRIPTION).takeIf { visible }, description, sourceName),
    )
}

/**
 * A card's title: the translation by AI, else the variant of its source picked in this session, else [title]. What the content gate covers is not
 * sent anywhere, and [visible] is false where the card is masked for more than the item's own rating. [language] is the one the title is in, where the source said it.
 */
@Composable
fun rememberCardText(item: PlayItem, title: String, language: String? = null, visible: Boolean = true): CardText {
    val key = remember(item.source, item.itemId, item.kind) { titleKey(item) }
    val translated = rememberShownTitle(key.takeIf { visible && rememberVisibility(item) == ContentVisibility.SHOW }, title, item.workInfo(), language)
    val titles = LocalTitleLanguages.current
    val language = titleLanguageKey(item.source, item.itemId)
    val picked by remember(titles, language) { titles?.pickedTitle(language) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    return if (translated != null) CardText(translated, translated = true) else CardText(picked ?: title)
}

/** The [title] of the work [id] of [source], as a card that names a work writes it; [work] is what history keeps of it, and [visible] whether the content gate shows it. A film is an item of its own, not a series, and [kind] says so. */
@Composable
fun rememberWorkText(source: String, id: String?, title: String, work: WorkInfo?, visible: Boolean = true, kind: TextVariantKind = TextVariantKind.SERIES): CardText {
    val key = remember(source, id, kind) { id?.let { FieldKey(source, it, kind, TranslatedField.TITLE) } }
    val translated = rememberShownTitle(key.takeIf { visible }, title, work)
    return CardText(translated ?: title, translated != null)
}

/** The name of the series that [entry] of [item] is of, as [rememberWorkText] writes it; null when the entry names none. */
@Composable
fun rememberSeriesTitle(item: PlayItem, entry: EntryRef?): String? {
    val sent = entry?.seriesTitle?.ifBlank { null } ?: return null
    return rememberWorkText(item.source, entry.seriesId, sent, item.seriesInfo(), visible = rememberVisibility(item) == ContentVisibility.SHOW).title
}

/** What plays as the bars of the player name it: its branding, under the titles of the item and of its series that AI translated. */
@Composable
fun rememberPlayingNames(n: NowPlaying): PlayItem {
    val detail = n.detail?.item
    val branded = rememberBranded(n.item)
    // why: the player's page translates the title of the detail, and a bar over it that asked for another one would take that translation away
    val sent = detail?.title ?: n.item.title
    val gated = n.rated()
    val title = rememberCardText(gated, sent, detail?.textLanguage).title
    val entry = n.entryRef ?: n.item.entry
    val series = rememberSeriesTitle(gated, entry)
    return branded.copy(title = if (title == sent) branded.title else title, entry = entry?.copy(seriesTitle = series.orEmpty()))
}

@Composable
private fun rememberShownTitle(key: FieldKey?, title: String, work: WorkInfo?, language: String? = null): String? {
    val page = LocalPageTitles.current
    val state = rememberTranslation(key, title to language, page.asked, page.from) {
        if (key == null) null else it.cardText(key, title, work).let { text -> if (text.language == null) text.copy(language = language) else text }
    }
    // why: the state still holds the text before for a moment when a list gives an item another title
    return state?.shown?.takeUnless { page.original }
}

/** The mark of a text that AI translated: small, before a card's line of facts (docs/ui.md). A card with words of its own for a screen reader says it there; else the mark is [spoken]. */
@Composable
fun AiMark(modifier: Modifier = Modifier, spoken: Boolean = false) = Icon(Icons.Default.Translate, if (spoken) stringResource(CoreRes.string.ai_text_done) else null, modifier.size(14.dp).testTag("ai-mark"), tint = MaterialTheme.colorScheme.onSurfaceVariant)

/** A card's line of facts, after the [AiMark] where its title is [translated]. */
@Composable
// why: one line with or without its mark, and the slot keeps no state of its own
@Suppress("ContentSlotReused")
fun AiMarked(translated: Boolean, spoken: Boolean = false, content: @Composable () -> Unit) {
    if (!translated) return content()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AiMark(spoken = spoken)
        content()
    }
}
