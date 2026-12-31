package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import okio.IOException
import okio.Path

/**
 * What the app knows of a program that translates on this device, with no request to anyone. Nothing here names one: an adapter speaks to
 * it, and changing the program changes the adapter alone (ADR 0027, ADR 0031). Every failure is a [DeviceTranslationException].
 */
public interface DeviceTranslator {
    /** Whether this version of the app has the program and this device runs it. When it does not, [load] fails. */
    public val available: Boolean

    /**
     * Loads the model files of [languages] from [directory], about 65 MB of memory, which stay taken until [TranslationModel.close].
     * The files must be the ones the app pins: this checks that they are there, not what they hold.
     */
    public suspend fun load(directory: Path, languages: LanguagePair): TranslationModel
}

/** What to translate from and into, as language tags. A region or script of [target] picks its variant where there is one (`pt-PT`, `zh-Hant`). */
public data class LanguagePair(val source: String, val target: String)

/** One direction, loaded. Calls from several coroutines wait for each other. */
public interface TranslationModel {
    /** The translation of each of [texts], in their order. A blank text comes back as it is. Cancelled, it stops after the text it is at. */
    public suspend fun translate(texts: List<String>): List<String>

    /** Gives the memory back, once the text being translated is done. Afterwards [translate] fails, and closing again does nothing. */
    public suspend fun close()
}

/** The device could not load a model or translate with it. The message never holds the text. */
public class DeviceTranslationException(message: String) : IOException(message)
