package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest

// why: a pt-PT or plain "pt" app still reads a pt-BR table rather than English
public fun Manifest.translate(text: String, languageTag: String): String? {
    val lang = languageTag.substringBefore('-').lowercase()
    val table = strings[languageTag] ?: strings.entries.firstOrNull { it.key.substringBefore('-').lowercase() == lang }?.value
    return table?.get(text)
}
