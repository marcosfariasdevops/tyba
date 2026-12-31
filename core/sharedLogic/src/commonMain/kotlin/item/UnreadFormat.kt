package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

private const val FORMAT = "format:"

/** What an item's `unavailable` holds when the app does not read files of [extension]; the app says it in the person's language ([unreadFormatOf]). */
internal fun unreadFormat(extension: String): String = FORMAT + extension.uppercase()

/** The name of the format that [unavailable] is about, or null when it is a source's own words. */
public fun unreadFormatOf(unavailable: String): String? = unavailable.takeIf { it.startsWith(FORMAT) }?.removePrefix(FORMAT)
