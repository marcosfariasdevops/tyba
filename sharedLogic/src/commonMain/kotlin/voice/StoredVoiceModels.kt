package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelRelease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.languageCode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.modelFiles
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import okio.Path
import okio.Source

/** Sorani Kurdish, whose file goes by the code of Kurdish; the file has both. */
private const val SORANI = "ckb"

/** [VoiceModels] over a [ModelStore] in [root]. */
internal class StoredVoiceModels(
    http: HttpClient,
    device: DeviceState,
    root: Path,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    manifest: List<ModelFile> = modelFiles(VOICE_FILES),
    addresses: (ModelFile) -> List<String> = ::voiceAddresses,
) : VoiceModels {
    private val byName = manifest.associateBy { it.name }
    private val activity = byName.getValue(ACTIVITY_FILE)

    override val models: List<VoiceModel> = (manifest - activity).map(::voiceModel)

    private val store = ModelStore(
        http,
        device,
        root,
        scope,
        ioDispatcher,
        ModelRelease(VOICE_RELEASE, manifest, shared = listOf(activity), addresses),
        needed = ::files,
    )
    override val installed: StateFlow<Map<String, Long>> = store.installed
    override val downloads: StateFlow<Map<VoiceModel, ModelDownload>> = store.downloads

    override fun model(tag: String): VoiceModel? {
        val code = languageCode(tag).let { if (it == SORANI) "ku" else it }
        return models.find { code in it.languages }
    }

    private fun speech(model: VoiceModel): ModelFile = requireNotNull(byName[speechFile(model)]) { "no model $model" }

    override fun files(model: VoiceModel): List<ModelFile> = listOf(speech(model), activity)

    override fun paths(model: VoiceModel): VoiceModelPaths? = store.paths(model)?.let { (speech, activity) -> VoiceModelPaths(speech, activity) }

    override fun download(model: VoiceModel, overMetered: Boolean) = store.download(model, overMetered)

    override fun cancel(model: VoiceModel) = store.cancel(model)

    override suspend fun import(input: Source): ModelImport = store.import(input)

    override suspend fun remove(model: VoiceModel) = store.remove(listOf(speech(model)))

    override suspend fun removeAll() = store.removeAll()
}
