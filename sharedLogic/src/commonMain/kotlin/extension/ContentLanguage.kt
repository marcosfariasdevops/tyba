package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

/** The pick that asks sources for titles and descriptions as the creator wrote them. */
public const val ORIGINAL_TEXT: String = "original"

/** The language of titles and descriptions (docs/library.md): empty or [APP_LANGUAGE] for the app's, [ORIGINAL_TEXT], or a language tag. */
public val TitlesLanguagePref: Pref<String> = stringPref("content.titlesLanguage", PrefScope.SYNCED)

/** What extensions read as `contentLanguage`: [ORIGINAL_TEXT] or a language tag, [appTag] standing in for the app's language. */
public fun contentLanguageFor(pick: String, appTag: String): String = when (pick) {
    "", APP_LANGUAGE -> appTag
    else -> pick
}

/** One source's override of [TitlesLanguagePref] (docs/library.md): empty follows it, otherwise the same values ([APP_LANGUAGE], [ORIGINAL_TEXT] or a tag). */
public fun sourceTitlesLanguagePref(extensionId: String): Pref<String> = stringPref("content.source.$extensionId.titlesLanguage", PrefScope.SYNCED)

/** The pick a source runs with: its own when set, else the global one. */
public fun titlesLanguagePick(sourcePick: String, globalPick: String): String = sourcePick.ifEmpty { globalPick }
