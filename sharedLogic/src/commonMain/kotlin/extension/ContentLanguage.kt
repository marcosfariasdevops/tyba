package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

/** The pick that asks sources for titles and descriptions as the creator wrote them. */
public const val ORIGINAL_TEXT: String = "original"

/** The language of titles and descriptions (docs/library.md): empty or [APP_LANGUAGE] for the app's, [ORIGINAL_TEXT], or a language tag. */
public val TitlesLanguagePref: Pref<String> = stringPref("content.titlesLanguage", PrefScope.SYNCED)

/** The ordered languages the user reads, comma-separated like [ReadingLanguagesPref] (docs/library.md); empty means the app language's primary subtag. */
public val KeptLanguagesPref: Pref<String> = stringPref("content.keptLanguages", PrefScope.SYNCED)

/** The rule for text in languages the user does not read (docs/library.md): empty falls back to [TitlesLanguagePref] at read time; [APP_LANGUAGE], [ORIGINAL_TEXT] or a tag. */
public val OtherLanguagesPref: Pref<String> = stringPref("content.otherLanguages", PrefScope.SYNCED)

/** What extensions read as `contentLanguage`: [ORIGINAL_TEXT] or a language tag, [appTag] standing in for the app's language. */
public fun contentLanguageFor(pick: String, appTag: String): String = when (pick) {
    "", APP_LANGUAGE -> appTag
    else -> pick
}

/** One source's override of the other-languages rule (docs/library.md): empty follows it, otherwise the same values ([APP_LANGUAGE], [ORIGINAL_TEXT] or a tag). */
public fun sourceTitlesLanguagePref(extensionId: String): Pref<String> = stringPref("content.source.$extensionId.titlesLanguage", PrefScope.SYNCED)

/** The pick a source runs with: its own when set, else the global one. */
public fun titlesLanguagePick(sourcePick: String, globalPick: String): String = sourcePick.ifEmpty { globalPick }

/**
 * The languages the user reads, in their order (docs/library.md): [stored] parsed as comma-separated tags, blanks and spaces trimmed and
 * dropped; when empty, the app language's primary subtag from [appTag].
 */
public fun keptLanguagesFor(stored: String, appTag: String): List<String> {
    val parsed = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (parsed.isNotEmpty()) return parsed
    return listOf(primaryLanguage(appTag))
}

/**
 * The rule for other languages (docs/library.md): [stored] when non-empty, else the legacy [legacy] value ([TitlesLanguagePref]), where an
 * empty legacy value means [APP_LANGUAGE]. Read-only fallback: a migration never writes it, so a synced choice is never overwritten.
 */
public fun otherLanguagesRule(stored: String, legacy: String): String = stored.ifEmpty { legacy.ifEmpty { APP_LANGUAGE } }

/** Whether [tag] is one of the languages [kept] (docs/library.md): compared by primary language subtag, case-insensitively; null is never read. */
public fun isRead(tag: String?, kept: List<String>): Boolean {
    val value = tag?.takeIf { it.isNotBlank() } ?: return false
    val primary = primaryLanguage(value)
    return primary.isNotEmpty() && kept.any { k -> k.isNotBlank() && primaryLanguage(k) == primary }
}

/** The title to show for [item] (docs/library.md): the original, and its language as [Item.textLanguage], when its language is in [kept], else the text sent. */
public fun chooseText(item: Item, kept: List<String>): Item {
    if (!isRead(item.originalLanguage, kept)) return item
    val original = item.originalTitle ?: return item
    return item.copy(title = original, textLanguage = item.originalLanguage)
}

/** The title and description to show for [detail] (docs/library.md): each field independently switches to the original when its language is in [kept]. */
public fun chooseText(detail: Detail, kept: List<String>): Detail {
    if (!isRead(detail.item.originalLanguage, kept)) return detail
    val item = chooseText(detail.item, kept)
    val description = detail.originalDescription ?: detail.description
    return detail.copy(item = item, description = description)
}

/** The title and description to show for [series] (docs/library.md): each field independently switches to the original when its language is in [kept]. */
public fun chooseText(series: Series, kept: List<String>): Series {
    if (!isRead(series.originalLanguage, kept)) return series
    val originalTitle = series.originalTitle
    val originalDescription = series.originalDescription
    if (originalTitle == null && originalDescription == null) return series
    return series.copy(
        title = originalTitle ?: series.title,
        description = originalDescription ?: series.description,
        textLanguage = if (originalTitle != null) series.originalLanguage else series.textLanguage,
    )
}

private fun primaryLanguage(tag: String): String = tag.trim().substringBefore('-').substringBefore('_').lowercase()
