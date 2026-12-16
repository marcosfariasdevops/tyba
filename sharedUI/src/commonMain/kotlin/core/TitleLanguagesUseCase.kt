package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TextVariantDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The source call behind [TitleLanguagesUseCase.text] (a fake in tests, [SourceCalls] in the app). */
internal fun interface LocalizedTextFetcher {
    suspend fun fetch(source: String, itemId: String, language: String): LocalizedText?
}

/** What a card's item menu offers for the title: the cached original and translation variants and the two menu flags. */
internal data class CardTitleMenu(
    val originalLanguage: String?,
    val originalTitle: String?,
    val translationLanguage: String?,
    val translationTitle: String?,
    val showOriginal: Boolean,
    val showTranslation: Boolean,
)

/** The key a title language pick is stored under for [source] and [itemId]. */
internal fun titleLanguageKey(source: String, itemId: String): String = "$source\u0000$itemId"

/** The primary language subtag of [tag] (docs/library.md), or empty when [tag] has none. */
internal fun primaryLanguageTag(tag: String?): String = tag?.trim()?.replace('_', '-')?.substringBefore('-')?.lowercase().orEmpty()

/** Whether [a] and [b] name the same language by primary subtag (docs/library.md); blank tags match nothing. */
internal fun sameLanguage(a: String?, b: String?): Boolean {
    val first = primaryLanguageTag(a)
    return first.isNotEmpty() && first == primaryLanguageTag(b)
}

/**
 * The detail page's title languages (ADR 0025): the languages it can cycle through, the session's pick for each item (never persisted), and
 * fetching a variant's text from the original fields or the source. One instance lives for the session ([coreUiModule]).
 */
