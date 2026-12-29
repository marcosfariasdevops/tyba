package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The source call behind [TitleLanguagesUseCase.text] (a fake in tests, [SourceCalls] in the app). */
fun interface LocalizedTextFetcher {
    suspend fun fetch(source: String, itemId: String, language: String): LocalizedText?
}

/**
 * The series text call behind [TitleLanguagesUseCase.text] for a series' More languages (a fake in tests,
 * [SourceCalls.localizedSeriesText] in the app).
 */
fun interface SeriesLocalizedTextFetcher {
    suspend fun fetch(source: String, seriesId: String, language: String): LocalizedText?
}

/** The cached variants behind [TitleLanguagesUseCase.cardMenu] and [TitleLanguagesUseCase.refreshVariants] (a fake in tests, [SourceCalls] in the app). */
fun interface CachedVariantsFetcher {
    suspend fun fetch(source: String, itemId: String, kind: TextVariantKind): List<TextVariant>
}

/** What a card's item menu offers for the title: the cached original and translation variants and the two menu flags. */
data class CardTitleMenu(
    val originalLanguage: String?,
    val originalTitle: String?,
    val translationLanguage: String?,
    val translationTitle: String?,
    val showOriginal: Boolean,
    val showTranslation: Boolean,
)

/**
 * The title language state of one page (ADR 0026): the session's [pick], the loaded [text], whether a variant is [loading], the
 * language whose load failed ([failure], shown once as a notice) and the language [text] belongs to.
 */
data class TitleLanguageState(
    val pick: String? = null,
    val text: LocalizedText? = null,
    val loading: Boolean = false,
    val failure: String? = null,
    val loadedLanguage: String? = null,
)

/** The key a title language pick is stored under for [source], [itemId] and [kind]. */
data class TitleLanguageKey(val source: String, val itemId: String, val kind: TextVariantKind)

/** The key a title language pick is stored under for [source] and [itemId]; items and series with the same id stay apart by [kind]. */
fun titleLanguageKey(source: String, itemId: String, kind: TextVariantKind = TextVariantKind.ITEM): TitleLanguageKey = TitleLanguageKey(source, itemId, kind)

/**
 * The text fields a page's languages are read from (ADR 0026): [title] and [description] as sent, the [originalTitle] and
 * [originalDescription] as the creator wrote them, their [originalLanguage], the tag the sent text is in ([textLanguage]) and the
 * [textLanguages] the source can translate it into.
 */
data class TitleLanguageInput(
    val title: String,
    val description: String?,
    val originalTitle: String?,
    val originalDescription: String?,
    val originalLanguage: String?,
    val textLanguage: String?,
    val textLanguages: List<String>,
)

/** The [TitleLanguageInput] of an item and its optional [detail]; description fields are null when [detail] is null. */
fun Item.titleLanguageInput(detail: Detail?): TitleLanguageInput = TitleLanguageInput(
    title = title,
    description = detail?.description,
    originalTitle = originalTitle,
    originalDescription = detail?.originalDescription,
    originalLanguage = originalLanguage,
    textLanguage = textLanguage,
    textLanguages = detail?.textLanguages.orEmpty(),
)

/** The [TitleLanguageInput] of a series header. */
fun Series.titleLanguageInput(): TitleLanguageInput = TitleLanguageInput(
    title = title,
    description = description,
    originalTitle = originalTitle,
    originalDescription = originalDescription,
    originalLanguage = originalLanguage,
    textLanguage = textLanguage,
    textLanguages = textLanguages,
)

/** The primary language subtag of [tag] (docs/library.md), or empty when [tag] has none. */
fun primaryLanguageTag(tag: String?): String = tag?.trim()?.replace('_', '-')?.substringBefore('-')?.lowercase().orEmpty()

/** Whether [a] and [b] name the same language by primary subtag (docs/library.md); blank tags match nothing. */
fun sameLanguage(a: String?, b: String?): Boolean {
    val first = primaryLanguageTag(a)
    return first.isNotEmpty() && first == primaryLanguageTag(b)
}

/**
 * The detail page's title languages (ADR 0026): the languages at hand, the session's pick and loaded state for each item
 * (never persisted), and fetching a variant's text from the original fields, the sent text or the source. One instance lives for the
 * session ([coreUiModule]).
 */
