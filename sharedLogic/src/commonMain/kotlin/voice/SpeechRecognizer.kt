package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import okio.IOException
import okio.Path

/**
 * What the app knows of a program that writes down speech on this device, with no request to anyone. Nothing here names one: an adapter speaks
 * to it, and changing the program changes the adapter alone (ADR 0027, ADR 0032). Every failure is a [SpeechException].
 */
public interface SpeechRecognizer {
    /** Whether this version of the app has the program and this device runs it. When it does not, [load] fails. */
    public val available: Boolean

    /**
     * Loads the model [group], such as `en-es-it-pt`, and the voice detector all of them share from [directory], about 70 MB of memory, which stay
     * taken until [SpeechModel.close]. The files must be the ones the app pins: this checks that they are there, not what they hold.
     */
    public suspend fun load(directory: Path, group: String): SpeechModel
}

/** A model of one or more languages, loaded. Calls about it and its sessions from several coroutines wait for each other. */
public interface SpeechModel {
    /** Starts to listen to someone who speaks [language], a language tag: one language for the whole session. It fails when the model lacks it. */
    public suspend fun listen(language: String): SpeechSession

    /** Gives the memory back, with that of the sessions still open, once the call at hand is done. Afterwards they fail, and closing again does nothing. */
    public suspend fun close()
}

/** What one person says from the start of a recording to its end. */
public interface SpeechSession {
    /** Hears the next [samples], any number of them: one channel, 16,000 a second, each from -1 to 1. Returns all the text so far. */
    public suspend fun hear(samples: FloatArray): SpeechText

    /** Says that the recording ended. Returns its text, all of it committed; sound that comes after changes nothing. */
    public suspend fun finish(): SpeechText

    /** Gives the memory back, once the call at hand is done. Afterwards the others fail, and closing again does nothing. */
    public suspend fun close()
}

/** The text of a session: [committed] only grows, and [partial] follows it, with its own space at the start, and may still change. */
public data class SpeechText(val committed: String, val partial: String)

/** The device could not load a model or listen with it. The message never holds what was said. */
public class SpeechException(message: String) : IOException(message)
