package io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels

/** Codes that name a language whose files go by another one, from the `models.json` of TinyTranslate. */
private val otherCodes = mapOf("fil" to "tl", "in" to "id", "iw" to "he", "kmr" to "ku", "nb" to "no", "nn" to "no", "ory" to "or")

/** The code the files of the language of [tag] go by, whatever its region or script, and whether or not there are any. */
// why: TinyTranslate lists zh-HK under Chinese and under Cantonese; it goes to Chinese here, as the primary subtag says
internal fun languageCode(tag: String): String = tag.trim().lowercase().substringBefore('-').substringBefore('_').let { otherCodes[it] ?: it }
