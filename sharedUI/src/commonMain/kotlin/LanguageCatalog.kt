package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import java.util.Locale

/** The regional variants sources publish under, beside the plain ISO 639-1 codes (docs/ui.md). */
internal val REGIONAL_LANGUAGES = listOf("pt-BR", "pt-PT", "es-419", "zh-Hans", "zh-Hant")

/** What a content picker (audio, captions, titles, reading, a work) offers: every ISO 639-1 language and [REGIONAL_LANGUAGES]. */
// why: Java still lists the withdrawn codes (iw, in, ji); forLanguageTag maps each to its current one, which the list already holds
internal val CONTENT_LANGUAGES: List<String> by lazy { (Locale.getISOLanguages().map { Locale.forLanguageTag(it).language } + REGIONAL_LANGUAGES).distinct() }

/** The languages most platforms caption, translate or dub into, listed before the rest. */
internal val COMMON_LANGUAGES = listOf("ar", "de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt", "ru", "sv", "th", "tr", "uk", "vi", "zh")

/** The app's own translations, the only choices of App › Language. */
internal val APP_LANGUAGES = listOf("en", "pt-BR", "zh-CN")

private fun localeOf(tag: String): Locale = Locale.forLanguageTag(tag.replace('_', '-').let { if (it.equals("es-la", true)) "es-419" else it })

/** [tag]'s name in its own language ("日本語"), or null when Java does not know it. */
internal fun nativeLanguageName(tag: String): String? {
    val locale = localeOf(tag)
    return locale.getDisplayName(locale).takeIf { it.isNotEmpty() && !it.equals(tag, ignoreCase = true) }?.replaceFirstChar { it.titlecase(locale) }
}

/** A picker entry's text: the name in the app's language and the native name, "Japanese · 日本語"; the name alone when both read the same. */
internal fun languageEntryLabel(tag: String): String {
    val name = languageName(tag)
    val native = nativeLanguageName(tag)
    return if (native == null || native.equals(name, ignoreCase = true)) name else "$name · $native"
}

private fun folded(text: String): String = decomposeNfd(text).replace(Regex("\\p{M}+"), "").lowercase()

/** Whether [query] finds [tag] by its [label] (any part, accents ignored) or by the tag itself. */
internal fun languageMatches(tag: String, label: String, query: String): Boolean {
    val q = folded(query.trim())
    return q.isEmpty() || folded(label).contains(q) || tag.lowercase().startsWith(q)
}

/**
 * [languages] in a picker's order (docs/ui.md): the [picked] ones first, in their order, then [common], then the rest, each of those two by [label];
 * only those [query] finds. Tags compare without case, and each shows once, with the spelling of its first appearance.
 */
internal fun pickerLanguages(languages: List<String>, picked: List<String>, common: List<String>, query: String, label: (String) -> String): List<String> {
    val all = languages.distinctBy { it.lowercase() }
    val first = picked.mapNotNull { p -> all.firstOrNull { it.equals(p, ignoreCase = true) } }
    val firstKeys = first.map { it.lowercase() }.toSet()
    val commonKeys = common.map { it.lowercase() }.toSet()
    val rest = all.filter { it.lowercase() !in firstKeys }.sortedBy { label(it).lowercase() }
    val (usual, others) = rest.partition { it.lowercase() in commonKeys }
    return (first + usual + others).filter { languageMatches(it, label(it), query) }
}
