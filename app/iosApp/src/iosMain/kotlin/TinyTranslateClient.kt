package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TinyTranslateAdapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TinyTranslateLibrary

/**
 * The translation library of `core/sharedLogic/translation`. The Swift shell brings it (`LinkedTinyTranslate.swift`), since only a Mac can give
 * Kotlin a view of its C functions. Its calls are those of [TinyTranslateLibrary].
 */
public interface TinyTranslateClient {
    /** Loads the model in the five [files] to translate into [language]; or returns 0 after telling [failed] why. */
    public fun load(files: List<String>, language: String, failed: (String) -> Unit): Long

    /** The translation of [text], or null when it failed. */
    public fun translate(model: Long, text: String): String?

    /** Frees [model], which no call may be using. */
    public fun free(model: Long)
}

private class ClientTinyTranslate(private val client: TinyTranslateClient) : TinyTranslateLibrary {
    override val available: Boolean get() = true

    override fun load(files: List<String>, language: String, failed: (String) -> Unit): Long = client.load(files, language, failed)

    override fun translate(model: Long, text: String): String? = client.translate(model, text)

    override fun free(model: Long): Unit = client.free(model)
}

/** The translator of iOS. */
internal fun iosTranslator(client: TinyTranslateClient): DeviceTranslator = TinyTranslateAdapter(ClientTinyTranslate(client))
