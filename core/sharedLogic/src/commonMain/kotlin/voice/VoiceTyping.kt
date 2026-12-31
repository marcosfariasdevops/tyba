package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.languageCode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.Source

/** The field someone speaks into. */
public interface VoiceInput {
    /** Someone starts to speak: what follows goes where the cursor is. */
    public fun begin()

    /** Puts [text], all that was said since [begin], in the place of what was said before. */
    public fun say(text: String)
}

/** A model as the person sees it, with the [bytes] that its files take on this device, or that the ones not here take to download. */
public data class VoiceLanguages(public val model: VoiceModel, public val bytes: Long)

/** What the files the person picked still need before any language works. */
public enum class VoiceGap {
    /** The voice detector, by its file name [VoiceTyping.detector]. */
    DETECTOR,

    /** The file of a language. */
    LANGUAGE,
}

/** Why the microphone wrote nothing down. */
public enum class VoiceFailure {
    /** The device has no microphone. */
    NO_MICROPHONE,

    /** The microphone did not open, or was lost. */
    MICROPHONE,

    /** The model did not load, or stopped. */
    RECOGNITION,
}

/** How voice typing stands for one field. */
public sealed interface VoiceStep {
    /** The microphone is about to open. */
    public data object Opening : VoiceStep

    /** The microphone is open and writes down [language], a tag; with [finishing] it is closed and the last words are on their way. */
    public data class Listening(public val language: String, public val finishing: Boolean = false) : VoiceStep

    /** Waits for the person to allow the download of [languages]. */
    public data class Confirm(public val languages: VoiceLanguages, public val metered: Boolean) : VoiceStep

    /** The download the person allowed. */
    public data class Downloading(public val model: VoiceModel, public val doneBytes: Long, public val totalBytes: Long) : VoiceStep

    /** The download ended without the files. */
    public data class DownloadFailed(public val model: VoiceModel, public val problem: ModelProblem) : VoiceStep

    /** The system does not let the app use the microphone. */
    public data object NotAllowed : VoiceStep

    public data class Failed(public val failure: VoiceFailure) : VoiceStep
}

/** What voice typing does now, and for which field. */
public data class VoiceSession(public val input: VoiceInput, public val step: VoiceStep)

/**
 * Dictation into text fields (docs/voice-typing.md): one field at a time, on this device only. A platform without a recognizer, a recorder or
 * the [access] to its microphone has no voice typing. Its functions are called from the screens' thread, on which [VoiceInput] is told what was said.
 */