internal class TitleLanguagesUseCase(
    private val fetcher: LocalizedTextFetcher,
    private val variants: TextVariantDao? = null,
    private val prefs: PrefStore? = null,
) {
    internal constructor(calls: SourceCalls, variants: TextVariantDao? = null, prefs: PrefStore? = null) : this(
        LocalizedTextFetcher { source, itemId, language -> calls.localizedText(source, itemId, language) },
        variants,
        prefs,
    )

    private data class Entry(val item: Item, val detail: Detail?)

    private val entries = mutableMapOf<String, Entry>()
    private val known = mutableMapOf<String, MutableSet<String>>()
    private val originalLanguages = mutableMapOf<String, String>()
    private val picks = mutableMapOf<String, MutableStateFlow<String?>>()
    private val titles = mutableMapOf<String, MutableStateFlow<String?>>()
    private val _variantsVersion = MutableStateFlow(0)

    /** Bumped when [refreshVariants] finds cached variants, so a screen recomputes [choices]. */
    val variantsVersion: StateFlow<Int> get() = _variantsVersion

    /**
     * The languages [item]'s detail page cycles through, in order and deduplicated by primary subtag: the [kept] languages with a known text
     * (from [item], [detail] or the variant cache), then [Item.originalLanguage], then [Item.textLanguage].
     */
    fun choices(item: Item, detail: Detail?, kept: List<String>): List<String> {
        entries[item.id] = Entry(item, detail)
        item.originalLanguage?.takeIf { it.isNotBlank() }?.let { originalLanguages[item.id] = it }
        val cached = known[item.id].orEmpty()
        val knownTags = buildSet {
            item.textLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            if (item.originalTitle != null || detail?.originalDescription != null) item.originalLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            addAll(cached)
        }
        val ordered = buildList {
            for (tag in kept) {
                if (tag.isNotBlank() && knownTags.any { sameLanguage(it, tag) }) add(tag)
            }
            item.originalLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            item.textLanguage?.takeIf { it.isNotBlank() }?.let(::add)
        }
        return ordered.distinctBy(::primaryLanguageTag)
    }

    /**
     * [itemId]'s text in [language]: the original fields when [language] matches [Item.originalLanguage], otherwise the source's
     * [SourceCalls.localizedText] (cache first). Null when the language has no text; a fetched variant is known for [choices].
     */
    suspend fun text(source: String, itemId: String, language: String): LocalizedText? {
        val entry = entries[itemId]
        val item = entry?.item
        if (item != null && sameLanguage(language, item.originalLanguage)) {
            val originalDescription = entry.detail?.originalDescription
            if (item.originalTitle != null || originalDescription != null) {
                val original = LocalizedText(item.originalTitle ?: item.title, originalDescription ?: entry.detail?.description)
                rememberKnown(itemId, language)
                titles.getOrPut(titleLanguageKey(source, itemId)) { MutableStateFlow(null) }.value = original.title
                return original
            }
        }
        val result = fetcher.fetch(source, itemId, language)
        if (result != null) {
            rememberKnown(itemId, language)
            titles.getOrPut(titleLanguageKey(source, itemId)) { MutableStateFlow(null) }.value = result.title
        }
        return result
    }

    /** Fetches the texts already cached for [languages] into this session's known variants, without asking the source. */
    suspend fun refreshVariants(source: String, itemId: String, languages: List<String>) {
        val dao = variants ?: return
        val key = cacheKey(source)
        var changed = false
        for (tag in languages) {
            if (tag.isBlank() || known[itemId].orEmpty().any { sameLanguage(it, tag) }) continue
            if (dao.get(key, itemId, tag) != null) {
                rememberKnown(itemId, tag)
                changed = true
            }
        }
        if (changed) _variantsVersion.value += 1
    }

    /** The session's pick of [language] (or null to go back to the host's choice) for [itemKey]; never stored. */
    fun pick(itemKey: String, language: String?) {
        picks.getOrPut(itemKey) { MutableStateFlow(null) }.value = language
        if (language == null) titles.getOrPut(itemKey) { MutableStateFlow(null) }.value = null
    }

    /** The session's pick for [itemKey], null until [pick] sets one. */
    fun picked(itemKey: String): StateFlow<String?> = picks.getOrPut(itemKey) { MutableStateFlow(null) }

    /** The card title of the session's pick for [itemKey], null when it shows the item's own title. */
    fun pickedTitle(itemKey: String): StateFlow<String?> = titles.getOrPut(itemKey) { MutableStateFlow(null) }

    /** Picks [language] for a card and shows [title]; null clears the card's pick and its title override. */
    fun pickTitle(itemKey: String, language: String?, title: String?) {
        pick(itemKey, language)
        titles.getOrPut(itemKey) { MutableStateFlow(null) }.value = if (language == null) null else title
    }

    /**
     * What a card's menu offers (ADR 0025): Show original when the cached original variant differs from the shown title, Show translation
     * when the session pick is the original. Uses only the existing variant cache lookup; null when there is nothing to offer.
     */
    suspend fun cardMenu(item: PlayItem): CardTitleMenu? {
        val dao = variants ?: return null
        val key = cacheKey(item.source)
        val itemKey = titleLanguageKey(item.source, item.itemId)
        val picked = picked(itemKey).value
        val shownTitle = pickedTitle(itemKey).value ?: item.title
        val hint = originalLanguages[item.itemId] ?: entries[item.itemId]?.item?.originalLanguage?.takeIf { it.isNotBlank() }
        val found = scanVariants(dao, key, item, hint)
        if (found.isEmpty()) return null
        val kept = readKept()
        val original = chooseOriginal(found, hint, shownTitle, kept)
        if (original != null) originalLanguages[item.itemId] = original.language
        val translation = chooseTranslation(found, original, item.title, shownTitle)
        val showOriginal = original != null && original.title != shownTitle
        val showTranslation = original != null && picked != null && sameLanguage(picked, original.language)
        if (!showOriginal && !showTranslation) return null
        return CardTitleMenu(
            originalLanguage = original.language,
            originalTitle = original.title,
            translationLanguage = translation?.language,
            translationTitle = translation?.title,
            showOriginal = showOriginal,
            showTranslation = showTranslation,
        )
    }

    private suspend fun scanVariants(dao: TextVariantDao, key: String, item: PlayItem, hint: String?): List<TextVariant> {
        val tags = LinkedHashSet<String>()
        if (hint != null) {
            val original = dao.get(key, item.itemId, hint)
            if (original != null) {
                tags += original.language
                findTranslation(dao, key, item, original, tags)?.let { return listOf(original, it) }
            }
        }
        entries[item.itemId]?.item?.let { i ->
            i.originalLanguage?.let(tags::add)
            i.textLanguage?.let(tags::add)
        }
        tags.addAll(known[item.itemId].orEmpty())
        originalLanguages[item.itemId]?.let(tags::add)
        hint?.let(tags::add)
        tags.addAll(CONTENT_LANGUAGES)
        tags.addAll(ROMANIZED_TAGS)
        val found = mutableListOf<TextVariant>()
        for (tag in tags) {
            if (tag.isBlank() || found.any { sameLanguage(it.language, tag) }) continue
            dao.get(key, item.itemId, tag)?.let(found::add)
        }
        return found
    }

    private suspend fun findTranslation(dao: TextVariantDao, key: String, item: PlayItem, original: TextVariant, seen: MutableSet<String>): TextVariant? {
        val candidates = LinkedHashSet<String>()
        entries[item.itemId]?.item?.textLanguage?.let(candidates::add)
        candidates.addAll(known[item.itemId].orEmpty())
        candidates.addAll(CONTENT_LANGUAGES)
        candidates.addAll(ROMANIZED_TAGS)
        for (tag in candidates) {
            if (tag.isBlank() || sameLanguage(tag, original.language) || seen.any { it.equals(tag, ignoreCase = true) }) continue
            val hit = dao.get(key, item.itemId, tag) ?: continue
            if (hit.title != original.title) return hit
        }
        return null
    }

    private fun chooseOriginal(found: List<TextVariant>, hint: String?, shownTitle: String, kept: List<String>): TextVariant? {
        hint?.let { tag -> found.firstOrNull { sameLanguage(it.language, tag) } }?.let { return it }
        val shown = found.firstOrNull { it.title == shownTitle }
        if (shown != null && kept.any { sameLanguage(it, shown.language) }) return shown
        return found.firstOrNull { it.title != shownTitle } ?: shown ?: found.firstOrNull()
    }

    private fun chooseTranslation(found: List<TextVariant>, original: TextVariant?, baseTitle: String, shownTitle: String): TextVariant? {
        val others = found.filter { v -> original == null || !sameLanguage(v.language, original.language) }
        return others.firstOrNull { it.title == baseTitle } ?: others.firstOrNull { it.title == shownTitle } ?: others.firstOrNull()
    }

    private suspend fun readKept(): List<String> {
        val store = prefs ?: return emptyList()
        val stored = store.prefValue(KeptLanguagesPref)
        if (stored.isBlank()) return emptyList()
        return keptLanguagesFor(stored, "")
    }

    private fun cacheKey(source: String): String = parseSourceKey(source).let { (extensionId, sourceId) -> sourceKey(extensionId, sourceId) }

    private fun rememberKnown(itemId: String, language: String) {
        if (language.isBlank()) return
        known.getOrPut(itemId) { mutableSetOf() }.add(language)
    }

    private companion object {
        val ROMANIZED_TAGS = listOf("ja-ro", "ko-ro", "zh-ro")
    }
}
