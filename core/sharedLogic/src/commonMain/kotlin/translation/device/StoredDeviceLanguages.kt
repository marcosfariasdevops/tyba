package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.firstFields
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.setTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translatorId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.Source

/** The language texts are translated to, as a tag; the app's where they stay in the original. */
internal fun Map<String, String>.translationTarget(): String = otherLanguagesRule(read(OtherLanguagesPref), read(TitlesLanguagePref)).let { rule -> contentLanguageFor(if (rule == ORIGINAL_TEXT) "" else rule, deviceLanguageTag()) }

/** [DeviceLanguages] over [models], with [translator] to say whether this device can use them. */
internal class StoredDeviceLanguages(
    models: Lazy<DeviceModels>,
    private val translator: DeviceTranslator?,
    private val prefs: PrefStore,
    private val device: DeviceState,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) : DeviceLanguages {
    private val models by models

    // why: the first question brings the library into the process
    override val available: Flow<Boolean> = flow { emit(translator?.available == true) }.flowOn(ioDispatcher)

    override fun state(target: String?): Flow<DeviceLanguagesState> = combine(prefs.prefRows.filterNotNull(), models.installed, models.downloads, device.metered) { rows, installed, downloads, metered ->
        stateOf(target ?: rows.translationTarget(), installed, downloads, metered && rows.read(AiMeteredPref) != ANY_CONNECTION)
    }.distinctUntilChanged()

    /** How this device stands as a provider for the language texts are translated to; null while it holds nothing. */
    fun standing(): Flow<OnDevice?> = flow {
        // why: not the rows in memory, whose first reader opens every key, which a list of the providers needs none of
        val target = prefs.secrets.observeAll().map { it.translationTarget() }.distinctUntilChanged()
        // why: in a flow of its own, so the models look at the disk only for whoever reads it
        emitAll(combine(target, models.installed, models.downloads, ::standingOf))
    }.distinctUntilChanged()

    private fun standingOf(target: String, installed: Map<String, Long>, downloads: Map<ModelPair, ModelDownload>): OnDevice? {
        if ((installed.isEmpty() && downloads.isEmpty()) || translator?.available != true) return null
        val coming = downloads.any { (pair, download) -> download is ModelDownload.Running && models.pair(pair.source, target) == pair }
        val files = when {
            readyFor(target, installed).isNotEmpty() -> DeviceFiles.READY
            coming -> DeviceFiles.COMING
            else -> DeviceFiles.MISSING
        }
        return OnDevice(target, files)
    }

    /** The pairs into [target] whose files are all among the [installed]. */
    private fun readyFor(target: String, installed: Map<String, Long>): List<ModelPair> = models.languages.mapNotNull { models.pair(it, target) }.filter { pair -> models.files(pair).all { it.name in installed } }

    private fun stateOf(target: String, installed: Map<String, Long>, downloads: Map<ModelPair, ModelDownload>, metered: Boolean): DeviceLanguagesState {
        val ready = readyFor(target, installed)
        val shared = ready.firstOrNull()?.let { pair -> models.files(pair).filter { modelOf(it) != pair.source } }.orEmpty()
        val languages = models.languages.mapNotNull { models.pair(it, target) }.map { pair ->
            val files = models.files(pair)
            val own = files.filter { modelOf(it) == pair.source }
            DeviceLanguage(
                code = pair.source,
                missingBytes = files.filter { it.name !in installed }.sumOf { it.bytes },
                bytes = own.sumOf { installed[it.name] ?: 0 },
                ownBytes = own.sumOf { it.bytes },
                download = downloads[pair],
            )
        }
        val used = ready.flatMap { models.files(it) }.toSet()
        return DeviceLanguagesState(
            target = target,
            languages = languages,
            sharedBytes = shared.sumOf { installed[it.name] ?: 0 },
            // why: what a download brought so far waits for the rest of it
            unusedBytes = if (downloads.isEmpty()) unused(installed, used).values.sum() else 0,
            metered = metered,
        )
    }

    /** The [installed] files of the languages none of the [used] files are of; the core too when nothing is used. */
    private fun unused(installed: Map<String, Long>, used: Set<ModelFile>): Map<String, Long> {
        val models = used.map(::modelOf).toSet()
        return installed.filterKeys { modelOf(it) !in models }
    }

    override fun download(language: String, target: String, overMetered: Boolean) {
        val pair = models.pair(language, target) ?: return
        // why: at once, so whoever asked finds the download on its way
        models.download(pair, overMetered || prefs.prefRows.value?.read(AiMeteredPref) == ANY_CONNECTION)
        scope.launch { useWhereNoneIs() }
    }

    override fun cancel(language: String, target: String) {
        models.pair(language, target)?.let(models::cancel)
    }

    override suspend fun remove(language: String, target: String) {
        models.remove(language)
        if (models.downloads.value.isNotEmpty() || readyFor(target, models.installed.value).isNotEmpty()) return
        val installed = models.installed.value
        val used = models.languages.flatMap { readyFor(it, installed) }.flatMap { models.files(it) }.toSet()
        removeAllBut(used, installed)
    }

    override suspend fun removeUnused(target: String) {
        val installed = models.installed.value
        removeAllBut(readyFor(target, installed).flatMap { models.files(it) }.toSet(), installed)
    }

    private suspend fun removeAllBut(used: Set<ModelFile>, installed: Map<String, Long>) {
        if (used.isEmpty()) return models.removeAll()
        unused(installed, used).keys.map(::modelOf).toSet().forEach { models.remove(it) }
    }

    override suspend fun import(file: Source): ModelImport = models.import(file).also { if (it is ModelImport.Done) useWhereNoneIs() }

    // why: text never goes to another provider by itself, and with this device none leaves it
    private suspend fun useWhereNoneIs() = prefs.atOnce {
        val known = prefs.translationProviders().map { it.id } + DEVICE_PROVIDER
        if (TranslatedField.entries.none { prefs.translatorId(it) in known }) prefs.setTranslator(DEVICE_PROVIDER, firstFields)
    }
}

/** The language a file is of, or [CORE_MODEL]. */
private fun modelOf(file: ModelFile): String = modelOf(file.name)

private fun modelOf(name: String): String = name.substringBefore('.').substringBefore('_')

/** The word of [AiMeteredPref] for a metered connection used as any other. */
private const val ANY_CONNECTION = "auto"
