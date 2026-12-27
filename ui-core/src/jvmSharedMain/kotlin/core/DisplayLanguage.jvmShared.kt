@file:JvmName("DisplayLanguagePlatform")

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import java.util.Locale

actual fun displayLanguage(tag: String): String = Locale.forLanguageTag(tag).getDisplayLanguage().ifEmpty { tag }.replaceFirstChar { it.uppercase() }
