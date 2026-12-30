package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.use

private const val MB = 1_000_000L

/** [VoiceModels] in memory: each model is 32 MB and the voice detector 2 MB. A download stays where it is until [arrive] or [fail], and [import] takes a file by its name written as text. */
public class FakeVoiceModels(vararg groups: String = arrayOf("en-es-it-pt", "fr-de", "ja", "zh", "ko")) : VoiceModels {
    override val models: List<VoiceModel> = groups.map { VoiceModel(it, it.split('-').toSet()) }
    override val installed: MutableStateFlow<Map<String, Long>> = MutableStateFlow(emptyMap())
    override val downloads: MutableStateFlow<Map<VoiceModel, ModelDownload>> = MutableStateFlow(emptyMap())

    /** The models asked for over a metered connection, in order. */
    public val overMetered: MutableList<VoiceModel> = mutableListOf()

    override fun model(tag: String): VoiceModel? = models.find { tag.lowercase().substringBefore('-') in it.languages }

    override fun files(model: VoiceModel): List<ModelFile> = listOf(ModelFile("${model.name}.tzf.gz", 32 * MB, model.name), activity)

    private fun missing(model: VoiceModel) = files(model).filter { it.name !in installed.value }

    override fun paths(model: VoiceModel): VoiceModelPaths? = if (missing(model).isEmpty()) VoiceModelPaths(folder / "${model.name}.tzf", folder / "silero_vad.onnx") else null

    override fun download(model: VoiceModel, overMetered: Boolean) {
        if (missing(model).isEmpty()) return
        if (overMetered) this.overMetered += model
        progress(model, 0)
    }

    /** Moves the download of [model] to [doneBytes]. */
    public fun progress(model: VoiceModel, doneBytes: Long): Unit = downloads.update { it + (model to ModelDownload.Running(doneBytes, missing(model).sumOf(ModelFile::bytes))) }

    /** Ends the download of [model] well, or puts its files here without one. */
    public fun arrive(model: VoiceModel) {
        // why: in the order of the app's store, whose files are here before the download is over
        installed.update { here -> here + files(model).associate { it.name to it.bytes } }
        downloads.update { it - model }
    }

    /** Ends the download of [model] with [problem]. */
    public fun fail(model: VoiceModel, problem: ModelProblem): Unit = downloads.update { it + (model to ModelDownload.Failed(problem)) }

    override fun cancel(model: VoiceModel): Unit = downloads.update { it - model }

    override suspend fun import(input: Source): ModelImport {
        val name = input.buffer().use { it.readUtf8() }
        val file = models.flatMap(::files).find { it.name == name } ?: return ModelImport.Failed(ModelProblem.MISMATCH)
        installed.update { it + (file.name to file.bytes) }
        return ModelImport.Done(file)
    }

    override suspend fun remove(model: VoiceModel) {
        downloads.update { it - model }
        installed.update { here -> (here - "${model.name}.tzf.gz").takeIf { it.keys != setOf(activity.name) }.orEmpty() }
    }

    override suspend fun removeAll() {
        downloads.value = emptyMap()
        installed.value = emptyMap()
    }

    private companion object {
        val activity = ModelFile("silero_vad.onnx.gz", 2 * MB, "vad")
        val folder: Path = "/voice".toPath()
    }
}

/** A [VoiceRecorder] that hears what [hear] is given, or ends with what [lose] is given; [refusal] is why it does not open. */
public class FakeVoiceRecorder(public var refusal: RecordingException? = null) : VoiceRecorder {
    private var sounds = Channel<FloatArray>(Channel.UNLIMITED)

    /** How many recordings are open. */
    public var open: Int = 0
        private set

    override fun record(): Flow<FloatArray> = flow {
        refusal?.let { throw it }
        val mine = Channel<FloatArray>(Channel.UNLIMITED).also { sounds = it }
        open++
        try {
            for (sound in mine) emit(sound)
        } finally {
            open--
        }
    }

    /** One piece of sound, which the [FakeSpeechRecognizer] takes for its next text. */
    public fun hear(level: Float = 0.1f) {
        sounds.trySend(FloatArray(SAMPLES) { level })
    }

    /** Ends the recording with [cause]. */
    public fun lose(cause: RecordingException) {
        sounds.close(cause)
    }

    private companion object {
        const val SAMPLES = 800
    }
}

/** A [SpeechRecognizer] that hears the next of [says] in each piece of sound; the last one stays, and is what it finishes with unless [last] is set. */
public class FakeSpeechRecognizer(vararg says: SpeechText, override val available: Boolean = true, private val last: String? = null, private val fails: Boolean = false) : SpeechRecognizer {
    private val says = says.toList()

    /** The languages it was asked to listen in, in order. */
    public val languages: MutableList<String> = mutableListOf()

    /** The groups that are loaded now. */
    public val loaded: MutableList<String> = mutableListOf()

    override suspend fun load(directory: Path, group: String): SpeechModel {
        if (fails) throw SpeechException("no model")
        loaded += group
        return object : SpeechModel {
            override suspend fun listen(language: String): SpeechSession {
                languages += language
                return Session()
            }

            override suspend fun close() {
                loaded -= group
            }
        }
    }

    private inner class Session : SpeechSession {
        private var heard = 0

        override suspend fun hear(samples: FloatArray): SpeechText = (says.getOrNull(heard) ?: says.lastOrNull() ?: SpeechText("", "")).also { heard++ }

        override suspend fun finish(): SpeechText {
            val now = says.getOrNull(heard - 1) ?: says.lastOrNull() ?: SpeechText("", "")
            return SpeechText(last ?: (now.committed + now.partial), "")
        }

        override suspend fun close() = Unit
    }
}

/** A [MicrophoneAccess] whose person gives [answer] after [onAsk]. */
public class FakeMicrophoneAccess(public var answer: Boolean = false, private val onAsk: () -> Unit = {}) : MicrophoneAccess {
    public var asked: Int = 0
        private set
    public var settingsOpened: Int = 0
        private set

    override suspend fun request(): Boolean {
        asked++
        onAsk()
        return answer
    }

    override fun openSettings() {
        settingsOpened++
    }
}
