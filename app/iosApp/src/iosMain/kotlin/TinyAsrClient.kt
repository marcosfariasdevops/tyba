@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.TinyAsrAdapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.TinyAsrLibrary
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned

/**
 * The speech recognition library of `core/sharedLogic/speech`. The Swift shell brings it (`LinkedTinyAsr.swift`), since only a Mac can give Kotlin a
 * view of its C functions. Its calls are those of [TinyAsrLibrary].
 */
public interface TinyAsrClient {
    /** Loads the model in the file [speech] and the voice detector in [activity]; or returns 0 after telling [failed] why. */
    public fun load(speech: String, activity: String, failed: (String) -> Unit): Long

    /** Opens a session of [model] in [language]; or returns 0 after telling [failed] why. */
    public fun open(model: Long, language: String, failed: (String) -> Unit): Long

    /** Hears the [count] 32-bit floating point numbers at [samples], which are there only during the call. False when it failed. */
    public fun hear(session: Long, samples: COpaquePointer, count: Int): Boolean

    /** Makes all text final. False when it failed. */
    public fun finish(session: Long): Boolean

    /** The final text of [session], or without [committed] the text after it; null when it failed. */
    public fun text(session: Long, committed: Boolean): String?

    /** Frees [session]. */
    public fun close(session: Long)

    /** Frees [model], whose sessions are closed. */
    public fun free(model: Long)
}

private class ClientTinyAsr(private val client: TinyAsrClient) : TinyAsrLibrary {
    override val available: Boolean get() = true

    override fun load(speech: String, activity: String, failed: (String) -> Unit): Long = client.load(speech, activity, failed)

    override fun open(model: Long, language: String, failed: (String) -> Unit): Long = client.open(model, language, failed)

    // why: Swift would read a Kotlin array one number at a time
    override fun hear(session: Long, samples: FloatArray): Boolean = samples.usePinned { client.hear(session, it.addressOf(0), samples.size) }

    override fun finish(session: Long): Boolean = client.finish(session)

    override fun text(session: Long, committed: Boolean): String? = client.text(session, committed)

    override fun close(session: Long): Unit = client.close(session)

    override fun free(model: Long): Unit = client.free(model)
}

/** The speech recognizer of iOS. */
internal fun iosSpeechRecognizer(client: TinyAsrClient): SpeechRecognizer = TinyAsrAdapter(ClientTinyAsr(client))
