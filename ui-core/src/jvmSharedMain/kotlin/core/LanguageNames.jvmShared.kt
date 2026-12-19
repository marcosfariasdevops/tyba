@file:JvmName("LanguageNamesPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import java.util.Locale

actual fun localized(pattern: String, vararg args: Any?): String = pattern.format(Locale.getDefault(), *args)

actual fun isoLanguageCodes(): List<String> = Locale.getISOLanguages().toList()

actual fun currentLanguageCode(tag: String): String = Locale.forLanguageTag(tag).language

actual fun nativeNameOf(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

actual fun deviceLanguageNameOf(tag: String): String = Locale.forLanguageTag(tag).getDisplayName(Locale.getDefault())

actual fun displayLanguage(tag: String): String = Locale.forLanguageTag(tag).getDisplayLanguage().ifEmpty { tag }.replaceFirstChar { it.uppercase() }
