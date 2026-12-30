package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.languageCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds

/** What this device has now, for whoever decides what it can translate: the [installed] files, and the pairs whose download runs or [failed]. */
internal data class DeviceHoldings(val installed: Set<String>, val coming: Set<ModelPair>, val failed: Set<ModelPair>)

/** What became of a text given to this device. */
internal sealed interface DeviceAnswer {
    class Given(val text: String) : DeviceAnswer

    /** It has no files for the language, or nobody knows which one it is. */
    data object NotHere : DeviceAnswer

    /** The files did not load, so no other text will do better for now. */
    data object NotLoaded : DeviceAnswer

    /** This text alone could not be translated. */
    data object NotTranslated : DeviceAnswer
}

/** Translates with the [models] here, one text at a time. The last pair stays loaded for [KEPT], since a list asks for its titles one after the other. */
// why: the models look at the disk when they are made, which nobody waits for until this device is the provider
internal class DeviceTranslation(models: Lazy<DeviceModels>, private val translator: DeviceTranslator?, private val scope: CoroutineScope) {
    private val models by models

    private class Loaded(val languages: LanguagePair, val model: TranslationModel)

    /** Guards [loaded] and [closing]. */
    private val turn = Mutex()
    private var loaded: Loaded? = null
    private var closing: Job? = null

    /** What this device has; null while it is no provider: it cannot translate, or holds nothing. */
    val holdings: Flow<DeviceHoldings?> get() = combine(models.installed, models.downloads, ::holdingsOf).distinctUntilChanged()

    fun holdingsNow(): DeviceHoldings? = holdingsOf(models.installed.value, models.downloads.value)

    private fun holdingsOf(installed: Map<String, Long>, downloads: Map<ModelPair, ModelDownload>): DeviceHoldings? {
        // why: asked last, since the question brings the library into the process
        if ((installed.isEmpty() && downloads.isEmpty()) || translator?.available != true) return null
        val (coming, failed) = downloads.entries.partition { it.value is ModelDownload.Running }
        return DeviceHoldings(installed.keys, coming.map { it.key }.toSet(), failed.map { it.key }.toSet())
    }

    /** Whether there are models that write [target]. */
    fun writes(target: String): Boolean = languageCode(target) in models.languages

    /** The models that translate [source] to [target]; null where there are none. */
    fun pair(source: String, target: String): ModelPair? = models.pair(source, target)

    fun has(pair: ModelPair, holdings: DeviceHoldings): Boolean = models.files(pair).all { it.name in holdings.installed }

    /** A language that can be translated to [target] with what [holdings] says is here, English if it is one. */
    fun readyFor(target: String, holdings: DeviceHoldings): String? = (listOf("en") + models.languages.sorted()).firstOrNull { source -> pair(source, target)?.let { has(it, holdings) } == true }

    suspend fun translate(text: String, source: String, target: String): DeviceAnswer = turn.withLock {
        closing?.cancel()
        try {
            val pair = models.pair(source, target)
            val directory = pair?.let { models.paths(it) }?.core?.parent
            if (pair == null || directory == null || translator == null) return@withLock DeviceAnswer.NotHere.also { close() }
            // why: the files go by the code of the pair, and the rest of the tag picks the variant
            val languages = LanguagePair(pair.source, pair.target + target.replace('_', '-').dropWhile { it != '-' })
            val model = try {
                loaded?.takeIf { it.languages == languages } ?: Loaded(languages, close().let { translator.load(directory, languages) }).also { loaded = it }
            } catch (_: DeviceTranslationException) {
                return@withLock DeviceAnswer.NotLoaded
            }
            try {
                val translated = model.model.translate(listOf(text)).single()
                if (translated.isBlank()) DeviceAnswer.NotTranslated else DeviceAnswer.Given(translated)
            } catch (_: DeviceTranslationException) {
                DeviceAnswer.NotTranslated
            }
        } finally {
            closing = scope.launch {
                delay(KEPT)
                turn.withLock { close() }
            }
        }
    }

    /** Gives back the memory of the loaded pair; under [turn]. */
    private suspend fun close() {
        val before = loaded ?: return
        loaded = null
        before.model.close()
    }
}

private val KEPT = 30.seconds