class TitleLanguagesUseCase(
    private val fetcher: LocalizedTextFetcher,
    private val cachedVariants: CachedVariantsFetcher? = null,
    private val seriesFetcher: SeriesLocalizedTextFetcher,
) {
    constructor(calls: SourceCalls) : this(
        LocalizedTextFetcher { source, itemId, language -> calls.localizedText(source, itemId, language) },
        CachedVariantsFetcher { source, itemId, kind -> calls.cachedVariants(source, itemId, kind) },
        SeriesLocalizedTextFetcher { source, seriesId, language -> calls.localizedSeriesText(source, seriesId, language) },
    )

    // why: these maps grow for the session and are touched from the main thread only (composition and viewModelScope); no lock
    private val entries = mutableMapOf<TitleLanguageKey, TitleLanguageInput>()
    private val known = mutableMapOf<TitleLanguageKey, MutableSet<String>>()
    private val originalLanguages = mutableMapOf<TitleLanguageKey, String>()
    private val picks = mutableMapOf<TitleLanguageKey, MutableStateFlow<String?>>()
    private val titles = mutableMapOf<TitleLanguageKey, MutableStateFlow<String?>>()
    private val states = mutableMapOf<TitleLanguageKey, MutableStateFlow<TitleLanguageState>>()
    private val _variantsVersion = MutableStateFlow(0)

    /** Bumped when [refreshVariants] finds cached variants, so a screen recomputes [choices]. */
    val variantsVersion: StateFlow<Int> get() = _variantsVersion

    /**
     * The languages at hand on [item]'s detail page, in order and deduplicated by primary subtag: the [kept] languages with a known text
     * (from [item], [detail] or the variant cache), then [Item.originalLanguage], then [Item.textLanguage]. A kept language is written with
     * the tag the source gave for it.
     */
    fun choices(source: String, item: Item, detail: Detail?, kept: List<String>): List<String> = choices(titleLanguageKey(source, item.id), item.titleLanguageInput(detail), kept)

    /**
     * The languages at hand on a series' header, in order and deduplicated by primary subtag; keyed apart from items with the
     * same id.
     */
    fun choices(source: String, series: Series, kept: List<String>): List<String> = choices(titleLanguageKey(source, series.id, TextVariantKind.SERIES), series.titleLanguageInput(), kept)

    fun choices(key: TitleLanguageKey, input: TitleLanguageInput, kept: List<String>): List<String> {
        entries[key] = input
        input.originalLanguage?.takeIf { it.isNotBlank() }?.let { originalLanguages[key] = it }
        val cached = known[key].orEmpty()
        val knownTags = buildSet {
            input.textLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            if (input.originalTitle != null || input.originalDescription != null) input.originalLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            addAll(cached)
        }
        val ordered = buildList {
            for (tag in kept) {
                if (tag.isNotBlank() && knownTags.any { sameLanguage(it, tag) }) add(sourceTag(tag, input, cached))
            }
            input.originalLanguage?.takeIf { it.isNotBlank() }?.let(::add)
            input.textLanguage?.takeIf { it.isNotBlank() }?.let(::add)
        }
        return ordered.distinctBy(::primaryLanguageTag)
    }

    /** [kept] as the source writes it, so no line repeats a language and the source is not asked for a tag it did not offer. */
    private fun sourceTag(kept: String, input: TitleLanguageInput, cached: Set<String>): String {
        if (input.textLanguages.any { sameLanguageTag(it, kept) }) return kept
        val offered = input.textLanguages.filter { sameLanguage(it, kept) }
        return offered.firstOrNull { tag -> cached.any { sameLanguageTag(it, tag) } } ?: offered.firstOrNull() ?: input.textLanguage?.takeIf { sameLanguage(it, kept) } ?: kept
    }

    /**
     * [itemId]'s text in [language]: the original fields when [language] matches [TitleLanguageInput.originalLanguage], the sent text
     * when it matches [TitleLanguageInput.textLanguage], otherwise the source's call (cache first) — [SourceCalls.localizedText] for an
     * item, [SourceCalls.localizedSeriesText] for a series. Null when the language has no text; a fetched variant is known for [choices].
     */
    suspend fun text(source: String, itemId: String, language: String, kind: TextVariantKind = TextVariantKind.ITEM): LocalizedText? {
        val key = titleLanguageKey(source, itemId, kind)
        val input = entries[key]
        if (input != null && sameLanguage(language, input.originalLanguage)) {
            if (input.originalTitle != null || input.originalDescription != null) {
                val original = LocalizedText(input.originalTitle ?: input.title, input.originalDescription ?: input.description)
                rememberKnown(key, language)
                return original
            }
        }
        // why: by the whole tag, so a kept `pt-BR` still asks a source that sent plain `pt` for its own text
        if (input != null && sameLanguageTag(language, input.textLanguage)) {
            val sent = LocalizedText(input.title, input.description)
            rememberKnown(key, language)
            return sent
        }
        val result = fetch(key, language)
        if (result != null) rememberKnown(key, language)
        return result
    }

    /** [key]'s text in [language]; see [text]. */
    suspend fun text(key: TitleLanguageKey, language: String): LocalizedText? = text(key.source, key.itemId, language, key.kind)

    /** Fetches the texts already cached for [languages] into this session's known variants, without asking the source. */
    suspend fun refreshVariants(source: String, itemId: String, languages: List<String>, kind: TextVariantKind = TextVariantKind.ITEM) {
        refreshVariants(titleLanguageKey(source, itemId, kind), languages)
    }

    /** Fetches the texts already cached for [languages] into the known variants of [key], without asking the source. */
    suspend fun refreshVariants(key: TitleLanguageKey, languages: List<String>) {
        val fetch = cachedVariants ?: return
        if (languages.isEmpty() || languages.all { tag -> tag.isBlank() || known[key].orEmpty().any { sameLanguage(it, tag) } }) return
        val cached = runCatchingExceptions { fetch.fetch(key.source, key.itemId, key.kind) }.getOrElse { return }
        if (cached.isEmpty()) return
        var changed = false
        for (tag in languages) {
            if (tag.isBlank() || known[key].orEmpty().any { sameLanguage(it, tag) }) continue
            if (cached.any { it.language.equals(tag, ignoreCase = true) }) {
                rememberKnown(key, tag)
                changed = true
            }
        }
        if (changed) _variantsVersion.value += 1
    }

    /** The session state of [key]'s languages; one flow per item for the session. */
    fun state(key: TitleLanguageKey): StateFlow<TitleLanguageState> = stateFlow(key)

    /**
     * Picks [language] for [key] and loads its text into [state], keeping the old text while a variant loads or when the
     * language has none. A null answer sets [TitleLanguageState.failure] to [language] and restores the pick before it,
     * leaving the text unchanged; with no pick left it drops the loaded text, so the page shows the item's own. A pick
     * whose text is not loaded yet (a card's [pickTitle]) loads it.
     */
    suspend fun select(key: TitleLanguageKey, language: String) {
        val flow = stateFlow(key)
        val before = flow.value
        if (language.equals(before.pick, ignoreCase = true) && (before.loading || language.equals(before.loadedLanguage, ignoreCase = true))) return
        val fallback = before.pick
        flow.value = before.copy(pick = language, loading = true, failure = null)
        picks.getOrPut(key) { MutableStateFlow(null) }.value = language
        if (before.loadedLanguage?.equals(language, ignoreCase = true) == true) {
            flow.value = flow.value.copy(loading = false)
            return
        }
        var result: LocalizedText? = null
        try {
            result = runCatchingExceptions { text(key, language) }.getOrNull()
        } finally {
            if (flow.value.pick.equals(language, ignoreCase = true)) flow.value = flow.value.copy(loading = false)
        }
        if (!flow.value.pick.equals(language, ignoreCase = true)) return
        if (result != null) {
            flow.value = flow.value.copy(pick = language, text = result, loadedLanguage = language, failure = null)
            picks.getOrPut(key) { MutableStateFlow(null) }.value = language
            // why: set only for the pick that still holds, so a slow fetch overtaken by a later pick leaves the card on the later title
            titles.getOrPut(key) { MutableStateFlow(null) }.value = result.title
        } else {
            val back = fallback?.takeIf { !it.equals(language, ignoreCase = true) }
            // why: with no pick left the page shows the item's own text, so an earlier variant's text must not stay under the page's own language
            flow.value = if (back == null) {
                flow.value.copy(pick = null, failure = language, text = null, loadedLanguage = null)
            } else {
                flow.value.copy(pick = back, failure = language)
            }
            picks.getOrPut(key) { MutableStateFlow(null) }.value = back
            // why: with no pick left the card goes back to the item's own title, in step with the page
            if (back == null) titles.getOrPut(key) { MutableStateFlow(null) }.value = null
        }
    }

    /** Clears the failure notice language of [key] once it has been shown. */
    fun clearFailure(key: TitleLanguageKey) {
        val flow = states[key] ?: return
        if (flow.value.failure != null) flow.value = flow.value.copy(failure = null)
    }

    /** The session's pick of [language] (or null to go back to the host's choice) for [key]; never stored. */
    fun pick(key: TitleLanguageKey, language: String?) {
        picks.getOrPut(key) { MutableStateFlow(null) }.value = language
        val flow = stateFlow(key)
        val now = flow.value
        flow.value = when (language) {
            null -> {
                titles.getOrPut(key) { MutableStateFlow(null) }.value = null
                now.copy(pick = null, loading = false, text = null, failure = null, loadedLanguage = null)
            }

            // why: a load for another language still running would keep the spinner and block the page from loading this pick
            else -> now.copy(pick = language, loading = false, failure = null)
        }
    }

    /** The session's pick for [key], null until [pick] or [select] sets one. */
    fun picked(key: TitleLanguageKey): StateFlow<String?> = picks.getOrPut(key) { MutableStateFlow(null) }

    /** The card title of the session's pick for [key], null when it shows the item's own title. */
    fun pickedTitle(key: TitleLanguageKey): StateFlow<String?> = titles.getOrPut(key) { MutableStateFlow(null) }

    /** Picks [language] for a card and shows [title]; null clears the card's pick and its title override. */
    fun pickTitle(key: TitleLanguageKey, language: String?, title: String?) {
        pick(key, language)
        titles.getOrPut(key) { MutableStateFlow(null) }.value = if (language == null) null else title
    }

    /**
     * What a card's menu offers (ADR 0026): Show original when the cached original variant differs from the shown title, Show translation
     * when the session pick is the original. Reads the item's cached variants once; Show original only when the original language is known,
     * which a card learns from [choices] alone, so only after the item's detail opened in the session.
     */
    suspend fun cardMenu(item: PlayItem): CardTitleMenu? {
        val fetch = cachedVariants ?: return null
        val itemKey = titleLanguageKey(item.source, item.itemId)
        val picked = picked(itemKey).value
        val shownTitle = pickedTitle(itemKey).value ?: item.title
        val hint = originalLanguages[itemKey] ?: entries[itemKey]?.originalLanguage?.takeIf { it.isNotBlank() } ?: return null
        val cached = fetch.fetch(item.source, item.itemId, TextVariantKind.ITEM)
        if (cached.isEmpty()) return null
        val original = cached.firstOrNull { sameLanguage(it.language, hint) } ?: return null
        originalLanguages[itemKey] = original.language
        val translation = chooseTranslation(cached, original, item.title, shownTitle)
        val showOriginal = original.title != shownTitle
        val showTranslation = picked != null && sameLanguage(picked, original.language)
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

    private fun chooseTranslation(found: List<TextVariant>, original: TextVariant, baseTitle: String, shownTitle: String): TextVariant? {
        val others = found.filter { v -> !sameLanguage(v.language, original.language) }
        return others.firstOrNull { it.title == baseTitle } ?: others.firstOrNull { it.title == shownTitle } ?: others.firstOrNull()
    }

    private fun stateFlow(key: TitleLanguageKey): MutableStateFlow<TitleLanguageState> = states.getOrPut(key) { MutableStateFlow(TitleLanguageState()) }

    private suspend fun fetch(key: TitleLanguageKey, language: String): LocalizedText? = when (key.kind) {
        TextVariantKind.ITEM -> fetcher.fetch(key.source, key.itemId, language)
        TextVariantKind.SERIES -> seriesFetcher.fetch(key.source, key.itemId, language)
    }

    private fun sameLanguageTag(a: String?, b: String?): Boolean = a != null && b != null && a.trim().replace('_', '-').equals(b.trim().replace('_', '-'), ignoreCase = true)

    private fun rememberKnown(key: TitleLanguageKey, language: String) {
        if (language.isBlank()) return
        known.getOrPut(key) { mutableSetOf() }.add(language)
    }
}
