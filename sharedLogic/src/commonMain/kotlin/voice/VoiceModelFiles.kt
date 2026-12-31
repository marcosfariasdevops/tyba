package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ownCopy

internal const val ACTIVITY_FILE = "silero_vad.onnx.gz"
private const val SPEECH_SUFFIX = ".tzf.gz"

/** Languages in the name of a file that another file is there for. */
// why: English is best kept with Portuguese, Spanish and Italian, so one download serves the four; Bengali has a file of its own, a better one
private val elsewhere = mapOf("en-km" to setOf("en"), "en-ru-uk" to setOf("en"), "gu-bn-pa-si-or-as" to setOf("bn"))

/** The model in [file], whose name lists its languages. */
internal fun voiceModel(file: ModelFile): VoiceModel {
    val name = file.name.removeSuffix(SPEECH_SUFFIX)
    return VoiceModel(name, name.split('-').toSet() - elsewhere[name].orEmpty())
}

internal fun speechFile(model: VoiceModel): String = model.name + SPEECH_SUFFIX

/** Where [file] can be fetched, the first first: the app's own copy, then the models' author on Hugging Face. */
internal fun voiceAddresses(file: ModelFile): List<String> = listOf(
    ownCopy(VOICE_RELEASE, file),
    "https://huggingface.co/TelegramMessenger/TinyASR/resolve/$VOICE_COMMIT/models/${file.name}",
)
