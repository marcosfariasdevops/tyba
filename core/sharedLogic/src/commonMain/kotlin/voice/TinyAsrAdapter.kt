package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

private const val NONE = 0L

/**
 * The calls of `core/sharedLogic/speech`, the library around TinyASR, which each platform reaches in its own way. A model and a session are numbers
 * other than 0. Calls about a model and its sessions come one at a time.
 */
public interface TinyAsrLibrary {
    public val available: Boolean

    /** Loads the model in the file [speech] and the voice detector in [activity]; or returns 0 after telling [failed] why. */
    public fun load(speech: String, activity: String, failed: (String) -> Unit): Long

    /** Opens a session of [model] in [language], one of its codes; or returns 0 after telling [failed] why. */
    public fun open(model: Long, language: String, failed: (String) -> Unit): Long

    /** Hears [samples], at least one. False when it failed, and then [session] is good for nothing but [close]. */
    public fun hear(session: Long, samples: FloatArray): Boolean

    /** Makes all text final. False when it failed. */
    public fun finish(session: Long): Boolean

    /** The final text of [session], or without [committed] the text after it; null when it failed. */
    public fun text(session: Long, committed: Boolean): String?

    /** Frees [session]. */
    public fun close(session: Long)

    /** Frees [model], whose sessions are closed. */
    public fun free(model: Long)
}

/** The file of the voice detector. */
internal const val ACTIVITY_MODEL: String = "silero_vad.onnx"

/** The file of the model of [group]. */
internal fun speechModel(group: String): String = "$group.tzf"

/** Tags whose code in TinyASR's models is not their first part, in small letters. */
// why: with the first part alone a model writes its first variant, such as simplified characters for someone who writes traditional ones
private val variants = listOf("ar-EG", "ar-IQ", "ar-MA", "ar-DZ", "ar-TN", "ar-LY", "ar-SD", "ar-YE", "ar-MR", "sr-Latn", "uz-Cyrl").associateBy(String::lowercase) +
    listOf("ar-jo", "ar-lb", "ar-ps", "ar-sy").associateWith { "ar-Levantine" } +
    listOf("ar-ae", "ar-bh", "ar-kw", "ar-om", "ar-qa").associateWith { "ar-Gulf" } +
    listOf("zh-hant", "zh-tw", "zh-hk", "zh-mo").associateWith { "zh-Hant" } +
    mapOf(
        "ckb" to "ku-Sorani",
        "kmr" to "ku-Kurmanji",
        "nb" to "no-Bokmål",
        "nn" to "no-Nynorsk",
        // why: the old codes that Java gives, and the one of Odia itself
        "in" to "id",
        "iw" to "he",
        "ory" to "or",
    )

/** What TinyASR's models call the language of [tag]. */
internal fun recognizedLanguage(tag: String): String {
    val parts = tag.trim().lowercase().split('-', '_')
    return (parts.size downTo 1).firstNotNullOfOrNull { variants[parts.take(it).joinToString("-")] } ?: parts.first()
}

/** The [SpeechRecognizer] over TinyASR (ADR 0032). */
public class TinyAsrAdapter(
    private val library: TinyAsrLibrary,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fileSystem: FileSystem = systemFileSystem(),
) : SpeechRecognizer {
    override val available: Boolean get() = library.available

    override suspend fun load(directory: Path, group: String): SpeechModel {
        var model = NONE
        try {
            withContext(ioDispatcher) { model = loadFiles(directory / speechModel(group), directory / ACTIVITY_MODEL) }
            return Loaded(model).also { model = NONE }
        } finally {
            // why: a load that was cancelled meanwhile has nobody to close its model
            if (model != NONE) library.free(model)
        }
    }

    private fun loadFiles(speech: Path, activity: Path): Long {
        if (!library.available) throw SpeechException("This device has no speech recognition library")
        listOf(speech, activity).find { !fileSystem.exists(it) }?.let { throw SpeechException("The model file ${it.name} is missing") }
        return made("The model did not load") { library.load(speech.toString(), activity.toString(), it) }
    }

    /** The number [make] returns; fails with the reason it tells, or with [otherwise] when it tells none. */
    private fun made(otherwise: String, make: (failed: (String) -> Unit) -> Long): Long {
        var reason = otherwise
        val number = make { reason = it }
        if (number == NONE) throw SpeechException(reason)
        return number
    }

    private inner class Loaded(private var model: Long) : SpeechModel {
        private val lock = Mutex()
        private val sessions = mutableSetOf<Listening>()

        override suspend fun listen(language: String): SpeechSession = working {
            if (model == NONE) throw SpeechException("The model is closed")
            val session = made("The model did not start to listen") { library.open(model, recognizedLanguage(language), it) }
            // why: one whose caller was cancelled meanwhile has nobody to close it, and then goes with the model
            Listening(session).also { sessions += it }
        }

        override suspend fun close() = closing {
            sessions.toList().forEach(::end)
            if (model != NONE) library.free(model)
            model = NONE
        }

        private fun end(listening: Listening) {
            if (sessions.remove(listening)) library.close(listening.session)
        }

        private suspend fun <T> working(call: () -> T): T = withContext(ioDispatcher) {
            lock.withLock {
                currentCoroutineContext().ensureActive()
                call()
            }
        }

        // why: whoever closes is often already cancelled, and the memory must come back all the same
        private suspend fun closing(call: () -> Unit) = withContext(NonCancellable + ioDispatcher) { lock.withLock { call() } }

        private inner class Listening(val session: Long) : SpeechSession {
            override suspend fun hear(samples: FloatArray): SpeechText = follow { samples.isEmpty() || library.hear(session, samples) }

            override suspend fun finish(): SpeechText = follow { library.finish(session) }

            override suspend fun close() = closing { end(this) }

            private suspend fun follow(call: () -> Boolean): SpeechText = working {
                if (this !in sessions) throw SpeechException("The session is closed")
                if (!call()) throw SpeechException("The speech could not be recognized")
                SpeechText(text(committed = true), text(committed = false))
            }

            private fun text(committed: Boolean) = library.text(session, committed) ?: throw SpeechException("The text could not be read")
        }
    }
}