public class VoiceTyping(
    private val models: VoiceModels,
    private val recognizer: SpeechRecognizer?,
    recorder: VoiceRecorder?,
    private val access: MicrophoneAccess?,
    private val prefs: PrefStore,
    private val device: DeviceState,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
) {
    private val dictation = if (recognizer != null && recorder != null) VoiceDictation(models, recognizer, recorder) else null
    private val now = MutableStateFlow<VoiceSession?>(null)
    private val loud = MutableStateFlow(0f)

    /** The language the person picked while speaking, for as long as the app runs. */
    private val picked = MutableStateFlow<String?>(null)

    // why: a press waits until the one before it let go of the microphone and the model, which may take a moment
    private val turn = Mutex()

    /** The last press, and the one whose turn it is. */
    private var latest: Job? = null
    private var running: Job? = null
    private var stop: Job? = null
    private var next: String? = null

    /** Whether this device can write down speech at all. */
    // why: the first look loads the library, which must not hold up a screen
    public val available: Flow<Boolean> = flow { emit(dictation != null && recognizer?.available == true) }.flowOn(ioDispatcher)

    /** Whether text fields have a microphone. */
    public val offered: Flow<Boolean> = combine(available, prefs.pref(VoiceTypingPref)) { can, on -> can && on }.distinctUntilChanged()

    /** Null while no field asked for anything. */
    public val session: StateFlow<VoiceSession?> = combine(now, models.downloads) { session, downloads -> session?.let { current(it, downloads) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** How loud it is while the microphone is open, from 0 to 1. */
    public val level: StateFlow<Float> = loud

    /** The models that are here. */
    public val installed: Flow<List<VoiceLanguages>> = models.installed.map { list(here = true) }.distinctUntilChanged()

    /** The models that are not here, a download that runs or failed included. */
    public val missing: Flow<List<VoiceLanguages>> = models.installed.map { list(here = false) }.distinctUntilChanged()

    public val downloads: StateFlow<Map<VoiceModel, ModelDownload>> = models.downloads

    /** The name of the file that tells a voice from silence, which every model needs. */
    public val detector: String get() = models.models.map { models.files(it).toSet() }.reduce(Set<ModelFile>::intersect).single().name

    /** The voice detector all models share counts for each. */
    private fun list(here: Boolean) = models.models.filter { (models.paths(it) != null) == here }.map { model ->
        val files = models.files(model)
        VoiceLanguages(model, if (here) files.sumOf { models.installed.value[it.name] ?: it.bytes } else missingBytes(model))
    }

    private fun missingBytes(model: VoiceModel) = models.files(model).filter { it.name !in models.installed.value }.sumOf { it.bytes }

    /** What the files that are here lack; null when a language works or no file is here. */
    public fun gap(): VoiceGap? = when {
        models.installed.value.isEmpty() || models.models.any { models.paths(it) != null } -> null
        detector in models.installed.value -> VoiceGap.LANGUAGE
        else -> VoiceGap.DETECTOR
    }

    /** Which language of its model [tag] stands for, as in [VoiceModel.languages]; null when no model has it. */
    public fun language(tag: String): String? = models.model(tag)?.languages?.let { all -> all.find { it == languageCode(tag) } ?: all.first() }

    // why: the download goes on in the store, whatever screen shows it, so the step only says whose it is
    private fun current(session: VoiceSession, downloads: Map<VoiceModel, ModelDownload>): VoiceSession? {
        val step = session.step as? VoiceStep.Downloading ?: return session
        return when (val download = downloads[step.model]) {
            is ModelDownload.Running -> session.copy(step = VoiceStep.Downloading(step.model, download.doneBytes, download.totalBytes))
            is ModelDownload.Failed -> session.copy(step = VoiceStep.DownloadFailed(step.model, download.problem))
            null -> null
        }
    }

    /**
     * The microphone of [input] was pressed: listens until [stop], or asks for the download it needs. [appLanguage] is the language when the person
     * chose none. Ends when the microphone is closed; cancelling it, as when the field goes away, closes it at once. The microphone of another
     * field closes at once too, and this one opens when the last words of that are written down.
     */
    public suspend fun press(input: VoiceInput, appLanguage: String): Unit = coroutineScope {
        val self = currentCoroutineContext().job
        if (stop == null) running?.cancel()
        stop()
        latest = self
        try {
            turn.withLock {
                running = self
                try {
                    start(input, picked.value ?: prefs.prefValue(VoiceLanguagePref) ?: appLanguage)
                } finally {
                    running = null
                }
            }
        } finally {
            if (latest === self) latest = null
        }
    }

    private suspend fun start(input: VoiceInput, tag: String) {
        // why: a language no model has still leaves dictation in English
        val language = tag.takeIf { models.model(it) != null } ?: ENGLISH
        val model = checkNotNull(models.model(language))
        if (models.paths(model) != null) return listen(input, language)
        now.value = VoiceSession(input, if (model in models.downloads.value) VoiceStep.Downloading(model, 0, 0) else confirm(model))
    }

    private fun confirm(model: VoiceModel) = VoiceStep.Confirm(VoiceLanguages(model, missingBytes(model)), device.metered.value)

    private suspend fun listen(input: VoiceInput, first: String) {
        var language = first
        try {
            while (true) {
                next = null
                hear(input, language)
                language = next ?: break
            }
            end(input)
        } catch (_: MicrophoneNotAllowedException) {
            show(input, VoiceStep.NotAllowed)
        } catch (_: NoMicrophoneException) {
            show(input, VoiceStep.Failed(VoiceFailure.NO_MICROPHONE))
        } catch (_: MicrophoneFailedException) {
            show(input, VoiceStep.Failed(VoiceFailure.MICROPHONE))
        } catch (_: SpeechException) {
            show(input, VoiceStep.Failed(VoiceFailure.RECOGNITION))
        } finally {
            loud.value = 0f
            now.update { session -> session?.takeUnless { it.input === input && it.step.open } }
        }
    }

    private suspend fun hear(input: VoiceInput, language: String) {
        try {
            hearOnce(input, language)
        } catch (e: MicrophoneNotAllowedException) {
            // why: Android and iOS say the same of a person who refused and of one who was never asked
            if (access?.request() != true) throw e
            hearOnce(input, language)
        }
    }

    private suspend fun hearOnce(input: VoiceInput, language: String) {
        val model = models.model(language)?.takeIf { models.paths(it) != null } ?: throw SpeechException("The model of $language is not here")
        val end = Job()
        stop = end
        show(input, VoiceStep.Opening)
        input.begin()
        try {
            checkNotNull(dictation).listen(
                model,
                language,
                end,
                onLevel = {
                    loud.value = it
                    if (now.value?.step == VoiceStep.Opening) show(input, VoiceStep.Listening(language))
                },
                onText = input::say,
            )
        } finally {
            end.cancel()
            stop = null
        }
    }

    private fun show(input: VoiceInput, step: VoiceStep) {
        now.value = VoiceSession(input, step)
    }

    private fun end(input: VoiceInput) = now.update { it?.takeUnless { session -> session.input === input } }

    /** Closes the microphone, and that of a press that waits for its turn; what was said until now is still written down. */
    public fun stop() {
        if (latest !== running) latest?.cancel()
        next = null
        finish()
    }

    private fun finish() {
        stop?.cancel()
        loud.value = 0f
        now.update { session -> (session?.step as? VoiceStep.Listening)?.let { session.copy(step = it.copy(finishing = true)) } ?: session }
    }

    /** Closes the microphone of [input] at once, since the person changed what was said themselves. */
    public fun takeOver(input: VoiceInput) {
        if (now.value?.let { it.input === input && it.step.open } == true) running?.cancel()
    }

    /** Goes on in [language], the tag of a model that is here, and starts in it from now on, until the app is closed. */
    public fun speakIn(language: String) {
        picked.value = language
        if (stop == null) return
        next = language
        finish()
    }

    /** Fetches what the field at hand waits for: the person allowed it, on the connection they were told of. */
    public fun download() {
        val session = session.value ?: return
        val (model, overMetered) = when (val step = session.step) {
            is VoiceStep.Confirm -> step.languages.model to step.metered
            is VoiceStep.DownloadFailed -> step.model to (step.problem == ModelProblem.METERED)
            else -> return
        }
        models.download(model, overMetered)
        now.value = session.copy(step = VoiceStep.Downloading(model, 0, 0))
    }

    /** Puts away what [session] says; a download of it ends. */
    public fun close() {
        when (val step = session.value?.step) {
            is VoiceStep.Downloading -> models.cancel(step.model)
            is VoiceStep.DownloadFailed -> models.cancel(step.model)
            else -> Unit
        }
        now.update { session -> session?.takeIf { it.step.open } }
    }

    /** Closes the microphone of [input], which left the screen, and puts away what is said of it; its download goes on. */
    public fun leave(input: VoiceInput) {
        takeOver(input)
        end(input)
    }

    /** Opens the system's settings, where the person allows the microphone. */
    public fun openSettings() {
        close()
        access?.openSettings()
    }

    /** Whether a download would go over a metered connection. */
    public val metered: StateFlow<Boolean> get() = device.metered

    /** Fetches [model] for the settings, [overMetered] when the person allowed that. */
    public fun download(model: VoiceModel, overMetered: Boolean): Unit = models.download(model, overMetered)

    public fun cancel(model: VoiceModel): Unit = models.cancel(model)

    /** Deletes [model], and with it the choice to start in one of its languages. */
    public suspend fun remove(model: VoiceModel) {
        if (picked.value.isOf(model)) picked.value = null
        if (prefs.prefValue(VoiceLanguagePref).isOf(model)) prefs.set(VoiceLanguagePref, null)
        models.remove(model)
    }

    private fun String?.isOf(model: VoiceModel) = this != null && models.model(this) == model

    /** Takes in a file the person picked. */
    public suspend fun import(input: Source): ModelImport = models.import(input)
}

private const val ENGLISH = "en"

/** Whether the microphone is open, about to open or just closed. */
private val VoiceStep.open: Boolean get() = this is VoiceStep.Opening || this is VoiceStep.Listening
