package io.gitlab.marcosfariasdev.tyba.sharedui.core

/** [pattern] formatted with the device's default locale, so digits and separators read as the user expects. */
expect fun localized(pattern: String, vararg args: Any?): String

/** Every ISO 639-1 language code the platform lists, in its order; may hold withdrawn codes (iw, in, ji). */
expect fun isoLanguageCodes(): List<String>

/** The current code of [tag]'s language: Java's withdrawn codes (iw, in, ji) map to the ones that replaced them. */
expect fun currentLanguageCode(tag: String): String

/** [tag]'s name in its own language, first letter titlecased by its rules; empty when the platform does not know [tag]. */
expect fun nativeNameOf(tag: String): String

/** [tag]'s name in the device's language; empty when the platform does not know [tag]. */
expect fun deviceLanguageNameOf(tag: String): String
