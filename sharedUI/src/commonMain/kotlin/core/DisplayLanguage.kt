package io.gitlab.marcosfariasdev.tyba.sharedui.core

internal fun displayLanguage(tag: String): String = java.util.Locale.forLanguageTag(tag).getDisplayLanguage().ifEmpty { tag }.replaceFirstChar { it.uppercase() }
