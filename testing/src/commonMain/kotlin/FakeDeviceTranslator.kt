package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import okio.Path

/** A [DeviceTranslator] that answers "<text> pt" for a target of `pt`, or whatever [reply] makes of a text; null is a text it cannot translate. */
public class FakeDeviceTranslator(override var available: Boolean = true, public var reply: suspend (String, LanguagePair) -> String? = { text, languages -> "$text ${languages.target}" }) : DeviceTranslator {
    /** Whether the next [load] works. */
    public var loads: Boolean = true

    /** The directions loaded, in order, with the directory of their files. */
    public val loaded: MutableList<Pair<LanguagePair, Path>> = mutableListOf()

    /** How many models are in memory. */
    public var open: Int = 0
        private set

    /** The texts translated, in order. */
    public val texts: MutableList<String> = mutableListOf()

    override suspend fun load(directory: Path, languages: LanguagePair): TranslationModel {
        loaded += languages to directory
        if (!loads) throw DeviceTranslationException("no model")
        open++
        return object : TranslationModel {
            private var closed = false

            override suspend fun translate(texts: List<String>): List<String> = texts.map { text ->
                if (closed) throw DeviceTranslationException("closed")
                this@FakeDeviceTranslator.texts += text
                reply(text, languages) ?: throw DeviceTranslationException("no answer")
            }

            override suspend fun close() {
                if (!closed) open--
                closed = true
            }
        }
    }
}
