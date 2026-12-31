package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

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

private const val NO_MODEL = 0L

/** The calls of `core/sharedLogic/translation`, the library around TinyTranslate, which each platform reaches in its own way. A model is a number other than 0. */
public interface TinyTranslateLibrary {
    public val available: Boolean

    /** Loads the model in [files], in the order of [modelFiles], to translate into [language]; or returns 0 after telling [failed] why. */
    public fun load(files: List<String>, language: String, failed: (String) -> Unit): Long

    /** The translation of [text], or null when it failed. One call at a time per [model]. */
    public fun translate(model: Long, text: String): String?

    /** Frees [model], which no call may be using. */
    public fun free(model: Long)
}

/** The names of the files that translate [languages]: the part every direction shares, then the source language's two and the target's. */
internal fun modelFiles(languages: LanguagePair): List<String> {
    val source = languages.source.substringBefore('-').lowercase()
    val target = languages.target.substringBefore('-').lowercase()
    return listOf("core", source, "${source}_in", target, "${target}_out").map { "$it.ttpack" }
}

/** The [DeviceTranslator] over TinyTranslate (ADR 0031). */
public class TinyTranslateAdapter(
    private val library: TinyTranslateLibrary,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fileSystem: FileSystem = systemFileSystem(),
) : DeviceTranslator {
    override val available: Boolean get() = library.available

    override suspend fun load(directory: Path, languages: LanguagePair): TranslationModel {
        var model = NO_MODEL
        try {
            withContext(ioDispatcher) { model = loadFiles(directory, languages) }
            return Loaded(model).also { model = NO_MODEL }
        } finally {
            // why: a load that was cancelled meanwhile has nobody to close its model
            if (model != NO_MODEL) library.free(model)
        }
    }

    private fun loadFiles(directory: Path, languages: LanguagePair): Long {
        if (!library.available) throw DeviceTranslationException("This device has no translation library")
        val files = modelFiles(languages).map { directory / it }
        files.find { !fileSystem.exists(it) }?.let { throw DeviceTranslationException("The model file ${it.name} is missing") }
        var reason = "The model did not load"
        val model = library.load(files.map(Path::toString), languages.target) { reason = it }
        if (model == NO_MODEL) throw DeviceTranslationException(reason)
        return model
    }

    private inner class Loaded(private var model: Long) : TranslationModel {
        private val lock = Mutex()

        override suspend fun translate(texts: List<String>): List<String> = withContext(ioDispatcher) { texts.map { translate(it) } }

        private suspend fun translate(text: String): String = lock.withLock {
            currentCoroutineContext().ensureActive()
            if (model == NO_MODEL) throw DeviceTranslationException("The model is closed")
            if (text.isBlank()) text else library.translate(model, text) ?: throw DeviceTranslationException("The text could not be translated")
        }

        override suspend fun close() {
            // why: whoever closes is often already cancelled, and the memory must come back all the same
            withContext(NonCancellable + ioDispatcher) {
                lock.withLock {
                    if (model != NO_MODEL) library.free(model)
                    model = NO_MODEL
                }
            }
        }
    }
}
