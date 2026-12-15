@file:JvmName("LanguageNamesPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import java.util.Locale

internal actual fun localized(pattern: String, vararg args: Any?): String = pattern.format(Locale.getDefault(), *args)

internal actual fun isoLanguageCodes(): List<String> = Locale.getISOLanguages().toList()

internal actual fun currentLanguageCode(tag: String): String = Locale.forLanguageTag(tag).language

internal actual fun nativeNameOf(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

internal actual fun deviceLanguageNameOf(tag: String): String = Locale.forLanguageTag(tag).getDisplayName(Locale.getDefault())
