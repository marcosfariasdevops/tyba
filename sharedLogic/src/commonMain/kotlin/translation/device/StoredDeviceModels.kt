package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelRelease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.languageCode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.excludeFromBackup
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import okio.Path
import okio.Source

/** [DeviceModels] over a [ModelStore] in [root]. */
internal class StoredDeviceModels(
    http: HttpClient,
    device: DeviceState,
    root: Path,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    manifest: List<ModelFile> = modelManifest(),
    release: String = MODEL_RELEASE,
    addresses: (ModelFile) -> List<String> = ::modelAddresses,
    keepOutOfBackup: (Path) -> Unit = ::excludeFromBackup,
) : DeviceModels {
    private val byName = manifest.associateBy { it.name }

    override val languages: Set<String> = manifest.map { it.name.removeSuffix(PACKED_SUFFIX) }
        .filter { it != CORE_MODEL && (it + INPUT_SUFFIX + PACKED_SUFFIX) in byName && (it + OUTPUT_SUFFIX + PACKED_SUFFIX) in byName }.toSet()

    private val store = ModelStore(
        http,
        device,
        root,
        scope,
        ioDispatcher,
        ModelRelease(release, manifest, shared = listOf(file(CORE_MODEL)), addresses),
        keepOutOfBackup,
        needed = ::files,
    )
    override val installed: StateFlow<Map<String, Long>> = store.installed
    override val downloads: StateFlow<Map<ModelPair, ModelDownload>> = store.downloads

    private fun file(model: String): ModelFile = byName.getValue(model + PACKED_SUFFIX)

    override fun pair(sourceTag: String, targetTag: String): ModelPair? {
        val pair = ModelPair(languageCode(sourceTag), languageCode(targetTag))
        return pair.takeIf { it.source in languages && it.target in languages && it.source != it.target }
    }

    override fun files(pair: ModelPair): List<ModelFile> {
        require(pair.source in languages && pair.target in languages && pair.source != pair.target) { "no models for $pair" }
        return listOf(CORE_MODEL, pair.source, pair.source + INPUT_SUFFIX, pair.target, pair.target + OUTPUT_SUFFIX).map(::file)
    }

    override fun paths(pair: ModelPair): ModelPaths? = store.paths(pair)?.let { (core, source, input, target, output) -> ModelPaths(core, source, input, target, output) }

    override fun download(pair: ModelPair, overMetered: Boolean) = store.download(pair, overMetered)

    override fun cancel(pair: ModelPair) = store.cancel(pair)

    override suspend fun import(input: Source): ModelImport = store.import(input)

    override suspend fun remove(language: String) {
        if (language in languages) store.remove(listOf(language, language + INPUT_SUFFIX, language + OUTPUT_SUFFIX).map(::file))
    }

    override suspend fun removeAll() = store.removeAll()
}
